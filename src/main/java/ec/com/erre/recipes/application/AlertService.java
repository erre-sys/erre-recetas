package ec.com.erre.recipes.application;

import ec.com.erre.recipes.domain.Batch;
import ec.com.erre.recipes.domain.BatchStatus;
import ec.com.erre.recipes.domain.port.BatchRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The alerts of recipes for the bell: batches rejected by inventory lately, and batches that wait
 * for inventory longer than they should (RabbitMQ or inventory may be down). How long, in {@link
 * AlertRules}.
 */
@Service
public class AlertService {

    /** How many recipe names an alert mentions. */
    static final int NAMES_MAX = 3;

    private final BatchRepository batches;
    private final Clock clock;
    private final AlertRules rules;

    public AlertService(BatchRepository batches, Clock clock, AlertRules rules) {
        this.batches = batches;
        this.clock = clock;
        this.rules = rules;
    }

    @Transactional(readOnly = true)
    public List<Alert> alerts() {
        var now = clock.instant();
        var alerts = new ArrayList<Alert>();
        add(
                alerts,
                Alert.Kind.BATCH_REJECTED,
                rules.rejectedWindow(),
                batches.findByStatus(BatchStatus.REJECTED, now.minus(rules.rejectedWindow()), now));
        add(
                alerts,
                Alert.Kind.BATCH_PENDING,
                rules.pendingAfter(),
                batches.findByStatus(
                        BatchStatus.PENDING, Instant.EPOCH, now.minus(rules.pendingAfter())));
        return alerts;
    }

    private static void add(
            List<Alert> alerts, Alert.Kind kind, Duration window, List<Batch> found) {
        if (found.isEmpty()) {
            return;
        }
        var names = found.stream().map(Batch::recipeName).distinct().limit(NAMES_MAX).toList();
        alerts.add(new Alert(kind, found.size(), names, window));
    }
}
