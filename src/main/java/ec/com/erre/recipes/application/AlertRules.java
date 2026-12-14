package ec.com.erre.recipes.application;

import java.time.Duration;

/**
 * When a batch is something to look at in the bell. Set per installation ({@code erre.alerts.*}).
 *
 * @param rejectedWindow how long a rejected batch stays in the bell
 * @param pendingAfter how long a batch may wait for inventory before it is an alert
 */
public record AlertRules(Duration rejectedWindow, Duration pendingAfter) {

    public AlertRules {
        if (rejectedWindow == null
                || pendingAfter == null
                || rejectedWindow.isNegative()
                || rejectedWindow.isZero()
                || pendingAfter.isNegative()
                || pendingAfter.isZero()) {
            throw new IllegalArgumentException("The alert windows must be longer than zero");
        }
    }
}
