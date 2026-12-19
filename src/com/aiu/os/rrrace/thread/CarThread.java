package com.aiu.os.rrrace.thread;

import com.aiu.os.rrrace.environment.TrackEnvironment;
import com.aiu.os.rrrace.sync.RaceSnapshot;
import com.aiu.os.rrrace.sync.RaceState;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Worker thread representing a single racing car.
 * Blocks on RaceState's per-car Condition variable until granted a Round-Robin turn,
 * advances for the configured time quantum (in simulation steps), and signals completion.
 * Owned by: Adham (24100500)
 */
public class CarThread implements Runnable {
    private final int carIndex;
    private final RaceState raceState;
    private final TrackEnvironment environment;
    private final long stepDelayMs;
    private final Consumer<RaceSnapshot> onUpdate;
    private final AtomicInteger turnsExecuted = new AtomicInteger(0);
    private final AtomicInteger skippedTurnsCount = new AtomicInteger(0);
    private volatile boolean terminatedCleanly = false;

    public CarThread(int carIndex, RaceState raceState, TrackEnvironment environment,
                     long stepDelayMs, Consumer<RaceSnapshot> onUpdate) {
        this.carIndex = carIndex;
        this.raceState = raceState;
        this.environment = environment;
        this.stepDelayMs = Math.max(0L, stepDelayMs);
        this.onUpdate = onUpdate;
    }

    @Override
    public void run() {
        try {
            while (!Thread.currentThread().isInterrupted()) {
                boolean turnGranted = raceState.awaitCarTurn(carIndex);
                if (!turnGranted) {
                    break;
                }

                RaceState.TurnStartInfo startInfo = raceState.beginActiveCarTurn(carIndex);
                if (!startInfo.allowed) {
                    raceState.completeCarTurn(carIndex, startInfo.startPosition, "Turn aborted", false);
                    break;
                }

                if (startInfo.skipTurn) {
                    if (stepDelayMs > 0L) {
                        Thread.sleep(Math.min(stepDelayMs * 2L, 260L));
                    }
                    raceState.completeCarTurn(carIndex, startInfo.startPosition, startInfo.prefixNote, true);
                    skippedTurnsCount.incrementAndGet();
                    turnsExecuted.incrementAndGet();
                    emitUpdate();
                    continue;
                }

                StringBuilder turnNotes = new StringBuilder(startInfo.prefixNote);
                double[] turnBoostFactorRef = new double[]{1.0};
                boolean finishedDuringTurn = false;
                int quantumSteps = raceState.getTimeQuantumSteps();

                emitUpdate();

                for (int step = 1; step <= quantumSteps; step++) {
                    if (!raceState.isRaceRunning()) {
                        break;
                    }
                    if (stepDelayMs > 0L) {
                        Thread.sleep(stepDelayMs);
                    }
                    RaceState.StepResult result = raceState.advanceActiveCarOneStep(
                            carIndex, environment, turnBoostFactorRef, turnNotes);
                    emitUpdate();
                    if (!result.updated || result.finished) {
                        finishedDuringTurn = result.finished;
                        break;
                    }
                }

                raceState.completeCarTurn(carIndex, startInfo.startPosition, turnNotes.toString(), false);
                turnsExecuted.incrementAndGet();
                emitUpdate();

                if (finishedDuringTurn || raceState.isCarFinished(carIndex)) {
                    break;
                }
            }
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } finally {
            terminatedCleanly = true;
        }
    }

    public int getCarIndex() {
        return carIndex;
    }

    public int getTurnsExecuted() {
        return turnsExecuted.get();
    }

    public int getSkippedTurnsCount() {
        return skippedTurnsCount.get();
    }

    public boolean isTerminatedCleanly() {
        return terminatedCleanly;
    }

    private void emitUpdate() {
        if (onUpdate != null) {
            onUpdate.accept(raceState.createSnapshot());
        }
    }
}
