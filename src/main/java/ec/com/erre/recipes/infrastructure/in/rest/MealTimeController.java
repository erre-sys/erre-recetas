package ec.com.erre.recipes.infrastructure.in.rest;

import ec.com.erre.recipes.application.MealTimeService;
import ec.com.erre.recipes.domain.MealTime;
import ec.com.erre.recipes.infrastructure.security.Permissions;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** "Aplica para": {@code /meal-times}. Everyone reads them; ADMIN keeps the list. */
@RestController
@RequestMapping("/meal-times")
public class MealTimeController {

    private static final String CAN_EDIT = "hasAuthority('" + Permissions.SETTINGS_EDIT + "')";

    private final MealTimeService mealTimes;

    public MealTimeController(MealTimeService mealTimes) {
        this.mealTimes = mealTimes;
    }

    /** The active ones; with {@code includeInactive=true}, all of them. */
    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.RECIPES_READ + "')")
    public List<MealTimeResponse> list(
            @RequestParam(name = "includeInactive", defaultValue = "false")
                    boolean includeInactive) {
        return mealTimes.list(includeInactive).stream().map(MealTimeResponse::from).toList();
    }

    @PostMapping
    @PreAuthorize(CAN_EDIT)
    public ResponseEntity<MealTimeResponse> create(@Valid @RequestBody MealTimeCreate request) {
        var created = mealTimes.create(request.name().strip(), request.position());
        var location =
                ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{id}")
                        .buildAndExpand(created.id())
                        .toUri();
        return ResponseEntity.created(location).body(MealTimeResponse.from(created));
    }

    @PatchMapping("/{id}")
    @PreAuthorize(CAN_EDIT)
    public MealTimeResponse update(
            @PathVariable("id") UUID id, @Valid @RequestBody MealTimeChanges request) {
        return MealTimeResponse.from(
                mealTimes.update(
                        id,
                        request.name() == null ? null : request.name().strip(),
                        request.position(),
                        request.active()));
    }

    /** Body of {@code POST /meal-times} (contract: {@code MealTimeCreate}). */
    record MealTimeCreate(
            @NotBlank(message = "{field.required}")
                    @Size(max = MealTime.NAME_MAX, message = "{mealTime.name.invalid}")
                    String name,
            @Min(value = 0, message = "{position.invalid}") Integer position) {}

    /** Body of {@code PATCH /meal-times/{id}} (contract: {@code MealTimeChanges}). */
    record MealTimeChanges(
            @Pattern(regexp = ApiPatterns.NOT_BLANK, message = "{mealTime.name.invalid}")
                    @Size(max = MealTime.NAME_MAX, message = "{mealTime.name.invalid}")
                    String name,
            @Min(value = 0, message = "{position.invalid}") Integer position,
            Boolean active) {}

    /** Contract: {@code MealTime}. */
    record MealTimeResponse(UUID id, String name, int position, boolean active) {

        static MealTimeResponse from(MealTime mealTime) {
            return new MealTimeResponse(
                    mealTime.id(), mealTime.name(), mealTime.position(), mealTime.active());
        }
    }
}
