package com.aiu.os.rrrace.config;

import com.aiu.os.rrrace.model.Car;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Race configuration parameters including cars, finish-line distance,
 * time quantum (measured in simulation steps per turn), and bonus toggles.
 * Owned by: Abdulrahman Mohamed (24100577)
 */
public final class RaceConfig {
    private static final List<String[]> DEFAULT_CAR_PRESETS = Arrays.asList(
            new String[]{"Apex Red", "#EF4444", "3.4"},
            new String[]{"Blue Bolt", "#3B82F6", "3.2"},
            new String[]{"Emerald GT", "#10B981", "3.0"},
            new String[]{"Solar Gold", "#F59E0B", "2.9"},
            new String[]{"Cyber Violet", "#A855F7", "3.3"},
            new String[]{"Neon Cyan", "#06B6D4", "3.1"}
    );

    private final List<Car> carTemplates;
    private final double finishLineDistance;
    private final int timeQuantumSteps;
    private final long stepDelayMs;
    private final boolean stopOnFirstWinner;
    private final boolean bonusEnabled;
    private final long weatherIntervalMs;
    private final Long randomSeed;

    public RaceConfig(List<Car> carTemplates, double finishLineDistance, int timeQuantumSteps,
                      long stepDelayMs, boolean stopOnFirstWinner, boolean bonusEnabled,
                      long weatherIntervalMs, Long randomSeed) {
        if (carTemplates == null || carTemplates.size() < 3) {
            throw new IllegalArgumentException("At least 3 cars are required for the race.");
        }
        if (finishLineDistance <= 0) {
            throw new IllegalArgumentException("Finish line distance must be positive.");
        }
        if (timeQuantumSteps < 1) {
            throw new IllegalArgumentException("Time quantum must be at least 1 simulation step.");
        }
        this.carTemplates = new ArrayList<>(carTemplates.size());
        for (Car c : carTemplates) {
            this.carTemplates.add(c.copy());
        }
        this.finishLineDistance = finishLineDistance;
        this.timeQuantumSteps = timeQuantumSteps;
        this.stepDelayMs = Math.max(0L, stepDelayMs);
        this.stopOnFirstWinner = stopOnFirstWinner;
        this.bonusEnabled = bonusEnabled;
        this.weatherIntervalMs = Math.max(80L, weatherIntervalMs);
        this.randomSeed = randomSeed;
    }

    public static List<Car> createDefaultCars(int count) {
        int safeCount = Math.max(3, Math.min(count, DEFAULT_CAR_PRESETS.size()));
        List<Car> cars = new ArrayList<>(safeCount);
        for (int i = 0; i < safeCount; i++) {
            String[] preset = DEFAULT_CAR_PRESETS.get(i);
            cars.add(new Car(i + 1, preset[0], preset[1], Double.parseDouble(preset[2])));
        }
        return cars;
    }

    public static RaceConfig defaultConfig() {
        return new RaceConfig(
                createDefaultCars(5),
                100.0,
                3,
                110L,
                false,
                true,
                2200L,
                null
        );
    }

    public List<Car> instantiateCars() {
        List<Car> fresh = new ArrayList<>(carTemplates.size());
        for (Car c : carTemplates) {
            fresh.add(c.copy());
        }
        return Collections.unmodifiableList(fresh);
    }

    public int getCarCount() {
        return carTemplates.size();
    }

    public double getFinishLineDistance() {
        return finishLineDistance;
    }

    public int getTimeQuantumSteps() {
        return timeQuantumSteps;
    }

    public long getStepDelayMs() {
        return stepDelayMs;
    }

    public boolean isStopOnFirstWinner() {
        return stopOnFirstWinner;
    }

    public boolean isBonusEnabled() {
        return bonusEnabled;
    }

    public long getWeatherIntervalMs() {
        return weatherIntervalMs;
    }

    public Long getRandomSeed() {
        return randomSeed;
    }

    public String describeQuantum() {
        return timeQuantumSteps + " simulation step(s) per turn"
                + (stepDelayMs > 0 ? " (~" + (timeQuantumSteps * stepDelayMs) + " ms)" : " (instant)");
    }
}
