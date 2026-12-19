package com.aiu.os.rrrace.environment;

/**
 * Dynamic weather conditions updated asynchronously by WeatherUpdateThread.
 * Owned by: Khaled Mohamed (24100541)
 */
public enum WeatherCondition {
    CLEAR(1.0, "Clear Sky", "SUN"),
    RAIN(0.7, "Heavy Rain", "RAIN"),
    FOG(0.8, "Dense Fog", "FOG");

    private final double speedMultiplier;
    private final String displayName;
    private final String code;

    WeatherCondition(double speedMultiplier, String displayName, String code) {
        this.speedMultiplier = speedMultiplier;
        this.displayName = displayName;
        this.code = code;
    }

    public double getSpeedMultiplier() {
        return speedMultiplier;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getCode() {
        return code;
    }

    @Override
    public String toString() {
        return displayName + " (" + String.format("%.1fx", speedMultiplier) + ")";
    }
}
