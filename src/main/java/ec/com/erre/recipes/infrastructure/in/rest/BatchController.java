package ec.com.erre.recipes.infrastructure.in.rest;

import ec.com.erre.recipes.application.BatchInput;
import ec.com.erre.recipes.application.BatchService;
import ec.com.erre.recipes.domain.Batch;
import ec.com.erre.recipes.domain.BatchStatus;
import ec.com.erre.recipes.domain.Decimals;
import ec.com.erre.recipes.domain.port.BatchSearch;
import ec.com.erre.recipes.infrastructure.security.Permissions;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Batches (tandas): {@code /batches}. Registering one sends it to inventory, which answers later;
 * the batch is PENDING until then. Everyone sees them; the unit cost, with {@code costs:read}.
 */
@RestController
@RequestMapping("/batches")
public class BatchController {

    private static final String CAN_READ = "hasAuthority('" + Permissions.RECIPES_READ + "')";

    private final BatchService batches;

    public BatchController(BatchService batches) {
        this.batches = batches;
    }

    @GetMapping
    @PreAuthorize(CAN_READ)
    public PageResponse<BatchResponse> list(
            @RequestParam(name = "recipeId", required = false) UUID recipeId,
            @RequestParam(name = "status", required = false) BatchStatus status,
            @RequestParam(name = "page", defaultValue = "0")
                    @Min(value = 0, message = "{page.invalid}")
                    int page,
            @RequestParam(name = "size", defaultValue = "" + ApiPatterns.PAGE_SIZE_DEFAULT)
                    @Min(value = 1, message = "{size.invalid}")
                    @Max(value = ApiPatterns.PAGE_SIZE_MAX, message = "{size.invalid}")
                    int size,
            Authentication user) {
        boolean costs = Permissions.granted(user, Permissions.COSTS_READ);
        return PageResponse.of(
                batches.search(new BatchSearch(recipeId, status, page, size)),
                batch -> BatchResponse.from(batch, costs));
    }

    @GetMapping("/{id}")
    @PreAuthorize(CAN_READ)
    public BatchResponse get(@PathVariable("id") UUID id, Authentication user) {
        return BatchResponse.from(
                batches.get(id), Permissions.granted(user, Permissions.COSTS_READ));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.BATCHES_REGISTER + "')")
    public ResponseEntity<BatchResponse> register(
            @Valid @RequestBody BatchCreate request, Authentication user) {
        var batch =
                batches.register(
                        new BatchInput(
                                request.recipeId(),
                                request.quantity().toInput(),
                                request.lotCode(),
                                request.expiryDate(),
                                request.note()),
                        user.getName());
        var location =
                ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{id}")
                        .buildAndExpand(batch.id())
                        .toUri();
        return ResponseEntity.created(location)
                .body(BatchResponse.from(batch, Permissions.granted(user, Permissions.COSTS_READ)));
    }

    /** Contract: {@code BatchCreate}. */
    record BatchCreate(
            @NotNull(message = "{field.required}") UUID recipeId,
            @NotNull(message = "{field.required}") @Valid QuantityRequest quantity,
            @Pattern(regexp = ApiPatterns.NOT_BLANK, message = "{lotCode.invalid}")
                    @Size(max = Batch.LOT_CODE_MAX, message = "{lotCode.invalid}")
                    String lotCode,
            LocalDate expiryDate,
            @Pattern(regexp = ApiPatterns.NOT_BLANK, message = "{batchNote.invalid}")
                    @Size(max = Batch.NOTE_MAX, message = "{batchNote.invalid}")
                    String note) {}

    /**
     * Contract: {@code Batch}.
     *
     * @param answer null while PENDING
     */
    record BatchResponse(
            UUID id,
            UUID recipeId,
            int recipeVersion,
            String recipeName,
            UUID producedItemId,
            QuantityResponse quantity,
            String lotCode,
            LocalDate expiryDate,
            String note,
            BatchStatus status,
            List<Used> consumptions,
            Answer answer,
            String createdBy,
            Instant createdAt) {

        record Used(UUID itemId, QuantityResponse quantity) {}

        /**
         * @param unitCost null without {@code costs:read}
         */
        record Answer(
                UUID productionId,
                Long productionNumber,
                String unitCost,
                String unitCostWithVat,
                String rejectionCode,
                String rejectionDetail,
                Instant answeredAt) {}

        static BatchResponse from(Batch batch, boolean costs) {
            var result = batch.result();
            return new BatchResponse(
                    batch.id(),
                    batch.recipeId(),
                    batch.recipeVersion(),
                    batch.recipeName(),
                    batch.producedItemId(),
                    QuantityResponse.of(batch.quantity(), batch.unit()),
                    batch.lotCode(),
                    batch.expiryDate(),
                    batch.note(),
                    batch.status(),
                    batch.consumptions().stream()
                            .map(used ->
                                    new Used(
                                            used.itemId(),
                                            QuantityResponse.of(used.quantity(), used.unit())))
                            .toList(),
                    result == null
                            ? null
                            : new Answer(
                                    result.productionId(),
                                    result.productionNumber(),
                                    costs ? Decimals.plain(result.unitCost()) : null,
                                    costs ? Decimals.plain(result.unitCostWithVat()) : null,
                                    result.rejectionCode(),
                                    result.rejectionDetail(),
                                    result.answeredAt()),
                    batch.createdBy(),
                    batch.createdAt());
        }
    }
}
