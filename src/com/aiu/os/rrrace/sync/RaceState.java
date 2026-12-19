package com.aiu.os.rrrace.sync;

import com.aiu.os.rrrace.environment.TrackEnvironment;
import com.aiu.os.rrrace.environment.TrackFeature;
import com.aiu.os.rrrace.environment.WeatherCondition;
import com.aiu.os.rrrace.model.Car;
import com.aiu.os.rrrace.model.CarStatus;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Shared race state protected by a fair ReentrantLock (Mutex) and Condition Variables.
 * Zero busy waiting: all waiting threads block via Condition.await() until signaled.
 * Owned by: Youssef El-Serafy (24100476)
 */
public class RaceState {
    private static final int MAX_LOG_ENTRIES = 120;
    private static final int MAX_TURN_HISTORY = 240;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final ReentrantLock lock = new ReentrantLock(true);
    private final Condition[] carTurnSignals;
    private final Condition turnCompletedSignal;
    private final Condition pauseResumedSignal;
    private final Condition weatherChangedSignal;

    private final List<Car> cars;
    private final double finishLineDistance;
    private final int timeQuantumSteps;
    private final boolean bonusEnabled;
    private final List<TrackFeature> trackFeatures;
    private final String schedulerThreadName;

    // Shared mutable state guarded by `lock`
    private int activeCarIndex = -1;
    private boolean turnInProgress = false;
    private int currentCycle = 0;
    private int currentTurn = 0;
    private WeatherCondition currentWeather = WeatherCondition.CLEAR;
    private int weatherVersion = 1;
    private boolean raceRunning = true;
    private boolean racePaused = false;
    private boolean raceCompleted = false;
    private String winnerName = null;
    private final List<Car> finishingOrder = new ArrayList<>();
    private final Deque<String> recentLogs = new ArrayDeque<>();
    private final List<TurnRecord> turnHistory = new ArrayList<>();

    // Safety & verification telemetry guarded by `lock`
    private int concurrentViolationCount = 0;
    private int weatherChangeCount = 0;
    private int weatherAckCount = 0;
    private int monotonicPositionViolationCount = 0;
    private int carWaitCount = 0;
    private int schedulerWaitCount = 0;
    private int pauseWaitCount = 0;
    private int signalDispatchCount = 0;

    public RaceState(List<Car> cars, double finishLineDistance, int timeQuantumSteps,
                     TrackEnvironment environment, String schedulerThreadName) {
        this.cars = new ArrayList<>(cars);
        this.finishLineDistance = finishLineDistance;
        this.timeQuantumSteps = timeQuantumSteps;
        this.bonusEnabled = environment.isBonusEnabled();
        this.trackFeatures = new ArrayList<>(environment.getFeatures());
        this.schedulerThreadName = schedulerThreadName;

        this.carTurnSignals = new Condition[cars.size()];
        for (int i = 0; i < cars.size(); i++) {
            this.carTurnSignals[i] = lock.newCondition();
        }
        this.turnCompletedSignal = lock.newCondition();
        this.pauseResumedSignal = lock.newCondition();
        this.weatherChangedSignal = lock.newCondition();

        appendLogLocked("Race initialized (" + cars.size() + " cars, target="
                + format1(finishLineDistance) + ", quantum=" + timeQuantumSteps
                + " steps, scheduler=" + schedulerThreadName + ")");
    }

