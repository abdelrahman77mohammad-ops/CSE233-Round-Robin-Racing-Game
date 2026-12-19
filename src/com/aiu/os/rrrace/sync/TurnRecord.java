package com.aiu.os.rrrace.sync;

import com.aiu.os.rrrace.environment.WeatherCondition;
import com.aiu.os.rrrace.model.CarStatus;

/**
 * Immutable record capturing one completed Round-Robin scheduling turn.
 * Owned by: Youssef El-Serafy (24100476)
 */
public final class TurnRecord {
    private final int cycleNumber;
    private final int turnNumber;
    private final int carId;
    private final String carName;
    private final String colorHex;
    private final double startPos;
    private final double endPos;
    private final double delta;
    private final WeatherCondition weather;
    private final String note;
    private final CarStatus statusAfter;

    public TurnRecord(int cycleNumber, int turnNumber, int carId, String carName, String colorHex,
                      double startPos, double endPos, double delta, WeatherCondition weather,
                      String note, CarStatus statusAfter) {
        this.cycleNumber = cycleNumber;
        this.turnNumber = turnNumber;
        this.carId = carId;
        this.carName = carName;
        this.colorHex = colorHex;
        this.startPos = startPos;
        this.endPos = endPos;
        this.delta = delta;
        this.weather = weather;
        this.note = note;
        this.statusAfter = statusAfter;
    }

    public int getCycleNumber() {
        return cycleNumber;
    }

    public int getTurnNumber() {
        return turnNumber;
    }

    public int getCarId() {
        return carId;
    }

    public String getCarName() {
        return carName;
    }

    public String getColorHex() {
        return colorHex;
    }

    public double getStartPos() {
        return startPos;
    }

    public double getEndPos() {
        return endPos;
    }

    public double getDelta() {
        return delta;
    }

    public WeatherCondition getWeather() {
        return weather;
    }

    public String getNote() {
        return note;
    }

    public CarStatus getStatusAfter() {
        return statusAfter;
    }
}
