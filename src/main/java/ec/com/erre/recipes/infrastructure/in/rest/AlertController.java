package ec.com.erre.recipes.infrastructure.in.rest;

import ec.com.erre.recipes.application.Alert;
import ec.com.erre.recipes.application.AlertService;
import ec.com.erre.recipes.infrastructure.security.Permissions;
import java.time.Duration;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The alerts of recipes for the bell: {@code /alerts}, the same shape as the alerts of inventory,
 * so erre-web shows both together.
 */
@RestController
public class AlertController {

    private final AlertService alerts;

    public AlertController(AlertService alerts) {
        this.alerts = alerts;
    }

    @GetMapping("/alerts")
    @PreAuthorize("hasAuthority('" + Permissions.RECIPES_READ + "')")
    public List<AlertResponse> list() {
        return alerts.alerts().stream().map(AlertResponse::from).toList();
    }

    /** Contract: {@code Alert}. Title and detail in Spanish, ready to show. */
    record AlertResponse(
            Alert.Kind kind, Alert.Severity severity, int count, String title, String detail) {

        static AlertResponse from(Alert alert) {
            var names = String.join(", ", alert.names());
            var count = alert.count();
            var many = count > 1;
            return switch (alert.kind()) {
                case BATCH_REJECTED ->
                        response(
                                alert,
                                many ? "Tandas rechazadas" : "Tanda rechazada",
                                "%d %s por inventario hace menos de %s: %s."
                                        .formatted(
                                                count,
                                                many ? "tandas rechazadas" : "tanda rechazada",
                                                spanish(alert.window()),
                                                names));
                case BATCH_PENDING ->
                        response(
                                alert,
                                "Tandas sin respuesta",
                                "%d %s a inventario hace más de %s: %s."
                                        .formatted(
                                                count,
                                                many ? "tandas esperan" : "tanda espera",
                                                spanish(alert.window()),
                                                names));
            };
        }

        private static AlertResponse response(Alert alert, String title, String detail) {
            return new AlertResponse(
                    alert.kind(), alert.kind().severity(), alert.count(), title, detail);
        }

        /** 7 days → "7 días", 10 minutes → "10 minutos", 1 hour → "1 hora". */
        static String spanish(Duration window) {
            if (window.toDays() > 0 && window.equals(Duration.ofDays(window.toDays()))) {
                return plural(window.toDays(), "día", "días");
            }
            if (window.toHours() > 0 && window.equals(Duration.ofHours(window.toHours()))) {
                return plural(window.toHours(), "hora", "horas");
            }
            return plural(Math.max(1, window.toMinutes()), "minuto", "minutos");
        }

        private static String plural(long amount, String one, String many) {
            return amount + " " + (amount == 1 ? one : many);
        }
    }
}
