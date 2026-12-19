package com.aiu.os.rrrace.sync;

import com.aiu.os.rrrace.environment.TrackFeature;
import com.aiu.os.rrrace.environment.WeatherCondition;
import com.aiu.os.rrrace.model.Car;
import com.aiu.os.rrrace.model.CarStatus;

import java.util.Collections;
import java.util.List;

/**
 * Immutable point-in-time snapshot of shared race state for safe UI/Console rendering.
 * Owned by: Youssef El-Serafy (24100476)
 */
public final class RaceSnapshot {
    private final List<Car> cars;
    private final int activeCarIndex;
    private final int currentCycle;
    private final int currentTurn;
    private final double finishLineDistance;
    private final int timeQuantumSteps;
    private final WeatherCondition currentWeather;
    private final int weatherVersion;
    private final boolean raceRunning;
    private final boolean racePaused;
    private final boolean raceCompleted;
    private final String winnerName;
    private final List<Car> finishingOrder;
    private final List<String> recentLogs;
    private final List<TurnRecord> turnHistory;
    private final List<TrackFeature> trackFeatures;
    private final boolean bonusEnabled;
    private final String schedulerThreadName;
    private final String syncMetricsSummary;

    public RaceSnapshot(List<Car> cars, int activeCarIndex, int currentCycle, int currentTurn,
                        double finishLineDistance, int timeQuantumSteps,
                        WeatherCondition currentWeather, int weatherVersion,
                        boolean raceRunning, boolean racePaused, boolean raceCompleted,
                        String winnerName, List<Car> finishingOrder,
                        List<String> recentLogs, List<TurnRecord> turnHistory,
                        List<TrackFeature> trackFeatures, boolean bonusEnabled,
                        String schedulerThreadName) {
        this(cars, activeCarIndex, currentCycle, currentTurn, finishLineDistance, timeQuantumSteps,
                currentWeather, weatherVersion, raceRunning, racePaused, raceCompleted,
                winnerName, finishingOrder, recentLogs, turnHistory, trackFeatures, bonusEnabled,
                schedulerThreadName, "");
    }

    public RaceSnapshot(List<Car> cars, int activeCarIndex, int currentCycle, int currentTurn,
                        double finishLineDistance, int timeQuantumSteps,
                        WeatherCondition currentWeather, int weatherVersion,
                        boolean raceRunning, boolean racePaused, boolean raceCompleted,
                        String winnerName, List<Car> finishingOrder,
                        List<String> recentLogs, List<TurnRecord> turnHistory,
                        List<TrackFeature> trackFeatures, boolean bonusEnabled,
                        String schedulerThreadName, String syncMetricsSummary) {
        this.cars = Collections.unmodifiableList(cars);
        this.activeCarIndex = activeCarIndex;
        this.currentCycle = currentCycle;
        this.currentTurn = currentTurn;
        this.finishLineDistance = finishLineDistance;
        this.timeQuantumSteps = timeQuantumSteps;
        this.currentWeather = currentWeather;
        this.weatherVersion = weatherVersion;
        this.raceRunning = raceRunning;
        this.racePaused = racePaused;
        this.raceCompleted = raceCompleted;
        this.winnerName = winnerName;
        this.finishingOrder = Collections.unmodifiableList(finishingOrder);
        this.recentLogs = Collections.unmodifiableList(recentLogs);
        this.turnHistory = Collections.unmodifiableList(turnHistory);
        this.trackFeatures = Collections.unmodifiableList(trackFeatures);
        this.bonusEnabled = bonusEnabled;
        this.schedulerThreadName = schedulerThreadName;
        this.syncMetricsSummary = (syncMetricsSummary != null) ? syncMetricsSummary : "";
    }

    public List<Car> getCars() {
        return cars;
    }

    public int getActiveCarIndex() {
        return activeCarIndex;
    }

    public int getCurrentCycle() {
        return currentCycle;
    }

    public int getCurrentTurn() {
        return currentTurn;
    }

    public double getFinishLineDistance() {
        return finishLineDistance;
    }

    public int getTimeQuantumSteps() {
        return timeQuantumSteps;
    }

    public WeatherCondition getCurrentWeather() {
        return currentWeather;
    }

    public int getWeatherVersion() {
        return weatherVersion;
    }

    public boolean isRaceRunning() {
        return raceRunning;
    }

    public boolean isRacePaused() {
        return racePaused;
    }

    public boolean isRaceCompleted() {
        return raceCompleted;
    }

    public String getWinnerName() {
        return winnerName;
    }

    public List<Car> getFinishingOrder() {
        return finishingOrder;
    }

    public List<String> getRecentLogs() {
        return recentLogs;
    }

    public List<TurnRecord> getTurnHistory() {
        return turnHistory;
    }

    public List<TrackFeature> getTrackFeatures() {
        return trackFeatures;
    }

    public boolean isBonusEnabled() {
        return bonusEnabled;
    }

    public String getSchedulerThreadName() {
        return schedulerThreadName;
    }

    public String getSyncMetricsSummary() {
        return syncMetricsSummary;
    }

    public int getFinishedCarCount() {
        int count = 0;
        for (Car car : cars) {
            if (car.getStatus() == CarStatus.FINISHED) {
                count++;
            }
        }
        return count;
    }

    public int getBlockedCarCount() {
        int count = 0;
        for (Car car : cars) {
            if (car.getStatus() == CarStatus.BLOCKED) {
                count++;
            }
        }
        return count;
    }

    public Car getActiveCar() {
        if (activeCarIndex >= 0 && activeCarIndex < cars.size()) {
            return cars.get(activeCarIndex);
        }
        return null;
    }
}
