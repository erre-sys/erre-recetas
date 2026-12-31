package ec.com.erre.recipes.infrastructure.in.rest;

import ec.com.erre.recipes.application.RecipeEvents;
import ec.com.erre.recipes.infrastructure.security.Permissions;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The initial load of other services: {@code POST /event-replays}, public as {@code
 * /api/v1/recetas/event-replays}. The events go out with the outbox, a moment later.
 */
@RestController
public class EventReplayController {

    private final RecipeEvents events;

    public EventReplayController(RecipeEvents events) {
        this.events = events;
    }

    @PostMapping("/event-replays")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasAuthority('" + Permissions.EVENTS_REPLAY + "')")
    public EventReplayResponse replay() {
        return new EventReplayResponse(events.announceAll());
    }

    /** How many events were recorded (contract: {@code EventReplay}). */
    record EventReplayResponse(int recipes) {}
}
