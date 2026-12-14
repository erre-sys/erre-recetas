package ec.com.erre.recipes;

import static ec.com.erre.recipes.ApiTokens.admin;
import static ec.com.erre.recipes.ApiTokens.cashier;
import static ec.com.erre.recipes.ApiTokens.seller;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ec.com.erre.recipes.domain.Dimension;
import ec.com.erre.recipes.domain.Ingredient;
import ec.com.erre.recipes.domain.IngredientCost;
import ec.com.erre.recipes.domain.IngredientKind;
import ec.com.erre.recipes.domain.Unit;
import ec.com.erre.recipes.domain.port.IngredientRepository;
import ec.com.erre.recipes.domain.port.UnitCopyRepository;
import java.math.BigDecimal;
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
 * The base of recipes end to end (security, validation, PostgreSQL): the copy of inventory, the
 * cost settings and the meal times, each response checked against the contract. Every test rolls
 * back.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class RecipesBaseApiTest {

    private static final Instant NOW = Instant.parse("2026-12-13T15:00:00Z");

    @Autowired WebApplicationContext context;
    @Autowired UnitCopyRepository units;
    @Autowired IngredientRepository ingredients;

    private MockMvc mvc;
    private final UUID lemon = UUID.randomUUID();
    private final UUID ragu = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        mvc =
                MockMvcBuilders.webAppContextSetup(context)
                        .apply(SecurityMockMvcConfigurers.springSecurity())
                        .build();
        units.save(new Unit("g", "Gramo", Dimension.MASS, BigDecimal.ONE, true, true, NOW));
        units.save(
                new Unit(
                        "kg",
                        "Kilogramo",
                        Dimension.MASS,
                        new BigDecimal("1000"),
                        true,
                        true,
                        NOW));
        units.save(new Unit("ml", "Mililitro", Dimension.VOLUME, BigDecimal.ONE, true, true, NOW));
        ingredients.save(item(lemon, "Limón sutil", IngredientKind.PURCHASED, null));
        ingredients.save(item(ragu, "Ragú de res", IngredientKind.PREPARED, new BigDecimal("150")));
        ingredients.saveCost(
                new IngredientCost(
                        lemon,
                        new BigDecimal("0.004000"),
                        new BigDecimal("0.004480"),
                        new BigDecimal("0.0042"),
                        new BigDecimal("0.004704"),
                        NOW));
    }

    private static Ingredient item(UUID id, String name, IngredientKind kind, BigDecimal portion) {
        return new Ingredient(
                id,
                name,
                kind,
                UUID.randomUUID(),
                "g",
                Dimension.MASS,
                null,
                new BigDecimal("100"),
                portion,
                kind == IngredientKind.PREPARED,
                true,
                NOW);
    }

    private static MockHttpServletRequestBuilder json(
            MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body).with(csrf());
    }

    // --- Copy of inventory --------------------------------------------------------------------

    @Test
    void everyRoleSeesTheUnitsByDimensionAndFactor() throws Exception {
        mvc.perform(get("/units").with(seller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("g"))
                .andExpect(jsonPath("$[1].code").value("kg"))
                .andExpect(jsonPath("$[1].baseFactor").value("1000"))
                .andExpect(jsonPath("$[2].code").value("ml"))
                .andExpect(ApiContract.matches("UnitList"));
    }

    @Test
    void theAdminSeesTheCostsOfAnIngredient() throws Exception {
        mvc.perform(get("/ingredients/{id}", lemon).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Limón sutil"))
                .andExpect(jsonPath("$.cost.averageCost").value("0.004"))
                .andExpect(jsonPath("$.cost.lastCostWithVat").value("0.004704"))
                .andExpect(ApiContract.matches("Ingredient"));
    }

    @Test
    void theSellerNeverSeesCosts() throws Exception {
        mvc.perform(get("/ingredients/{id}", lemon).with(seller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Limón sutil"))
                .andExpect(jsonPath("$.cost").value(nullValue()))
                .andExpect(ApiContract.matches("Ingredient"));
    }

    @Test
    void theSearchIgnoresCaseAndAccents() throws Exception {
        mvc.perform(get("/ingredients").param("text", "LIMON").with(cashier()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].itemId").value(lemon.toString()))
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(ApiContract.matches("IngredientPage"));
    }

    @Test
    void theListFiltersByKind() throws Exception {
        mvc.perform(
                        get("/ingredients")
                                .param("kind", "PREPARED")
                                .param("active", "true")
                                .with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Ragú de res"))
                .andExpect(jsonPath("$.content[0].portionSize").value("150"))
                .andExpect(jsonPath("$.content[0].cost").value(nullValue()));
    }

    @Test
    void anIngredientRecipesDoesNotHaveIsNotFound() throws Exception {
        mvc.perform(get("/ingredients/{id}", UUID.randomUUID()).with(admin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("INGREDIENT_NOT_FOUND"))
                .andExpect(ApiContract.matches("Problem"));
    }

    @Test
    void anOlderStateNeverReplacesTheCopy() {
        var earlier = NOW.minusSeconds(60);
        var older = item(lemon, "Limón viejo", IngredientKind.PURCHASED, null);

        assertThat(
                        ingredients.save(
                                new Ingredient(
                                        lemon,
                                        older.name(),
                                        older.kind(),
                                        older.categoryId(),
                                        "g",
                                        Dimension.MASS,
                                        null,
                                        BigDecimal.TEN,
                                        null,
                                        false,
                                        true,
                                        earlier)))
                .isFalse();
        assertThat(ingredients.findById(lemon).orElseThrow().ingredient().name())
                .isEqualTo("Limón sutil");
        assertThat(
                        units.save(
                                new Unit(
                                        "g",
                                        "Viejo",
                                        Dimension.MASS,
                                        BigDecimal.ONE,
                                        true,
                                        true,
                                        earlier)))
                .isFalse();
    }

    // --- Cost settings ---------------------------------------------------------------------------

    private static final String SETTINGS =
            """
            {"costPerMinute": "0.08", "contingencyPercent": "5", "targetFoodCostPercent": "30",
             "costBasis": "WITHOUT_VAT",
             "indirectCosts": [
               {"name": "Envase al vacío", "kind": "PER_PORTION", "value": "0.35"},
               {"name": "Merma", "kind": "PERCENT", "value": "3"}]}
            """;

    @Test
    void untilTheBusinessSetsThemTheDefaultsAreShown() throws Exception {
        mvc.perform(get("/cost-settings").with(cashier()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetFoodCostPercent").value("30"))
                .andExpect(jsonPath("$.costBasis").value("WITHOUT_VAT"))
                .andExpect(jsonPath("$.updatedBy").value(nullValue()))
                .andExpect(ApiContract.matches("CostSettings"));
    }

    @Test
    void theAdminReplacesTheCostSettings() throws Exception {
        mvc.perform(json(put("/cost-settings"), SETTINGS).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.costPerMinute").value("0.08"))
                .andExpect(jsonPath("$.indirectCosts[0].name").value("Envase al vacío"))
                .andExpect(jsonPath("$.indirectCosts[1].kind").value("PERCENT"))
                .andExpect(jsonPath("$.updatedBy").value("eromero"))
                .andExpect(ApiContract.matches("CostSettings"));

        mvc.perform(get("/cost-settings").with(admin()))
                .andExpect(jsonPath("$.indirectCosts.length()").value(2))
                .andExpect(jsonPath("$.contingencyPercent").value("5"));
    }

    @Test
    void theSellerDoesNotSeeTheCostSettingsAndOnlyTheAdminChangesThem() throws Exception {
        mvc.perform(get("/cost-settings").with(seller()))
                .andExpect(status().isForbidden())
                .andExpect(ApiContract.matches("Problem"));
        mvc.perform(json(put("/cost-settings"), SETTINGS).with(cashier()))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidSettingsAreRejectedFieldByField() throws Exception {
        mvc.perform(
                        json(
                                        put("/cost-settings"),
                                        """
                                        {"costPerMinute": "-1", "contingencyPercent": "101",
                                         "targetFoodCostPercent": "30", "costBasis": "WITHOUT_VAT",
                                         "indirectCosts": []}
                                        """)
                                .with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(ApiContract.matches("Problem"));
    }

    @Test
    void theTargetFoodCostCannotBeZero() throws Exception {
        mvc.perform(json(put("/cost-settings"), SETTINGS.replace("\"30\"", "\"0\"")).with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("targetFoodCostPercent"));
    }

    @Test
    void aPercentOverOneHundredIsRejectedOnItsField() throws Exception {
        mvc.perform(json(put("/cost-settings"), SETTINGS.replace("\"3\"", "\"150\"")).with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("indirectCosts[1].value"));
    }

    @Test
    void aRepeatedIndirectCostIsRejectedOnItsField() throws Exception {
        mvc.perform(
                        json(
                                        put("/cost-settings"),
                                        SETTINGS.replace("\"Merma\"", "\"envase al vacío\""))
                                .with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("indirectCosts[1].name"))
                .andExpect(
                        jsonPath("$.errors[0].message").value("Ya hay otro costo con ese nombre."))
                .andExpect(ApiContract.matches("Problem"));
    }

    // --- Meal times ---------------------------------------------------------------------------

    @Test
    void everyRoleSeesTheMealTimesInOrder() throws Exception {
        mvc.perform(get("/meal-times").with(seller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Desayuno"))
                .andExpect(jsonPath("$[3].name").value("Para picar"))
                .andExpect(ApiContract.matches("MealTimeList"));
    }

    @Test
    void theAdminAddsAMealTimeThatGoesLast() throws Exception {
        mvc.perform(json(post("/meal-times"), "{\"name\": \"  Brunch \"}").with(admin()))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("http://localhost/meal-times/")))
                .andExpect(jsonPath("$.name").value("Brunch"))
                .andExpect(jsonPath("$.position").value(4))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(ApiContract.matches("MealTime"));
    }

    @Test
    void aRepeatedMealTimeIsAConflict() throws Exception {
        mvc.perform(json(post("/meal-times"), "{\"name\": \"cena\"}").with(admin()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MEAL_TIME_ALREADY_EXISTS"))
                .andExpect(ApiContract.matches("Problem"));
    }

    @Test
    void anInactiveMealTimeLeavesTheListButNotTheFullOne() throws Exception {
        mvc.perform(
                        json(
                                        patch(
                                                "/meal-times/{id}",
                                                "7a1f0b3e-5d43-4f3a-9a51-0c6f2b1e0004"),
                                        "{\"active\": false}")
                                .with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(ApiContract.matches("MealTime"));

        mvc.perform(get("/meal-times").with(admin())).andExpect(jsonPath("$.length()").value(3));
        mvc.perform(get("/meal-times").param("includeInactive", "true").with(admin()))
                .andExpect(jsonPath("$.length()").value(4));
    }

    @Test
    void onlyTheAdminChangesTheMealTimes() throws Exception {
        mvc.perform(json(post("/meal-times"), "{\"name\": \"Brunch\"}").with(cashier()))
                .andExpect(status().isForbidden());
    }

    @Test
    void aBlankNameIsRejectedAndAnUnknownMealTimeIsNotFound() throws Exception {
        mvc.perform(json(post("/meal-times"), "{\"name\": \"  \"}").with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"));
        mvc.perform(
                        json(
                                        patch("/meal-times/{id}", UUID.randomUUID()),
                                        "{\"name\": \"Cena tarde\"}")
                                .with(admin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MEAL_TIME_NOT_FOUND"))
                .andExpect(ApiContract.matches("Problem"));
    }
}