    /**
     * Called by a CarThread to block until the Round-Robin scheduler grants it a turn
     * or the race terminates. Zero busy waiting.
     */
    public boolean awaitCarTurn(int carIndex) throws InterruptedException {
        validateCarIndex(carIndex);
        lock.lock();
        try {
            while (raceRunning && activeCarIndex != carIndex) {
                carWaitCount++;
                carTurnSignals[carIndex].await();
            }
            return raceRunning && activeCarIndex == carIndex
                    && cars.get(carIndex).getStatus() != CarStatus.FINISHED;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Called exclusively by the main Round-Robin Scheduler thread.
     * Waits if paused, assigns the turn to carIndex, signals that car's Condition,
     * and blocks until the car signals turnCompletedSignal.
     */
    public boolean grantTurnAndWait(int carIndex, int cycle, int turn) throws InterruptedException {
        validateCarIndex(carIndex);
        lock.lock();
        try {
            while (raceRunning && racePaused) {
                pauseWaitCount++;
                pauseResumedSignal.await();
            }
            if (!raceRunning) {
                return false;
            }
            Car car = cars.get(carIndex);
            if (car.getStatus() == CarStatus.FINISHED) {
                return false;
            }

            currentCycle = cycle;
            currentTurn = turn;
            activeCarIndex = carIndex;
            turnInProgress = true;

            signalDispatchCount++;
            carTurnSignals[carIndex].signal();

            while (raceRunning && turnInProgress) {
                schedulerWaitCount++;
                turnCompletedSignal.await();
            }
            return raceRunning;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Called by the active CarThread at the beginning of its turn.
     * Checks weather notifications and whether the car must skip this turn (BLOCKED).
     */
    public TurnStartInfo beginActiveCarTurn(int carIndex) {
        validateCarIndex(carIndex);
        lock.lock();
        try {
            if (!assertTurnOwnershipLocked(carIndex, "beginActiveCarTurn")) {
                return new TurnStartInfo(false, false, 0.0, currentWeather, "");
            }
            Car car = cars.get(carIndex);
            if (!raceRunning || car.getStatus() == CarStatus.FINISHED) {
                return new TurnStartInfo(false, false, car.getPosition(), currentWeather, "Skipped");
            }

            StringBuilder note = new StringBuilder();
            if (weatherVersion != car.getLastSeenWeatherVersion()) {
                car.setLastSeenWeatherVersion(weatherVersion);
                weatherAckCount++;
                if (weatherVersion > 1) {
                    note.append("[Weather->").append(currentWeather.getCode()).append("] ");
                }
            }

            car.incrementTurnsTaken();
            double startPos = car.getPosition();

            if (car.getSkipTurnsRemaining() > 0) {
                car.setSkipTurnsRemaining(car.getSkipTurnsRemaining() - 1);
                car.setStatus(car.getSkipTurnsRemaining() > 0 ? CarStatus.BLOCKED : CarStatus.WAITING);
                car.setLastTurnDelta(0.0);
                String lostNote = note + "Lost turn (blocked/breakdown)";
                car.setLastEventNote(lostNote);
                appendLogLocked(String.format("C%d T%d | %s (%s): %s",
                        currentCycle, currentTurn, car.getName(), Thread.currentThread().getName(), lostNote));
                recordTurnLocked(car, startPos, startPos, lostNote);
                return new TurnStartInfo(true, true, startPos, currentWeather, lostNote);
            }

            car.setStatus(CarStatus.RUNNING);
            return new TurnStartInfo(true, false, startPos, currentWeather, note.toString());
        } finally {
            lock.unlock();
        }
    }

    /**
     * Advances the active car by one simulation step within its allocated quantum.
     * Applies weather, track features (boost/obstacle zones), and random events.
     */
    public StepResult advanceActiveCarOneStep(int carIndex, TrackEnvironment environment,
                                              double[] turnBoostFactorRef,
                                              StringBuilder turnNotes) {
        validateCarIndex(carIndex);
        lock.lock();
        try {
            if (!assertTurnOwnershipLocked(carIndex, "advanceActiveCarOneStep")) {
                return new StepResult(false, true, 0.0, 0.0, currentWeather);
            }
            Car car = cars.get(carIndex);
            if (!raceRunning || car.getStatus() == CarStatus.FINISHED) {
                return new StepResult(false, car.getStatus() == CarStatus.FINISHED,
                        car.getPosition(), 0.0, currentWeather);
            }

            if (weatherVersion != car.getLastSeenWeatherVersion()) {
                car.setLastSeenWeatherVersion(weatherVersion);
                weatherAckCount++;
                turnNotes.append("[Weather->").append(currentWeather.getCode()).append("] ");
            }

            double beforePos = car.getPosition();
            double weatherMult = bonusEnabled ? currentWeather.getSpeedMultiplier() : 1.0;
            double featureMult = 1.0;
            double eventMult = turnBoostFactorRef[0];

            TrackFeature feature = environment.findFeatureAt(beforePos);
            if (feature != null) {
                featureMult = feature.getSpeedMultiplier();
                if (feature.getType() == TrackFeature.Type.BOOST_ZONE) {
                    environment.recordBoostHit();
                    String tag = "BOOST(" + feature.getLabel() + ")";
                    if (turnNotes.indexOf(tag) < 0) {
                        turnNotes.append(tag).append(" ");
                    }
                } else if (feature.getType() == TrackFeature.Type.OBSTACLE_ZONE) {
                    environment.recordObstacleHit();
                    String tag = "OBSTACLE(" + feature.getLabel() + ")";
                    if (turnNotes.indexOf(tag) < 0) {
                        turnNotes.append(tag).append(" ");
                    }
                    if (feature.causesLostTurn() && car.getSkipTurnsRemaining() == 0
                            && environment.shouldTriggerObstaclePenalty()) {
                        car.setSkipTurnsRemaining(1);
                        car.setStatus(CarStatus.BLOCKED);
                        turnNotes.append("-> next turn BLOCKED ");
                    }
                }
            }

            if (bonusEnabled && turnBoostFactorRef[0] == 1.0 && car.getSkipTurnsRemaining() == 0) {
                TrackEnvironment.RandomEvent event = environment.rollRandomEvent();
                if (event == TrackEnvironment.RandomEvent.ENGINE_BREAKDOWN) {
                    car.setSkipTurnsRemaining(1);
                    car.setStatus(CarStatus.BLOCKED);
                    turnNotes.append("BREAKDOWN(skip 1) ");
                } else if (event == TrackEnvironment.RandomEvent.NITRO_BOOST) {
                    turnBoostFactorRef[0] = 1.45;
                    eventMult = 1.45;
                    car.setBoostTurnsRemaining(1);
                    turnNotes.append("NITRO(1.45x) ");
                }
            }

            double stepDelta = car.getBaseSpeed() * weatherMult * featureMult * eventMult;
            if (stepDelta < 0.0) {
                stepDelta = 0.0;
            }
            double afterPos = Math.min(finishLineDistance, beforePos + stepDelta);

            if (afterPos < beforePos) {
                monotonicPositionViolationCount++;
            }

            car.setPosition(afterPos);
            car.incrementTotalStepsExecuted();

            boolean finishedNow = false;
            if (afterPos >= finishLineDistance) {
                car.setStatus(CarStatus.FINISHED);
                int rank = finishingOrder.size() + 1;
                car.setFinishRank(rank);
                finishingOrder.add(car);
                finishedNow = true;
                if (rank == 1 && winnerName == null) {
                    winnerName = car.getName();
                    appendLogLocked("*** WINNER: " + car.getName() + " crossed finish line at Cycle "
                            + currentCycle + ", Turn " + currentTurn + "! ***");
                } else {
                    appendLogLocked("FINISHED #" + rank + ": " + car.getName()
                            + " (Cycle " + currentCycle + ", Turn " + currentTurn + ")");
                }
            }

            return new StepResult(true, finishedNow, afterPos, stepDelta, currentWeather);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Finalizes the active car's turn, records TurnRecord, and signals the scheduler.
     */
    public void completeCarTurn(int carIndex, double startPos, String note, boolean skipAlreadyRecorded) {
        validateCarIndex(carIndex);
        lock.lock();
        try {
            if (!assertTurnOwnershipLocked(carIndex, "completeCarTurn")) {
                turnInProgress = false;
                activeCarIndex = -1;
                signalDispatchCount++;
                turnCompletedSignal.signal();
                return;
            }

            Car car = cars.get(carIndex);
            if (!skipAlreadyRecorded) {
                double endPos = car.getPosition();
                double delta = endPos - startPos;
                car.setLastTurnDelta(delta);

                if (car.getStatus() == CarStatus.RUNNING) {
                    car.setStatus(car.getSkipTurnsRemaining() > 0 ? CarStatus.BLOCKED : CarStatus.WAITING);
                }
                if (car.getBoostTurnsRemaining() > 0) {
                    car.setBoostTurnsRemaining(car.getBoostTurnsRemaining() - 1);
                }

                String cleanNote = (note == null || note.isBlank()) ? "Normal quantum" : note.trim();
                car.setLastEventNote(cleanNote);
                recordTurnLocked(car, startPos, endPos, cleanNote);

                appendLogLocked(String.format("C%d T%d | %s: %.1f -> %.1f (+%.1f) [%s] %s",
                        currentCycle, currentTurn, car.getName(), startPos, endPos, delta,
                        car.getStatus(), cleanNote));
            }

            activeCarIndex = -1;
            turnInProgress = false;
            signalDispatchCount++;
            turnCompletedSignal.signal();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Called by WeatherUpdateThread to safely update the shared weather and notify waiters.
     */
    public void updateWeather(WeatherCondition nextWeather) {
        lock.lock();
        try {
            if (!raceRunning || nextWeather == null || nextWeather == currentWeather) {
                return;
            }
            WeatherCondition prev = currentWeather;
            currentWeather = nextWeather;
            weatherVersion++;
            weatherChangeCount++;
            appendLogLocked("Weather Thread: " + prev.getDisplayName() + " -> "
                    + nextWeather.getDisplayName() + " ("
                    + String.format("%.1fx", nextWeather.getSpeedMultiplier()) + " speed)");
            signalDispatchCount++;
            weatherChangedSignal.signalAll();
        } finally {
            lock.unlock();
        }
    }

    public WeatherCondition getCurrentWeather() {
        lock.lock();
        try {
            return currentWeather;
        } finally {
            lock.unlock();
        }
    }

    public void setPaused(boolean paused) {
        lock.lock();
        try {
            if (racePaused != paused) {
                racePaused = paused;
                appendLogLocked(paused ? "Scheduler PAUSED by user." : "Scheduler RESUMED by user.");
                if (!paused) {
                    signalDispatchCount++;
                    pauseResumedSignal.signalAll();
                }
            }
        } finally {
            lock.unlock();
        }
    }

    public boolean isPaused() {
        lock.lock();
        try {
            return racePaused;
        } finally {
            lock.unlock();
        }
    }

    public boolean isRaceRunning() {
        lock.lock();
        try {
            return raceRunning;
        } finally {
            lock.unlock();
        }
    }

    public boolean isCarFinished(int carIndex) {
        validateCarIndex(carIndex);
        lock.lock();
        try {
            return cars.get(carIndex).getStatus() == CarStatus.FINISHED;
        } finally {
            lock.unlock();
        }
    }

    public boolean areAllCarsFinished() {
        lock.lock();
        try {
            for (Car car : cars) {
                if (car.getStatus() != CarStatus.FINISHED) {
                    return false;
                }
            }
            return true;
        } finally {
            lock.unlock();
        }
    }

    public boolean hasWinner() {
        lock.lock();
        try {
            return winnerName != null;
        } finally {
            lock.unlock();
        }
    }

    public void logMessage(String message) {
        lock.lock();
        try {
            appendLogLocked(message);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Terminates the race cleanly and wakes every blocked thread (car threads,
     * scheduler thread, and paused waiters) so join() never deadlocks.
     */
    public void signalRaceEnd(boolean completedNormally, String reason) {
        lock.lock();
        try {
            raceRunning = false;
            racePaused = false;
            turnInProgress = false;
            activeCarIndex = -1;
            if (completedNormally) {
                raceCompleted = true;
            }
            if (reason != null && !reason.isBlank()) {
                appendLogLocked(reason);
            }
            appendLogLocked(buildSyncMetricsSummaryLocked());
            pauseResumedSignal.signalAll();
            turnCompletedSignal.signalAll();
            weatherChangedSignal.signalAll();
            for (Condition signal : carTurnSignals) {
                signal.signalAll();
            }
        } finally {
            lock.unlock();
        }
    }

    public RaceSnapshot createSnapshot() {
        lock.lock();
        try {
            List<Car> carCopies = new ArrayList<>(cars.size());
            for (Car car : cars) {
                carCopies.add(car.copy());
            }
            List<Car> orderCopies = new ArrayList<>(finishingOrder.size());
            for (Car car : finishingOrder) {
                orderCopies.add(car.copy());
            }
            return new RaceSnapshot(
                    carCopies,
                    activeCarIndex,
                    currentCycle,
                    currentTurn,
                    finishLineDistance,
                    timeQuantumSteps,
                    currentWeather,
                    weatherVersion,
                    raceRunning,
                    racePaused,
                    raceCompleted,
                    winnerName,
                    orderCopies,
                    new ArrayList<>(recentLogs),
                    new ArrayList<>(turnHistory),
                    Collections.unmodifiableList(trackFeatures),
                    bonusEnabled,
                    schedulerThreadName,
                    buildSyncMetricsSummaryLocked()
            );
        } finally {
            lock.unlock();
        }
    }

    public int getConcurrentViolationCount() {
        lock.lock();
        try {
            return concurrentViolationCount;
        } finally {
            lock.unlock();
        }
    }

    public int getMonotonicPositionViolationCount() {
        lock.lock();
        try {
            return monotonicPositionViolationCount;
        } finally {
            lock.unlock();
        }
    }

    public int getWeatherChangeCount() {
        lock.lock();
        try {
            return weatherChangeCount;
        } finally {
            lock.unlock();
        }
    }

    public int getWeatherAckCount() {
        lock.lock();
        try {
            return weatherAckCount;
        } finally {
            lock.unlock();
        }
    }

    public int getCarWaitCount() {
        lock.lock();
        try {
            return carWaitCount;
        } finally {
            lock.unlock();
        }
    }

    public int getSchedulerWaitCount() {
        lock.lock();
        try {
            return schedulerWaitCount;
        } finally {
            lock.unlock();
        }
    }

    public int getPauseWaitCount() {
        lock.lock();
        try {
            return pauseWaitCount;
        } finally {
            lock.unlock();
        }
    }

    public int getSignalDispatchCount() {
        lock.lock();
        try {
            return signalDispatchCount;
        } finally {
            lock.unlock();
        }
    }

    public boolean isSyncHealthy() {
        lock.lock();
        try {
            return concurrentViolationCount == 0 && monotonicPositionViolationCount == 0;
        } finally {
            lock.unlock();
        }
    }

    public String getSyncMetricsSummary() {
        lock.lock();
        try {
            return buildSyncMetricsSummaryLocked();
        } finally {
            lock.unlock();
        }
    }

    private String buildSyncMetricsSummaryLocked() {
        return String.format(
                "Sync Metrics (Lab 6 Mutex/Cond): carWaits=%d, schedulerWaits=%d, pauseWaits=%d, signals=%d, ownershipViolations=%d, monotonicViolations=%d, zeroBusyWait=true",
                carWaitCount, schedulerWaitCount, pauseWaitCount, signalDispatchCount,
                concurrentViolationCount, monotonicPositionViolationCount
        );
    }

    private void validateCarIndex(int carIndex) {
        if (carIndex < 0 || carIndex >= cars.size()) {
            throw new IllegalArgumentException("Invalid carIndex: " + carIndex + " (valid: 0.." + (cars.size() - 1) + ")");
        }
    }

    public int getTimeQuantumSteps() {
        return timeQuantumSteps;
    }

    public double getFinishLineDistance() {
        return finishLineDistance;
    }

    private boolean assertTurnOwnershipLocked(int carIndex, String op) {
        if (activeCarIndex != carIndex) {
            concurrentViolationCount++;
            appendLogLocked("ERROR: Ownership violation in " + op + " by carIndex=" + carIndex
                    + " while activeCarIndex=" + activeCarIndex);
            return false;
        }
        return true;
    }

    private void recordTurnLocked(Car car, double startPos, double endPos, String note) {
        TurnRecord record = new TurnRecord(
                currentCycle,
                currentTurn,
                car.getId(),
                car.getName(),
                car.getColorHex(),
                startPos,
                endPos,
                endPos - startPos,
                currentWeather,
                note,
                car.getStatus()
        );
        turnHistory.add(record);
        if (turnHistory.size() > MAX_TURN_HISTORY) {
            turnHistory.remove(0);
        }
    }

    private void appendLogLocked(String msg) {
        String entry = "[" + LocalTime.now().format(TIME_FMT) + "] " + msg;
        recentLogs.addLast(entry);
        while (recentLogs.size() > MAX_LOG_ENTRIES) {
            recentLogs.removeFirst();
        }
    }

    private static String format1(double val) {
        return String.format("%.1f", val);
    }

    /** DTO returned when an active car starts its turn. */
    public static final class TurnStartInfo {
        public final boolean allowed;
        public final boolean skipTurn;
        public final double startPosition;
        public final WeatherCondition weather;
        public final String prefixNote;

        public TurnStartInfo(boolean allowed, boolean skipTurn, double startPosition,
                             WeatherCondition weather, String prefixNote) {
            this.allowed = allowed;
            this.skipTurn = skipTurn;
            this.startPosition = startPosition;
            this.weather = weather;
            this.prefixNote = prefixNote;
        }
    }

    /** DTO returned after one simulation step. */
    public static final class StepResult {
        public final boolean updated;
        public final boolean finished;
        public final double newPosition;
        public final double stepDelta;
        public final WeatherCondition weather;

        public StepResult(boolean updated, boolean finished, double newPosition,
                          double stepDelta, WeatherCondition weather) {
            this.updated = updated;
            this.finished = finished;
            this.newPosition = newPosition;
            this.stepDelta = stepDelta;
            this.weather = weather;
        }
    }
}
