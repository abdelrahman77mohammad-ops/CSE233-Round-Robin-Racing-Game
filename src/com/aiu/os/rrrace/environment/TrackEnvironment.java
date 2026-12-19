package com.aiu.os.rrrace.environment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Manages bonus track features (boost zones, obstacles) and random individual car events.
 * Owned by: Khaled Mohamed (24100541)
 */
public class TrackEnvironment {
    public enum RandomEvent {
        NONE,
        ENGINE_BREAKDOWN,
        NITRO_BOOST
    }

    private final boolean bonusEnabled;
    private final double finishLineDistance;
    private final List<TrackFeature> features;
    private final Random random;

    // Telemetry counters for bonus test verification
    private final AtomicInteger boostHits = new AtomicInteger(0);
    private final AtomicInteger obstacleHits = new AtomicInteger(0);
    private final AtomicInteger breakdownEvents = new AtomicInteger(0);
    private final AtomicInteger nitroEvents = new AtomicInteger(0);
    private final AtomicInteger obstaclePenaltyTriggers = new AtomicInteger(0);

    public TrackEnvironment(boolean bonusEnabled, double finishLineDistance, Long seed) {
        this.bonusEnabled = bonusEnabled;
        this.finishLineDistance = finishLineDistance;
        this.random = (seed != null) ? new Random(seed) : new Random();
        this.features = new ArrayList<>();

        if (bonusEnabled) {
            generateFeatures();
        }
    }

    private void generateFeatures() {
        double boost1Start = finishLineDistance * 0.22;
        double boost1End = finishLineDistance * 0.30;
        features.add(new TrackFeature(
                TrackFeature.Type.BOOST_ZONE,
                boost1Start,
                boost1End,
                "Turbo Strip",
                1.45,
                false
        ));

        double obstacleStart = finishLineDistance * 0.44;
        double obstacleEnd = finishLineDistance * 0.50;
        features.add(new TrackFeature(
                TrackFeature.Type.OBSTACLE_ZONE,
                obstacleStart,
                obstacleEnd,
                "Oil Slick",
                0.65,
                true
        ));

        double boost2Start = finishLineDistance * 0.64;
        double boost2End = finishLineDistance * 0.72;
        features.add(new TrackFeature(
                TrackFeature.Type.BOOST_ZONE,
                boost2Start,
                boost2End,
                "Nitro Pad",
                1.50,
                false
        ));

        double gravelStart = finishLineDistance * 0.80;
        double gravelEnd = finishLineDistance * 0.86;
        features.add(new TrackFeature(
                TrackFeature.Type.OBSTACLE_ZONE,
                gravelStart,
                gravelEnd,
                "Gravel Trap",
                0.70,
                false
        ));
    }

    public boolean isBonusEnabled() {
        return bonusEnabled;
    }

    public List<TrackFeature> getFeatures() {
        return Collections.unmodifiableList(features);
    }

    public synchronized TrackFeature findFeatureAt(double position) {
        if (!bonusEnabled) {
            return null;
        }
        for (TrackFeature feature : features) {
            if (feature.contains(position)) {
                return feature;
            }
        }
        return null;
    }

    public synchronized RandomEvent rollRandomEvent() {
        if (!bonusEnabled) {
            return RandomEvent.NONE;
        }
        double roll = random.nextDouble();
        if (roll < 0.06) {
            breakdownEvents.incrementAndGet();
            return RandomEvent.ENGINE_BREAKDOWN;
        } else if (roll < 0.14) {
            nitroEvents.incrementAndGet();
            return RandomEvent.NITRO_BOOST;
        }
        return RandomEvent.NONE;
    }

    public synchronized WeatherCondition pickNextWeather(WeatherCondition current) {
        WeatherCondition[] all = WeatherCondition.values();
        if (all.length <= 1) {
            return current;
        }
        WeatherCondition candidate = current;
        while (candidate == current) {
            candidate = all[random.nextInt(all.length)];
        }
        return candidate;
    }

    public synchronized boolean shouldTriggerObstaclePenalty() {
        boolean triggered = bonusEnabled && random.nextDouble() < 0.35;
        if (triggered) {
            obstaclePenaltyTriggers.incrementAndGet();
        }
        return triggered;
    }

    public void recordBoostHit() {
        boostHits.incrementAndGet();
    }

    public void recordObstacleHit() {
        obstacleHits.incrementAndGet();
    }

    public int getBoostHits() {
        return boostHits.get();
    }

    public int getObstacleHits() {
        return obstacleHits.get();
    }

    public int getBreakdownEvents() {
        return breakdownEvents.get();
    }

    public int getNitroEvents() {
        return nitroEvents.get();
    }

    public int getObstaclePenaltyTriggers() {
        return obstaclePenaltyTriggers.get();
    }

    public int getTotalBonusEventsCount() {
        return boostHits.get() + obstacleHits.get() + breakdownEvents.get() + nitroEvents.get();
    }

    public String getEnvironmentMetricsSummary() {
        return String.format(
                "Environment Metrics (Bonus): enabled=%s, zones=%d, boostHits=%d, obstacleHits=%d, obstacleBlocks=%d, breakdowns=%d, nitroBoosts=%d",
                bonusEnabled, features.size(), boostHits.get(), obstacleHits.get(),
                obstaclePenaltyTriggers.get(), breakdownEvents.get(), nitroEvents.get()
        );
    }
}
