package ec.com.erre.recipes;

import static ec.com.erre.recipes.ApiTokens.admin;
import static ec.com.erre.recipes.ApiTokens.cashier;
import static ec.com.erre.recipes.ApiTokens.seller;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import ec.com.erre.recipes.application.ProductionAnswers;
import ec.com.erre.recipes.application.ProductionEvents.ProductionApplied;
import ec.com.erre.recipes.application.ProductionEvents.ProductionRejected;
import ec.com.erre.recipes.domain.Dimension;
import ec.com.erre.recipes.domain.Ingredient;
import ec.com.erre.recipes.domain.IngredientKind;
import ec.com.erre.recipes.domain.port.IngredientRepository;
import ec.com.erre.recipes.domain.port.ReceivedEvent;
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
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * Batches end to end (security, validation, PostgreSQL): register, the event left in the outbox,
 * the answer of inventory, and the alerts, each response checked against the contract. Every test
 * rolls back.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class BatchesApiTest {

    private static final Instant NOW = Instant.parse("2026-12-14T03:00:00Z");

    @Autowired WebApplicationContext context;
    @Autowired UnitCopyRepository units;
    @Autowired IngredientRepository ingredients;
    @Autowired ProductionAnswers.Applied applied;
    @Autowired ProductionAnswers.Rejected rejected;
    @Autowired JdbcClient jdbc;

    private MockMvc mvc;
    private final UUID flour = UUID.randomUUID();
    private final UUID water = UUID.randomUUID();
    private final UUID dough = UUID.randomUUID();
    private String recipeId;

    @BeforeEach
    void setUp() throws Exception {
        mvc =
                MockMvcBuilders.webAppContextSetup(context)
                        .apply(SecurityMockMvcConfigurers.springSecurity())
                        .build();
        StandardUnits.copy(units, NOW);
        ingredients.save(item(flour, "Harina", IngredientKind.PURCHASED, Dimension.MASS, "g"));
        ingredients.save(item(water, "Agua", IngredientKind.PURCHASED, Dimension.VOLUME, "ml"));
        ingredients.save(item(dough, "Masa", IngredientKind.PREPARED, Dimension.MASS, "g"));
        var body =
                """
                {"name": "Masa de focaccia", "mode": "BATCH", "producedItemId": "%s",
                 "formula": {"yield": {"quantity": "1", "unit": "kg"},
                 "portionSize": {"quantity": "100", "unit": "g"}, "minutes": 20,
                 "lines": [{"itemId": "%s", "quantity": "600", "unit": "g"},
                           {"itemId": "%s", "quantity": "400", "unit": "ml"}]}}
                """
                        .formatted(dough, flour, water);
        var result =
                mvc.perform(json(post("/recipes"), body).with(admin()))
                        .andExpect(status().isCreated())
                        .andReturn();
        recipeId =
                JsonPath.read(
                        result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.id");
    }

    private static Ingredient item(
            UUID id, String name, IngredientKind kind, Dimension dimension, String unit) {
        return new Ingredient(
                id,
                name,
                kind,
                null,
                unit,
                dimension,
                null,
                new BigDecimal("100"),
                null,
                false,
                true,
                NOW);
    }

    private static MockHttpServletRequestBuilder json(
            MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body).with(csrf());
    }

    private String register(String quantity, String unit) throws Exception {
        var result =
                mvc.perform(
                                json(
                                                post("/batches"),
                                                """
                                                {"recipeId": "%s",
                                                 "quantity": {"quantity": "%s", "unit": "%s"}}
                                                """
                                                        .formatted(recipeId, quantity, unit))
                                        .with(admin()))
                        .andExpect(status().isCreated())
                        .andExpect(header().string("Location", containsString("/batches/")))
                        .andExpect(jsonPath("$.status").value("PENDING"))
                        .andExpect(jsonPath("$.answer").value(nullValue()))
                        .andExpect(ApiContract.matches("Batch"))
                        .andReturn();
        return JsonPath.read(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.id");
    }

    @Test
    void theAdminRegistersABatchAndItWaitsInTheOutbox() throws Exception {
        var id = register("2.5", "kg");

        mvc.perform(get("/batches/{id}", id).with(seller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity.quantity").value("2500"))
                .andExpect(jsonPath("$.consumptions[0].itemId").value(flour.toString()))
                .andExpect(jsonPath("$.consumptions[0].quantity.quantity").value("1500"))
                .andExpect(jsonPath("$.consumptions[1].quantity.unit").value("ml"))
                .andExpect(ApiContract.matches("Batch"));
        var payload =
                jdbc.sql(
                                "SELECT payload::text FROM outbox"
                                        + " WHERE type = 'recipes.production.registered'"
                                        + " ORDER BY position DESC LIMIT 1")
                        .query(String.class)
                        .single();
        assertThat(payload).contains(id).contains(dough.toString()).contains("\"1500\"");
    }

    @Test
    void onlyTheAdminRegistersBatches() throws Exception {
        var body =
                "{\"recipeId\": \"%s\", \"quantity\": {\"quantity\": \"1\", \"unit\": \"kg\"}}"
                        .formatted(recipeId);
        mvc.perform(json(post("/batches"), body).with(cashier())).andExpect(status().isForbidden());
        mvc.perform(json(post("/batches"), body).with(seller())).andExpect(status().isForbidden());
    }

    @Test
    void aQuantityInAnotherDimensionIsRejected() throws Exception {
        var body =
                "{\"recipeId\": \"%s\", \"quantity\": {\"quantity\": \"1\", \"unit\": \"ml\"}}"
                        .formatted(recipeId);
        mvc.perform(json(post("/batches"), body).with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("quantity.unit"))
                .andExpect(ApiContract.matches("Problem"));
    }

    @Test
    void theAnswerOfInventoryShowsTheCostOnlyToWhoSeesCosts() throws Exception {
        var id = UUID.fromString(register("1", "kg"));
        applied.handle(
                new ReceivedEvent<>(
                        UUID.randomUUID(),
                        NOW,
                        new ProductionApplied(
                                id, UUID.randomUUID(), 7, "1000", "g", "0.0007", "0.000784")));

        mvc.perform(get("/batches/{id}", id).with(cashier()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.answer.productionNumber").value(7))
                .andExpect(jsonPath("$.answer.unitCost").value("0.0007"))
                .andExpect(ApiContract.matches("Batch"));
        mvc.perform(get("/batches").param("status", "APPLIED").with(seller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(id.toString()))
                .andExpect(jsonPath("$.content[0].answer.unitCost").value(nullValue()))
                .andExpect(ApiContract.matches("BatchPage"));
    }

    @Test
    void aRejectedBatchIsAnAlertOfTheBell() throws Exception {
        var id = UUID.fromString(register("1", "kg"));
        rejected.handle(
                new ReceivedEvent<>(
                        UUID.randomUUID(),
                        NOW,
                        new ProductionRejected(
                                id,
                                "INSUFFICIENT_STOCK",
                                "No alcanza Harina: hay 100 g y la tanda necesita 600 g.",
                                flour,
                                null,
                                "100",
                                "600",
                                "g")));

        mvc.perform(get("/batches/{id}", id).with(seller()))
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.answer.rejectionCode").value("INSUFFICIENT_STOCK"))
                .andExpect(ApiContract.matches("Batch"));
        mvc.perform(get("/alerts").with(seller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].kind").value("BATCH_REJECTED"))
                .andExpect(jsonPath("$[0].severity").value("DANGER"))
                .andExpect(jsonPath("$[0].detail", containsString("Masa de focaccia")))
                .andExpect(ApiContract.matches("AlertList"));
    }

    @Test
    void anUnknownBatchIsNotFound() throws Exception {
        mvc.perform(get("/batches/{id}", UUID.randomUUID()).with(seller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BATCH_NOT_FOUND"))
                .andExpect(ApiContract.matches("Problem"));
    }
}
