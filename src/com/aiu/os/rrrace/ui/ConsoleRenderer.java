package com.aiu.os.rrrace.ui;

import com.aiu.os.rrrace.config.RaceConfig;
import com.aiu.os.rrrace.model.Car;
import com.aiu.os.rrrace.sync.RaceSnapshot;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Clean ASCII console renderer for CLI mode and test verification output.
 * Owned by: Hassan Yasser (24100535)
 */
public class ConsoleRenderer {
    private static final int TRACK_WIDTH = 36;
    private int lastPrintedTurn = -1;

    public void printInitialConfig(RaceConfig config) {
        System.out.println("=================================================================");
        System.out.println("       AIU CSE233 - ROUND-ROBIN RACING GAME (CLI MODE)          ");
        System.out.println("=================================================================");
        System.out.println("Scheduler Thread : " + Thread.currentThread().getName());
        System.out.println("Cars             : " + config.getCarCount());
        System.out.println("Finish Distance  : " + String.format("%.1f units", config.getFinishLineDistance()));
        System.out.println("Time Quantum     : " + config.describeQuantum());
        System.out.println("Stop on 1st Win  : " + (config.isStopOnFirstWinner() ? "Yes" : "No (all finish)"));
        System.out.println("Bonus Systems    : " + (config.isBonusEnabled()
                ? "ON (Weather Thread, Boost Zones, Obstacles, Random Events)"
                : "OFF (Core RR only)"));
        System.out.println("-----------------------------------------------------------------");
        System.out.printf("%-6s %-14s %-10s %-10s%n", "ID", "Car Name", "BaseSpeed", "Status");
        for (Car c : config.instantiateCars()) {
            System.out.printf("Car-%-2d %-14s %-10.2f %-10s%n",
                    c.getId(), c.getName(), c.getBaseSpeed(), c.getStatus());
        }
        System.out.println("=================================================================\n");
    }

    public synchronized void renderUpdate(RaceSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        // Print once per completed turn or race end to keep CLI output crisp
        if (snapshot.isRaceRunning() && snapshot.getCurrentTurn() == lastPrintedTurn) {
            return;
        }
        if (snapshot.isRaceRunning() && snapshot.getActiveCarIndex() != -1) {
            return;
        }
        lastPrintedTurn = snapshot.getCurrentTurn();

        System.out.printf("[Cycle %02d | Turn %02d] Weather: %-20s%n",
                snapshot.getCurrentCycle(),
                snapshot.getCurrentTurn(),
                snapshot.getCurrentWeather());

        for (Car car : snapshot.getCars()) {
            String bar = buildTrackBar(car.getPosition(), snapshot.getFinishLineDistance());
            String rankTag = car.getFinishRank() > 0 ? " [#" + car.getFinishRank() + "]" : "";
            System.out.printf("  Car-%d %-12s |%s| %5.1f/%-5.1f %-8s (T=%d)%s%n",
                    car.getId(),
                    car.getName(),
                    bar,
                    car.getPosition(),
                    snapshot.getFinishLineDistance(),
                    car.getStatus(),
                    car.getTurnsTaken(),
                    rankTag);
        }

        if (!snapshot.getTurnHistory().isEmpty()) {
            var last = snapshot.getTurnHistory().get(snapshot.getTurnHistory().size() - 1);
            System.out.printf("  -> Last Turn: %s (+%.1f) %s%n%n",
                    last.getCarName(), last.getDelta(), last.getNote());
        } else {
            System.out.println();
        }
    }

    public void printFinalResults(RaceSnapshot snapshot) {
        System.out.println("=================================================================");
        System.out.println("                        FINAL RACE RESULTS                       ");
        System.out.println("=================================================================");
        if (snapshot.getWinnerName() != null) {
            System.out.println("WINNER: " + snapshot.getWinnerName());
        } else {
            System.out.println("WINNER: None (stopped before finish)");
        }
        System.out.println("Total Cycles: " + snapshot.getCurrentCycle()
                + " | Total Turns: " + snapshot.getCurrentTurn());
        System.out.println("-----------------------------------------------------------------");
        System.out.printf("%-6s %-14s %-12s %-10s %-8s%n", "Rank", "Car", "Position", "Status", "Turns");

        List<Car> ranked = snapshot.getCars().stream()
                .sorted(Comparator
                        .comparingInt((Car c) -> c.getFinishRank() > 0 ? c.getFinishRank() : Integer.MAX_VALUE)
                        .thenComparing(Comparator.comparingDouble(Car::getPosition).reversed()))
                .collect(Collectors.toList());

        for (int i = 0; i < ranked.size(); i++) {
            Car c = ranked.get(i);
            String rankStr = c.getFinishRank() > 0 ? "#" + c.getFinishRank() : "DNF";
            System.out.printf("%-6s %-14s %5.1f/%-6.1f %-10s %-8d%n",
                    rankStr, c.getName(), c.getPosition(), snapshot.getFinishLineDistance(),
                    c.getStatus(), c.getTurnsTaken());
        }
        System.out.println("=================================================================");
    }

    private String buildTrackBar(double position, double finishLine) {
        double ratio = Math.max(0.0, Math.min(1.0, position / finishLine));
        int marker = (int) Math.round(ratio * (TRACK_WIDTH - 1));
        StringBuilder sb = new StringBuilder(TRACK_WIDTH);
        for (int i = 0; i < TRACK_WIDTH; i++) {
            if (i < marker) {
                sb.append('=');
            } else if (i == marker) {
                sb.append('>');
            } else {
                sb.append('-');
            }
        }
        return sb.toString();
    }
}
