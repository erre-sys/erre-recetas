package ec.com.erre.recipes.application;

import java.time.Duration;
import java.util.List;

/**
 * Something to look at in the bell, like the alerts of inventory (same shape, so erre-web shows
 * both together). Only alerts with something to look at exist.
 *
 * @param count how many batches
 * @param names the first few recipes, to say which ones
 * @param window the time the alert looks at: the last days for REJECTED, the wait for PENDING
 */
public record Alert(Kind kind, int count, List<String> names, Duration window) {

    /** What the alert is about, from the most urgent. */
    public enum Kind {
        BATCH_REJECTED(Severity.DANGER),
        BATCH_PENDING(Severity.WARNING);

        private final Severity severity;

        Kind(Severity severity) {
            this.severity = severity;
        }

        public Severity severity() {
            return severity;
        }
    }

    /** DANGER: already happened; WARNING: something waits longer than it should. */
    public enum Severity {
        DANGER,
        WARNING
    }

    public Alert {
        if (kind == null || count <= 0 || window == null) {
            throw new IllegalArgumentException("An alert has a kind and something to look at");
        }
        names = names == null ? List.of() : List.copyOf(names);
    }
}
