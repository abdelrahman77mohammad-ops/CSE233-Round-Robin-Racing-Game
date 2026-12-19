package com.aiu.os.rrrace.environment;

import com.aiu.os.rrrace.sync.RaceSnapshot;
import com.aiu.os.rrrace.sync.RaceState;

import java.util.function.Consumer;

/**
 * Separate daemon-style worker thread that periodically updates weather conditions
 * and broadcasts notifications to car threads through RaceState.
 * Owned by: Khaled Mohamed (24100541)
 */
public class WeatherUpdateThread implements Runnable {
    private final RaceState raceState;
    private final TrackEnvironment environment;
    private final long updateIntervalMs;
    private final Consumer<RaceSnapshot> onUpdate;
    private volatile boolean stopRequested = false;

    public WeatherUpdateThread(RaceState raceState, TrackEnvironment environment,
                               long updateIntervalMs, Consumer<RaceSnapshot> onUpdate) {
        this.raceState = raceState;
        this.environment = environment;
        this.updateIntervalMs = Math.max(80L, updateIntervalMs);
        this.onUpdate = onUpdate;
    }

    public void requestStop() {
        this.stopRequested = true;
    }

    @Override
    public void run() {
        try {
            while (!stopRequested && raceState.isRaceRunning()) {
                Thread.sleep(updateIntervalMs);
                if (stopRequested || !raceState.isRaceRunning()) {
                    break;
                }
                if (raceState.isPaused()) {
                    continue;
                }
                WeatherCondition current = raceState.getCurrentWeather();
                WeatherCondition next = environment.pickNextWeather(current);
                raceState.updateWeather(next);
                if (onUpdate != null) {
                    onUpdate.accept(raceState.createSnapshot());
                }
            }
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }
}
