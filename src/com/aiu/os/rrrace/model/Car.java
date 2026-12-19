package com.aiu.os.rrrace.model;

/**
 * Represents a single racing car managed by its own dedicated thread.
 * All mutable fields are guarded by RaceState's ReentrantLock.
 * Owned by: Adham (24100500)
 */
public class Car {
    private final int id;
    private final String name;
    private final String colorHex;
    private final double baseSpeed;

    private double position;
    private CarStatus status;
    private int finishRank;
    private int turnsTaken;
    private int skipTurnsRemaining;
    private int boostTurnsRemaining;
    private double lastTurnDelta;
    private String lastEventNote;
    private int lastSeenWeatherVersion;
    private int totalStepsExecuted;

    public Car(int id, String name, String colorHex, double baseSpeed) {
        if (id <= 0) {
            throw new IllegalArgumentException("Car id must be positive.");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Car name cannot be blank.");
        }
        if (baseSpeed <= 0.0) {
            throw new IllegalArgumentException("Car baseSpeed must be positive.");
        }
        this.id = id;
        this.name = name;
        this.colorHex = (colorHex != null && !colorHex.isBlank()) ? colorHex : "#FFFFFF";
        this.baseSpeed = baseSpeed;
        this.position = 0.0;
        this.status = CarStatus.WAITING;
        this.finishRank = 0;
        this.turnsTaken = 0;
        this.skipTurnsRemaining = 0;
        this.boostTurnsRemaining = 0;
        this.lastTurnDelta = 0.0;
        this.lastEventNote = "Ready on starting grid";
        this.lastSeenWeatherVersion = 0;
        this.totalStepsExecuted = 0;
    }

    /** Defensive deep copy for immutable UI/console snapshots. */
    public Car copy() {
        Car clone = new Car(id, name, colorHex, baseSpeed);
        clone.position = this.position;
        clone.status = this.status;
        clone.finishRank = this.finishRank;
        clone.turnsTaken = this.turnsTaken;
        clone.skipTurnsRemaining = this.skipTurnsRemaining;
        clone.boostTurnsRemaining = this.boostTurnsRemaining;
        clone.lastTurnDelta = this.lastTurnDelta;
        clone.lastEventNote = this.lastEventNote;
        clone.lastSeenWeatherVersion = this.lastSeenWeatherVersion;
        clone.totalStepsExecuted = this.totalStepsExecuted;
        return clone;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getColorHex() {
        return colorHex;
    }

    public double getBaseSpeed() {
        return baseSpeed;
    }

    public double getPosition() {
        return position;
    }

    public void setPosition(double position) {
        this.position = position;
    }

    public CarStatus getStatus() {
        return status;
    }

    public void setStatus(CarStatus status) {
        this.status = status;
    }

    public int getFinishRank() {
        return finishRank;
    }

    public void setFinishRank(int finishRank) {
        this.finishRank = finishRank;
    }

    public int getTurnsTaken() {
        return turnsTaken;
    }

    public void incrementTurnsTaken() {
        this.turnsTaken++;
    }

    public int getSkipTurnsRemaining() {
        return skipTurnsRemaining;
    }

    public void setSkipTurnsRemaining(int skipTurnsRemaining) {
        this.skipTurnsRemaining = Math.max(0, skipTurnsRemaining);
    }

    public int getBoostTurnsRemaining() {
        return boostTurnsRemaining;
    }

    public void setBoostTurnsRemaining(int boostTurnsRemaining) {
        this.boostTurnsRemaining = Math.max(0, boostTurnsRemaining);
    }

    public double getLastTurnDelta() {
        return lastTurnDelta;
    }

    public void setLastTurnDelta(double lastTurnDelta) {
        this.lastTurnDelta = lastTurnDelta;
    }

    public String getLastEventNote() {
        return lastEventNote;
    }

    public void setLastEventNote(String lastEventNote) {
        this.lastEventNote = lastEventNote;
    }

    public int getLastSeenWeatherVersion() {
        return lastSeenWeatherVersion;
    }

    public void setLastSeenWeatherVersion(int lastSeenWeatherVersion) {
        this.lastSeenWeatherVersion = lastSeenWeatherVersion;
    }

    public int getTotalStepsExecuted() {
        return totalStepsExecuted;
    }

    public void incrementTotalStepsExecuted() {
        this.totalStepsExecuted++;
    }

    public boolean isFinished() {
        return status == CarStatus.FINISHED;
    }

    public double getProgressPercent(double finishLineDistance) {
        return finishLineDistance <= 0.0 ? 0.0 : Math.min(100.0, (position / finishLineDistance) * 100.0);
    }

    public double getAverageDeltaPerTurn() {
        return turnsTaken == 0 ? 0.0 : position / turnsTaken;
    }

    @Override
    public String toString() {
        return String.format("Car-%d %s [pos=%.1f, status=%s, turns=%d, steps=%d]",
                id, name, position, status, turnsTaken, totalStepsExecuted);
    }
}
