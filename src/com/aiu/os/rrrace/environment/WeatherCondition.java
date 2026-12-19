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

    public boolean isAdverse() {
        return speedMultiplier < 1.0;
    }

    public String getEffectDescription() {
        return speedMultiplier < 1.0
                ? String.format("Reduces car speed to %.0f%%", speedMultiplier * 100.0)
                : "Normal track grip (100% speed)";
    }

    @Override
    public String toString() {
        return displayName + " (" + String.format("%.1fx", speedMultiplier) + ")";
    }
}
