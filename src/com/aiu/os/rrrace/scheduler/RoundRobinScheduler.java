package com.aiu.os.rrrace.scheduler;

import com.aiu.os.rrrace.config.RaceConfig;
import com.aiu.os.rrrace.environment.TrackEnvironment;
import com.aiu.os.rrrace.environment.WeatherUpdateThread;
import com.aiu.os.rrrace.model.Car;
import com.aiu.os.rrrace.sync.RaceSnapshot;
import com.aiu.os.rrrace.sync.RaceState;
import com.aiu.os.rrrace.thread.CarThread;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * Core Round-Robin Scheduler.
 * Runs directly on the main thread (or caller thread), assigns cyclic time quanta
 * to eligible (non-finished) car threads, skips finished cars, handles race termination,
 * and safely joins every created worker thread on exit.
 * Owned by: Abdulrahman Mohamed (24100577)
 */
public class RoundRobinScheduler {
    private final RaceConfig config;
    private final Consumer<RaceSnapshot> onUpdate;

    private final List<Thread> managedCarThreads = new ArrayList<>();
    private Thread weatherThread;
    private WeatherUpdateThread weatherWorker;
    private RaceState raceState;
    private TrackEnvironment environment;

    private volatile boolean stopRequested = false;
    private volatile boolean allThreadsStarted = false;
    private volatile boolean allThreadsTerminated = false;

    // Lab 7-inspired Dispatcher & Scheduler performance metrics
    private volatile int totalDispatchCount = 0;
    private volatile int skippedFinishedCount = 0;
    private volatile long totalDispatchOverheadNanos = 0L;
    private volatile long totalRaceDurationNanos = 0L;

    public RoundRobinScheduler(RaceConfig config, Consumer<RaceSnapshot> onUpdate) {
        this.config = config;
        this.onUpdate = onUpdate;
    }

