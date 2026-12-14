package ec.com.erre.recipes.domain;

/** Where a batch is: waiting for inventory, produced there, or rejected by it with its reason. */
public enum BatchStatus {
    PENDING,
    APPLIED,
    REJECTED
}
