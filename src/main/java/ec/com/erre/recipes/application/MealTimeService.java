package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.MealTime;
import ec.com.erre.recipes.domain.MealTimeAlreadyExistsException;
import ec.com.erre.recipes.domain.MealTimeNotFoundException;
import ec.com.erre.recipes.domain.port.MealTimeRepository;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The list of "aplica para" of the business. Permissions are checked by the REST adapter. */
@Service
@Transactional(readOnly = true)
public class MealTimeService {

    private final MealTimeRepository mealTimes;
    private final Supplier<UUID> ids;
    private final ApplicationEventPublisher changes;

    /**
     * Renaming one changes how the recipes are described: {@link RecipeEvents} tells the others.
     */
    @Autowired
    public MealTimeService(MealTimeRepository mealTimes, ApplicationEventPublisher changes) {
        this(mealTimes, UUID::randomUUID, changes);
    }

    /** With fixed ids, for the tests, without telling anyone. */
    MealTimeService(MealTimeRepository mealTimes, Supplier<UUID> ids) {
        this(mealTimes, ids, change -> {});
    }

    private MealTimeService(
            MealTimeRepository mealTimes, Supplier<UUID> ids, ApplicationEventPublisher changes) {
        this.mealTimes = mealTimes;
        this.ids = ids;
        this.changes = changes;
    }

    public List<MealTime> list(boolean includeInactive) {
        return mealTimes.findAll(includeInactive);
    }

    public MealTime get(UUID id) {
        return mealTimes.findById(id).orElseThrow(() -> new MealTimeNotFoundException(id));
    }

    /** A new one starts active; without position, it goes last. */
    @Transactional
    public MealTime create(String name, Integer position) {
        var id = ids.get();
        checkUnique(name, id);
        int at =
                position != null
                        ? position
                        : mealTimes.findAll(true).stream()
                                .mapToInt(mealTime -> mealTime.position() + 1)
                                .max()
                                .orElse(0);
        return mealTimes.save(new MealTime(id, name, at, true, null));
    }

    /** Only what comes changes; null leaves it as it is. */
    @Transactional
    public MealTime update(UUID id, String name, Integer position, Boolean active) {
        var mealTime = get(id);
        if (name != null) {
            checkUnique(name, id);
        }
        if (name == null && position == null && active == null) {
            return mealTime;
        }
        var saved = mealTimes.save(mealTime.with(name, position, active));
        changes.publishEvent(new RecipeEvents.AllTouched());
        return saved;
    }

    private void checkUnique(String name, UUID exceptId) {
        if (mealTimes.existsByName(name, exceptId)) {
            throw new MealTimeAlreadyExistsException(name);
        }
    }
}