    public RaceSnapshot runRace() {
        String schedulerThreadName = Thread.currentThread().getName();
        List<Car> cars = config.instantiateCars();

        this.environment = new TrackEnvironment(
                config.isBonusEnabled(),
                config.getFinishLineDistance(),
                config.getRandomSeed()
        );
        this.raceState = new RaceState(
                cars,
                config.getFinishLineDistance(),
                config.getTimeQuantumSteps(),
                environment,
                schedulerThreadName
        );

        stopRequested = false;
        allThreadsStarted = false;
        allThreadsTerminated = false;
        totalDispatchCount = 0;
        skippedFinishedCount = 0;
        totalDispatchOverheadNanos = 0L;
        totalRaceDurationNanos = 0L;
        managedCarThreads.clear();

        long raceStartNanos = System.nanoTime();

        // Start one dedicated thread per car
        for (int i = 0; i < cars.size(); i++) {
            Car car = cars.get(i);
            CarThread worker = new CarThread(i, raceState, environment, config.getStepDelayMs(), onUpdate);
            Thread t = new Thread(worker, "CarThread-" + car.getId());
            managedCarThreads.add(t);
            t.start();
        }

        // Start separate WeatherUpdateThread if bonus features are enabled
        if (config.isBonusEnabled()) {
            weatherWorker = new WeatherUpdateThread(
                    raceState, environment, config.getWeatherIntervalMs(), onUpdate);
            weatherThread = new Thread(weatherWorker, "WeatherUpdateThread");
            weatherThread.start();
        }

        allThreadsStarted = true;
        emitUpdate();

        boolean completedNormally = false;
        String terminationReason = "Race stopped manually.";
        int cycleNumber = 0;
        int turnNumber = 0;

        try {
            while (!stopRequested && !Thread.currentThread().isInterrupted()) {
                if (raceState.areAllCarsFinished()) {
                    completedNormally = true;
                    terminationReason = "All cars finished! Round-Robin scheduler completed cleanly.";
                    break;
                }
                if (config.isStopOnFirstWinner() && raceState.hasWinner()) {
                    completedNormally = true;
                    terminationReason = "Winner identified! Stopping immediately per configuration.";
                    break;
                }

                cycleNumber++;
                boolean anyCarScheduledThisCycle = false;

                for (int i = 0; i < cars.size(); i++) {
                    if (stopRequested || Thread.currentThread().isInterrupted()) {
                        break;
                    }
                    if (config.isStopOnFirstWinner() && raceState.hasWinner()) {
                        completedNormally = true;
                        terminationReason = "Winner identified! Stopping immediately per configuration.";
                        break;
                    }
                    if (raceState.isCarFinished(i)) {
                        // Skip finished cars in later cycles
                        skippedFinishedCount++;
                        continue;
                    }

                    anyCarScheduledThisCycle = true;
                    turnNumber++;

                    long dispatchStartNanos = System.nanoTime();
                    boolean stillRunning = raceState.grantTurnAndWait(i, cycleNumber, turnNumber);
                    totalDispatchOverheadNanos += (System.nanoTime() - dispatchStartNanos);
                    totalDispatchCount++;
                    emitUpdate();

                    if (!stillRunning) {
                        break;
                    }
                    if (config.isStopOnFirstWinner() && raceState.hasWinner()) {
                        completedNormally = true;
                        terminationReason = "Winner identified! Stopping immediately per configuration.";
                        break;
                    }
                }

                if (!anyCarScheduledThisCycle && raceState.areAllCarsFinished()) {
                    completedNormally = true;
                    terminationReason = "All cars finished! Round-Robin scheduler completed cleanly.";
                    break;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            terminationReason = "Scheduler interrupted.";
        } finally {
            // Wake every blocked thread and join safely
            raceState.signalRaceEnd(completedNormally, terminationReason);

            if (weatherWorker != null) {
                weatherWorker.requestStop();
            }
            if (weatherThread != null) {
                weatherThread.interrupt();
            }
            if (!completedNormally || config.isStopOnFirstWinner()) {
                for (Thread t : managedCarThreads) {
                    if (t.isAlive()) {
                        t.interrupt();
                    }
                }
            }

            boolean allJoined = true;
            for (Thread t : managedCarThreads) {
                try {
                    t.join(5000L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                if (t.isAlive()) {
                    allJoined = false;
                }
            }
            if (weatherThread != null) {
                try {
                    weatherThread.join(5000L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                if (weatherThread.isAlive()) {
                    allJoined = false;
                }
            }
            allThreadsTerminated = allJoined;
            totalRaceDurationNanos = Math.max(0L, System.nanoTime() - raceStartNanos);
            raceState.logMessage(getSchedulerMetricsSummary());
            raceState.logMessage("Thread cleanup verified: allThreadsTerminated=" + allJoined);
            emitUpdate();
        }

        return raceState.createSnapshot();
    }

    public void setPaused(boolean paused) {
        if (raceState != null) {
            raceState.setPaused(paused);
            emitUpdate();
        }
    }

    public boolean isPaused() {
        return raceState != null && raceState.isPaused();
    }

    public void requestStop() {
        stopRequested = true;
        if (weatherWorker != null) {
            weatherWorker.requestStop();
        }
        if (raceState != null) {
            raceState.signalRaceEnd(false, "Race stop requested by user.");
        }
        if (weatherThread != null) {
            weatherThread.interrupt();
        }
        for (Thread t : managedCarThreads) {
            t.interrupt();
        }
    }

    public RaceSnapshot getCurrentSnapshot() {
        return (raceState != null) ? raceState.createSnapshot() : null;
    }

    public RaceState getRaceState() {
        return raceState;
    }

    public TrackEnvironment getEnvironment() {
        return environment;
    }

    public List<Thread> getManagedCarThreads() {
        return Collections.unmodifiableList(managedCarThreads);
    }

    public Thread getWeatherThread() {
        return weatherThread;
    }

    public boolean wereAllThreadsStarted() {
        return allThreadsStarted;
    }

    public boolean areAllThreadsTerminated() {
        return allThreadsTerminated;
    }

    public int getTotalDispatchCount() {
        return totalDispatchCount;
    }

    public int getSkippedFinishedCount() {
        return skippedFinishedCount;
    }

    public double getTotalRaceDurationMs() {
        return totalRaceDurationNanos / 1_000_000.0;
    }

    public double getAverageTurnDurationMs() {
        if (totalDispatchCount == 0) {
            return 0.0;
        }
        return (totalDispatchOverheadNanos / (double) totalDispatchCount) / 1_000_000.0;
    }

    public String getSchedulerMetricsSummary() {
        return String.format(
                "Scheduler Metrics (Lab 7): dispatches=%d, skippedFinished=%d, avgTurn=%.2f ms, totalRace=%.2f ms",
                totalDispatchCount,
                skippedFinishedCount,
                getAverageTurnDurationMs(),
                getTotalRaceDurationMs()
        );
    }

    private void emitUpdate() {
        if (onUpdate != null && raceState != null) {
            onUpdate.accept(raceState.createSnapshot());
        }
    }
}
