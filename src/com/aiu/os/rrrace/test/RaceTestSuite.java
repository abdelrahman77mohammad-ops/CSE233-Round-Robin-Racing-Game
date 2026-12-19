package com.aiu.os.rrrace.test;

import com.aiu.os.rrrace.config.RaceConfig;
import com.aiu.os.rrrace.environment.TrackEnvironment;
import com.aiu.os.rrrace.model.Car;
import com.aiu.os.rrrace.model.CarStatus;
import com.aiu.os.rrrace.scheduler.RoundRobinScheduler;
import com.aiu.os.rrrace.sync.RaceSnapshot;
import com.aiu.os.rrrace.sync.RaceState;
import com.aiu.os.rrrace.sync.TurnRecord;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Automated verification suite covering all 6 required CSE233 test cases
 * plus Bonus Extensions verification (Test #7).
 * Outputs detailed evidence to console and docs/test_evidence.txt.
 * Owned by: Hassan Yasser (24100535)
 */
public class RaceTestSuite {
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static final class TestResult {
        public final String name;
        public final boolean passed;
        public final String evidence;

        public TestResult(String name, boolean passed, String evidence) {
            this.name = name;
            this.passed = passed;
            this.evidence = evidence;
        }
    }

    public static List<TestResult> runAllAndSave(Path evidencePath) {
        List<TestResult> results = new ArrayList<>();
        results.add(test1NormalRaceCyclicOrder());
        results.add(test2DifferentTimeQuantum());
        results.add(test3CarFinishesEarlySkipped());
        results.add(test4SimultaneousAccessSafety());
        results.add(test5RaceTerminationConditions());
        results.add(test6ThreadCleanup());
        results.add(test7BonusExtensions());

        StringBuilder report = new StringBuilder();
        report.append("=====================================================================\n");
        report.append("  AIU CSE233 - ROUND-ROBIN RACING GAME: AUTOMATED TEST EVIDENCE\n");
        report.append("  Executed: ").append(LocalDateTime.now().format(TS_FMT)).append("\n");
        report.append("  Runner Thread: ").append(Thread.currentThread().getName()).append("\n");
        report.append("=====================================================================\n\n");

        int passedCount = 0;
        for (TestResult r : results) {
            if (r.passed) {
                passedCount++;
            }
            report.append(r.passed ? "[PASS] " : "[FAIL] ").append(r.name).append("\n");
            report.append("       ").append(r.evidence.replace("\n", "\n       ")).append("\n\n");
        }

        report.append("---------------------------------------------------------------------\n");
        report.append(String.format("SUMMARY: %d / %d tests passed.%n", passedCount, results.size()));
        report.append("=====================================================================\n");

        String text = report.toString();
        System.out.print(text);

        if (evidencePath != null) {
            try {
                if (evidencePath.getParent() != null) {
                    Files.createDirectories(evidencePath.getParent());
                }
                Files.writeString(evidencePath, text, StandardCharsets.UTF_8);
                System.out.println("[Evidence] Saved to: " + evidencePath.toAbsolutePath());
            } catch (IOException e) {
                System.err.println("[Evidence] Failed to write file: " + e.getMessage());
            }
        }

        return results;
    }

    public static Path defaultEvidencePath() {
        return Paths.get("docs", "test_evidence.txt");
    }

    /** Test Case 1: Normal race with 4 cars follows strict cyclic RR order. */
    private static TestResult test1NormalRaceCyclicOrder() {
        List<Car> cars = List.of(
                new Car(1, "Car-A", "#EF4444", 3.0),
                new Car(2, "Car-B", "#3B82F6", 3.0),
                new Car(3, "Car-C", "#10B981", 3.0),
                new Car(4, "Car-D", "#F59E0B", 3.0)
        );
        RaceConfig cfg = new RaceConfig(cars, 45.0, 2, 0L, false, false, 1000L, 42L);
        RoundRobinScheduler scheduler = new RoundRobinScheduler(cfg, null);
        RaceSnapshot snap = scheduler.runRace();

        List<TurnRecord> history = snap.getTurnHistory();
        boolean orderValid = !history.isEmpty();
        int expectedId = 1;
        StringBuilder seq = new StringBuilder();
        for (int i = 0; i < history.size(); i++) {
            TurnRecord tr = history.get(i);
            if (i < 12) {
                seq.append("C").append(tr.getCarId());
                if (i < 11) seq.append("->");
            }
            if (tr.getCarId() != expectedId) {
                orderValid = false;
                break;
            }
            expectedId = (expectedId % 4) + 1;
        }

        boolean allFinished = snap.getFinishingOrder().size() == 4;
        boolean passed = orderValid && allFinished;
        return new TestResult(
                "Test 1: Normal Race (Cyclic Round-Robin Order)",
                passed,
                "Cars=4, TotalTurns=" + history.size()
                        + ", AllFinished=" + allFinished
                        + ", StrictCyclic=" + orderValid
                        + "\nFirst 12 turns: " + seq
        );
    }

    /** Test Case 2: Different time quantum scales progress per turn proportionally. */
    private static TestResult test2DifferentTimeQuantum() {
        List<Car> cars1 = List.of(
                new Car(1, "Q1-A", "#EF4444", 2.5),
                new Car(2, "Q1-B", "#3B82F6", 2.5),
                new Car(3, "Q1-C", "#10B981", 2.5)
        );
        List<Car> cars2 = List.of(
                new Car(1, "Q4-A", "#EF4444", 2.5),
                new Car(2, "Q4-B", "#3B82F6", 2.5),
                new Car(3, "Q4-C", "#10B981", 2.5)
        );

        RaceSnapshot snapQ1 = new RoundRobinScheduler(
                new RaceConfig(cars1, 40.0, 1, 0L, false, false, 1000L, 1L), null).runRace();
        RaceSnapshot snapQ4 = new RoundRobinScheduler(
                new RaceConfig(cars2, 40.0, 4, 0L, false, false, 1000L, 1L), null).runRace();

        double firstTurnQ1 = snapQ1.getTurnHistory().get(0).getDelta();
        double firstTurnQ4 = snapQ4.getTurnHistory().get(0).getDelta();
        int turnsQ1 = snapQ1.getCurrentTurn();
        int turnsQ4 = snapQ4.getCurrentTurn();

        boolean passed = Math.abs(firstTurnQ1 - 2.5) < 0.001
                && Math.abs(firstTurnQ4 - 10.0) < 0.001
                && turnsQ4 < turnsQ1;

        return new TestResult(
                "Test 2: Different Time Quantum",
                passed,
                String.format("Quantum=1 -> delta/turn=%.2f, totalTurns=%d | Quantum=4 -> delta/turn=%.2f, totalTurns=%d",
                        firstTurnQ1, turnsQ1, firstTurnQ4, turnsQ4)
        );
    }

    /** Test Case 3: Fast car finishes early and receives zero turns in subsequent cycles. */
    private static TestResult test3CarFinishesEarlySkipped() {
        List<Car> cars = List.of(
                new Car(1, "Rocket", "#EF4444", 12.0),
                new Car(2, "Cruise", "#3B82F6", 2.5),
                new Car(3, "Steady", "#10B981", 2.5)
        );
        RaceConfig cfg = new RaceConfig(cars, 40.0, 2, 0L, false, false, 1000L, 7L);
        RoundRobinScheduler scheduler = new RoundRobinScheduler(cfg, null);
        RaceSnapshot snap = scheduler.runRace();

        int rocketFinishTurn = -1;
        boolean rocketTurnAfterFinish = false;
        for (TurnRecord tr : snap.getTurnHistory()) {
            if (tr.getCarId() == 1) {
                if (rocketFinishTurn != -1) {
                    rocketTurnAfterFinish = true;
                }
                if (tr.getStatusAfter() == CarStatus.FINISHED) {
                    rocketFinishTurn = tr.getTurnNumber();
                }
            }
        }

        int rocketTurns = snap.getCars().get(0).getTurnsTaken();
        int cruiseTurns = snap.getCars().get(1).getTurnsTaken();
        int skippedChecks = scheduler.getSkippedFinishedCount();
        boolean passed = rocketFinishTurn > 0 && !rocketTurnAfterFinish && cruiseTurns > rocketTurns
                && snap.getCars().get(0).isFinished() && CarStatus.FINISHED.isTerminal()
                && skippedChecks > 0;

        return new TestResult(
                "Test 3: Car Finishes Early (Skipped in Later Cycles)",
                passed,
                "Rocket finished at Turn=" + rocketFinishTurn
                        + " (totalTurns=" + rocketTurns + "), Cruise totalTurns=" + cruiseTurns
                        + ", ReceivedTurnAfterFinish=" + rocketTurnAfterFinish
                        + ", SkippedFinishedChecks=" + skippedChecks
        );
    }

    /** Test Case 4: Simultaneous access under 6 cars + fast weather thread yields zero violations. */
    private static TestResult test4SimultaneousAccessSafety() {
        List<Car> cars = RaceConfig.createDefaultCars(6);
        RaceConfig cfg = new RaceConfig(cars, 120.0, 3, 2L, false, true, 80L, 99L);
        RoundRobinScheduler scheduler = new RoundRobinScheduler(cfg, null);
        RaceSnapshot snap = scheduler.runRace();
        RaceState state = scheduler.getRaceState();

        int ownershipViolations = state.getConcurrentViolationCount();
        int monotonicViolations = state.getMonotonicPositionViolationCount();
        boolean allValidRanks = snap.getFinishingOrder().size() == 6;

        boolean uniqueRanks = true;
        for (int i = 0; i < snap.getFinishingOrder().size(); i++) {
            if (snap.getFinishingOrder().get(i).getFinishRank() != i + 1) {
                uniqueRanks = false;
            }
        }

        boolean passed = ownershipViolations == 0 && monotonicViolations == 0
                && allValidRanks && uniqueRanks
                && state.isSyncHealthy()
                && state.getCarWaitCount() > 0
                && state.getSchedulerWaitCount() > 0
                && state.getSignalDispatchCount() > 0
                && snap.getFinishedCarCount() == 6;

        return new TestResult(
                "Test 4: Simultaneous Access & Shared State Integrity",
                passed,
                "Cars=6, OwnershipViolations=" + ownershipViolations
                        + ", MonotonicPosViolations=" + monotonicViolations
                        + ", FinishingOrderSize=" + snap.getFinishingOrder().size()
                        + ", UniqueRanks=" + uniqueRanks
                        + "\n" + state.getSyncMetricsSummary()
        );
    }

    /** Test Case 5: Verify both stop-on-first-winner and all-finish termination conditions. */
    private static TestResult test5RaceTerminationConditions() {
        List<Car> carsA = List.of(
                new Car(1, "Sprinter", "#EF4444", 10.0),
                new Car(2, "Walker", "#3B82F6", 2.0),
                new Car(3, "Jogger", "#10B981", 2.0)
        );
        RaceSnapshot stopFirst = new RoundRobinScheduler(
                new RaceConfig(carsA, 40.0, 2, 0L, true, false, 1000L, 3L), null).runRace();

        List<Car> carsB = List.of(
                new Car(1, "Sprinter", "#EF4444", 10.0),
                new Car(2, "Walker", "#3B82F6", 2.0),
                new Car(3, "Jogger", "#10B981", 2.0)
        );
        RaceSnapshot allFinish = new RoundRobinScheduler(
                new RaceConfig(carsB, 40.0, 2, 0L, false, false, 1000L, 3L), null).runRace();

        boolean stopFirstOk = stopFirst.isRaceCompleted() && !stopFirst.isRaceRunning()
                && stopFirst.getWinnerName() != null && stopFirst.getFinishingOrder().size() == 1;
        boolean allFinishOk = allFinish.isRaceCompleted() && !allFinish.isRaceRunning()
                && allFinish.getFinishingOrder().size() == 3;

        boolean passed = stopFirstOk && allFinishOk;
        return new TestResult(
                "Test 5: Race Termination (Stop-on-Winner & All-Finish)",
                passed,
                "StopOn1stWinner: completed=" + stopFirst.isRaceCompleted()
                        + ", finishedCount=" + stopFirst.getFinishingOrder().size()
                        + ", winner=" + stopFirst.getWinnerName()
                        + "\nAllFinish: completed=" + allFinish.isRaceCompleted()
                        + ", finishedCount=" + allFinish.getFinishingOrder().size()
        );
    }

    /** Test Case 6: Every created car thread and weather thread is safely joined and TERMINATED. */
    private static TestResult test6ThreadCleanup() {
        List<Car> cars = RaceConfig.createDefaultCars(5);
        RaceConfig cfg = new RaceConfig(cars, 60.0, 2, 2L, false, true, 80L, 123L);
        RoundRobinScheduler scheduler = new RoundRobinScheduler(cfg, null);
        scheduler.runRace();

        List<Thread> carThreads = scheduler.getManagedCarThreads();
        Thread weatherThread = scheduler.getWeatherThread();

        boolean allCarsDead = carThreads.size() == 5;
        for (Thread t : carThreads) {
            if (t.isAlive() || t.getState() != Thread.State.TERMINATED) {
                allCarsDead = false;
            }
        }
        boolean weatherDead = weatherThread != null
                && !weatherThread.isAlive()
                && weatherThread.getState() == Thread.State.TERMINATED;

        boolean passed = scheduler.wereAllThreadsStarted()
                && scheduler.areAllThreadsTerminated()
                && allCarsDead && weatherDead;

        return new TestResult(
                "Test 6: Thread Cleanup (Safe join() & Termination)",
                passed,
                "CarThreads=" + carThreads.size() + " allTERMINATED=" + allCarsDead
                        + ", WeatherThread=" + (weatherThread != null ? weatherThread.getState() : "null")
                        + ", SchedulerFlag=" + scheduler.areAllThreadsTerminated()
        );
    }

    /** Test Case 7 (Bonus): Verify dynamic weather thread, boosts, obstacles, and random events. */
    private static TestResult test7BonusExtensions() {
        List<Car> cars = RaceConfig.createDefaultCars(5);
        RaceConfig cfg = new RaceConfig(cars, 150.0, 2, 6L, false, true, 85L, 2026L);
        RoundRobinScheduler scheduler = new RoundRobinScheduler(cfg, null);
        scheduler.runRace();

        RaceState state = scheduler.getRaceState();
        TrackEnvironment env = scheduler.getEnvironment();

        int weatherChanges = state.getWeatherChangeCount();
        int weatherAcks = state.getWeatherAckCount();
        int boostHits = env.getBoostHits();
        int obstacleHits = env.getObstacleHits();
        int randomEvents = env.getBreakdownEvents() + env.getNitroEvents();

        boolean passed = weatherChanges >= 1 && weatherAcks >= 1
                && boostHits >= 1 && obstacleHits >= 1 && randomEvents >= 1
                && env.getTotalBonusEventsCount() >= 3;

        return new TestResult(
                "Test 7 (Bonus): Weather Thread, Boost Zones, Obstacles & Events",
                passed,
                "WeatherChanges=" + weatherChanges + ", CarWeatherAcks=" + weatherAcks
                        + ", BoostHits=" + boostHits + ", ObstacleHits=" + obstacleHits
                        + ", Breakdowns=" + env.getBreakdownEvents()
                        + ", NitroBoosts=" + env.getNitroEvents()
                        + "\n" + env.getEnvironmentMetricsSummary()
        );
    }
}
