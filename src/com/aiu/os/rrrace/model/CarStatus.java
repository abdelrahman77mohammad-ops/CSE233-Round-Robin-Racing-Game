package com.aiu.os.rrrace.model;

/**
 * Execution state of a racing car thread within the Round-Robin scheduler.
 * Owned by: Adham (24100500)
 */
public enum CarStatus {
    /** Waiting in the ready pool until the scheduler signals its turn. */
    WAITING,
    /** Currently holding the active Round-Robin time quantum. */
    RUNNING,
    /** Temporarily blocked (e.g., obstacle penalty or engine breakdown). */
    BLOCKED,
    /** Reached or crossed the finish line; skipped in future cycles. */
    FINISHED;

    public boolean isEligibleForTurn() {
        return this != FINISHED;
    }

    public boolean isTerminal() {
        return this == FINISHED;
    }

    public String getBadgeLabel() {
        return switch (this) {
            case WAITING -> "WAIT";
            case RUNNING -> "RUN";
            case BLOCKED -> "BLOCK";
            case FINISHED -> "DONE";
        };
    }
}
