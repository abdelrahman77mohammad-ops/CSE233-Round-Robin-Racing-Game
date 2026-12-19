package com.aiu.os.rrrace.environment;

/**
 * Represents a static zone on the race track (Boost Zone or Obstacle Zone).
 * Owned by: Khaled Mohamed (24100541)
 */
public class TrackFeature {
    public enum Type {
        BOOST_ZONE,
        OBSTACLE_ZONE
    }

    private final Type type;
    private final double startPos;
    private final double endPos;
    private final String label;
    private final double speedMultiplier;
    private final boolean causesLostTurn;

    public TrackFeature(Type type, double startPos, double endPos, String label,
                        double speedMultiplier, boolean causesLostTurn) {
        if (type == null) {
            throw new IllegalArgumentException("TrackFeature type cannot be null.");
        }
        if (endPos <= startPos) {
            throw new IllegalArgumentException("TrackFeature endPos must be greater than startPos.");
        }
        if (speedMultiplier <= 0.0) {
            throw new IllegalArgumentException("TrackFeature speedMultiplier must be positive.");
        }
        this.type = type;
        this.startPos = startPos;
        this.endPos = endPos;
        this.label = label;
        this.speedMultiplier = speedMultiplier;
        this.causesLostTurn = causesLostTurn;
    }

    public boolean contains(double position) {
        return position >= startPos && position <= endPos;
    }

    public Type getType() {
        return type;
    }

    public double getStartPos() {
        return startPos;
    }

    public double getEndPos() {
        return endPos;
    }

    public String getLabel() {
        return label;
    }

    public double getSpeedMultiplier() {
        return speedMultiplier;
    }

    public boolean causesLostTurn() {
        return causesLostTurn;
    }

    public double getLength() {
        return endPos - startPos;
    }

    @Override
    public String toString() {
        return String.format("%s [%s %.1f-%.1f, %.2fx%s]",
                label, type, startPos, endPos, speedMultiplier,
                causesLostTurn ? ", may block" : "");
    }
}
