package ec.com.erre.recipes.infrastructure.in.rest;

import static org.assertj.core.api.Assertions.assertThat;

import ec.com.erre.recipes.application.Alert;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class AlertTextTest {

    @Test
    void theWindowIsSaidInSpanish() {
        assertThat(AlertController.AlertResponse.spanish(Duration.ofDays(7))).isEqualTo("7 días");
        assertThat(AlertController.AlertResponse.spanish(Duration.ofDays(1))).isEqualTo("1 día");
        assertThat(AlertController.AlertResponse.spanish(Duration.ofHours(2))).isEqualTo("2 horas");
        assertThat(AlertController.AlertResponse.spanish(Duration.ofMinutes(10)))
                .isEqualTo("10 minutos");
    }

    @Test
    void theDetailNamesTheRecipesAndTheWindow() {
        var alert =
                new Alert(
                        Alert.Kind.BATCH_PENDING,
                        1,
                        List.of("Ragú de res"),
                        Duration.ofMinutes(10));

        var response = AlertController.AlertResponse.from(alert);

        assertThat(response.severity()).isEqualTo(Alert.Severity.WARNING);
        assertThat(response.detail())
                .isEqualTo("1 tanda espera a inventario hace más de 10 minutos: Ragú de res.");
    }
}
