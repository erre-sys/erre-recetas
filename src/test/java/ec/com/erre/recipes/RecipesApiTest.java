package ec.com.erre.recipes;

import static ec.com.erre.recipes.ApiTokens.admin;
import static ec.com.erre.recipes.ApiTokens.cashier;
import static ec.com.erre.recipes.ApiTokens.seller;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ec.com.erre.recipes.domain.Dimension;
import ec.com.erre.recipes.domain.Ingredient;
import ec.com.erre.recipes.domain.IngredientCost;
import ec.com.erre.recipes.domain.IngredientKind;
import ec.com.erre.recipes.domain.Recipe;
import ec.com.erre.recipes.domain.port.IngredientRepository;
import ec.com.erre.recipes.domain.port.UnitCopyRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * Recipes end to end (security, validation, PostgreSQL): create, version, read and cost, each
 * response checked against the contract. Every test rolls back.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class RecipesApiTest {

    private static final Instant NOW = Instant.parse("2026-12-14T03:00:00Z");

    @Autowired WebApplicationContext context;
    @Autowired UnitCopyRepository units;
    @Autowired IngredientRepository ingredients;

    private MockMvc mvc;
    private final UUID beef = UUID.randomUUID();
    private final UUID tomato = UUID.randomUUID();
    private final UUID ragu = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        mvc =
                MockMvcBuilders.webAppContextSetup(context)
                        .apply(SecurityMockMvcConfigurers.springSecurity())
                        .build();
        StandardUnits.copy(units, NOW);
        ingredients.save(item(beef, "Carne de res", IngredientKind.PURCHASED, "100"));
        ingredients.save(item(tomato, "Tomate riñón", IngredientKind.PURCHASED, "80"));
        ingredients.save(item(ragu, "Ragú de res", IngredientKind.PREPARED, "100"));
        ingredients.saveCost(cost(beef, "0.012"));
        ingredients.saveCost(cost(tomato, "0.002"));
    }

    private static Ingredient item(UUID id, String name, IngredientKind kind, String yield) {
        return new Ingredient(
                id,
                name,
                kind,
                null,
                "g",
                Dimension.MASS,
                null,
                new BigDecimal(yield),
                kind == IngredientKind.PREPARED ? new BigDecimal("150") : null,
                false,
                true,
                NOW);
    }

    private static IngredientCost cost(UUID id, String average) {
        var value = new BigDecimal(average);
        return new IngredientCost(id, value, value, value, value, NOW);
    }

    private static MockHttpServletRequestBuilder json(
            MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body).with(csrf());
    }

    private String ragu() {
        return """
               {"name": "Ragú de res", "mode": "BATCH", "producedItemId": "%s",
        "formula": {"yield": {"quantity": "2.5", "unit": "kg"},
                            "portionSize": {"quantity": "150", "unit": "g"},
                            "minutes": 90, "note": "Cocinar a fuego lento",
                            "lines": [{"itemId": "%s", "quantity": "1.2", "unit": "kg"},
                                      {"itemId": "%s", "quantity": "400", "unit": "g"}]}}
        """
                .formatted(ragu, beef, tomato);
    }

    private String create(String body) throws Exception {
        var result =
                mvc.perform(json(post("/recipes"), body).with(admin()))
                        .andExpect(status().isCreated())
                        .andReturn();
        return JsonPath.read(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.id");
    }

    @Test
    void theAdminCreatesARecipeInBaseUnits() throws Exception {
        mvc.perform(json(post("/recipes"), ragu()).with(admin()))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/recipes/")))
                .andExpect(jsonPath("$.currentVersion").value(1))
                .andExpect(jsonPath("$.version.yield.quantity").value("2500"))
                .andExpect(jsonPath("$.version.yield.unit").value("g"))
                .andExpect(jsonPath("$.version.portions").value("16.6667"))
                .andExpect(jsonPath("$.version.lines[0].name").value("Carne de res"))
                .andExpect(jsonPath("$.version.lines[0].quantity.quantity").value("1200"))
                .andExpect(ApiContract.matches("Recipe"));
    }

    @Test
    void everyRoleReadsTheRecipeButOnlyAdminWritesIt() throws Exception {
        var id = create(ragu());

        mvc.perform(get("/recipes/{id}", id).with(seller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ragú de res"))
                .andExpect(ApiContract.matches("Recipe"));
        mvc.perform(get("/recipes").param("text", "RAGU").with(seller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(id))
                .andExpect(ApiContract.matches("RecipePage"));
        mvc.perform(json(post("/recipes"), ragu()).with(cashier()))
                .andExpect(status().isForbidden());
        mvc.perform(json(patch("/recipes/{id}", id), "{\"active\": false}").with(seller()))
                .andExpect(status().isForbidden());
    }

    @Test
    void theCostIsForWhoSeesCosts() throws Exception {
        var id = create(ragu());

        mvc.perform(get("/recipes/{id}/cost", id).with(cashier()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.complete").value(true))
                .andExpect(jsonPath("$.lines[1].costPerUnit").value("0.0025"))
                .andExpect(jsonPath("$.ingredients").value("15.4"))
                .andExpect(ApiContract.matches("RecipeCost"));
        mvc.perform(get("/recipes/{id}/cost", id).with(seller())).andExpect(status().isForbidden());
    }

    @Test
    void aNewVersionKeepsTheHistory() throws Exception {
        var id = create(ragu());
        var formula =
                """
                {"yield": {"quantity": "3", "unit": "kg"},
                 "portionSize": {"quantity": "150", "unit": "g"}, "minutes": 100,
                 "lines": [{"itemId": "%s", "quantity": "1500", "unit": "g"}]}
                """
                        .formatted(beef);

        mvc.perform(json(post("/recipes/{id}/versions", id), formula).with(admin()))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("version=2")))
                .andExpect(jsonPath("$.currentVersion").value(2))
                .andExpect(ApiContract.matches("Recipe"));
        mvc.perform(get("/recipes/{id}/versions", id).with(seller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].number").value(2))
                .andExpect(jsonPath("$[1].number").value(1));
        mvc.perform(get("/recipes/{id}", id).param("version", "1").with(seller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version.number").value(1))
                .andExpect(jsonPath("$.version.lines.length()").value(2));
        mvc.perform(get("/recipes/{id}", id).param("version", "9").with(seller()))
                .andExpect(status().isBadRequest())
                .andExpect(ApiContract.matches("Problem"));
    }

    @Test
    void renamesAndInactivatesWithoutANewVersion() throws Exception {
        var id = create(ragu());

        mvc.perform(
                        json(patch("/recipes/{id}", id), "{\"name\": \"Ragú\", \"active\": false}")
                                .with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ragú"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.currentVersion").value(1))
                .andExpect(ApiContract.matches("RecipeSummary"));
    }

    @Test
    void aQuantityInAnotherDimensionIsRejectedOnItsField() throws Exception {
        var body = ragu().replace("\"400\", \"unit\": \"g\"", "\"400\", \"unit\": \"ml\"");

        mvc.perform(json(post("/recipes"), body).with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("formula.lines[1].unit"))
                .andExpect(ApiContract.matches("Problem"));
    }

    @Test
    void theNameIsUnique() throws Exception {
        create(ragu());

        mvc.perform(json(post("/recipes"), ragu()).with(admin()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RECIPE_ALREADY_EXISTS"))
                .andExpect(ApiContract.matches("Problem"));
    }

    @Test
    void aBodyCannotCarryEmptyLinesOrEndlessMealTimes() throws Exception {
        var emptyLine = ragu().replace("\"lines\": [", "\"lines\": [null, ");
        mvc.perform(json(post("/recipes"), emptyLine).with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(ApiContract.matches("Problem"));

        var ids = new StringBuilder();
        for (int i = 0; i <= Recipe.MEAL_TIMES_MAX; i++) {
            ids.append(i == 0 ? "" : ",").append('"').append(UUID.randomUUID()).append('"');
        }
        var manyMealTimes =
                ragu().replace(
                                "\"mode\": \"BATCH\"",
                                "\"mode\": \"BATCH\", \"mealTimeIds\": [" + ids + "]");
        mvc.perform(json(post("/recipes"), manyMealTimes).with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("mealTimeIds"))
                .andExpect(ApiContract.matches("Problem"));
    }

    @Test
    void anUnknownRecipeIsNotFound() throws Exception {
        mvc.perform(get("/recipes/{id}", UUID.randomUUID()).with(seller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RECIPE_NOT_FOUND"))
                .andExpect(ApiContract.matches("Problem"));
    }
}
