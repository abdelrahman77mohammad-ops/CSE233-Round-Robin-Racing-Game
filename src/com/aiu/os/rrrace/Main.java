package com.aiu.os.rrrace;

import com.aiu.os.rrrace.config.RaceConfig;
import com.aiu.os.rrrace.scheduler.RoundRobinScheduler;
import com.aiu.os.rrrace.sync.RaceSnapshot;
import com.aiu.os.rrrace.test.RaceTestSuite;
import com.aiu.os.rrrace.ui.ConsoleRenderer;
import com.aiu.os.rrrace.ui.RaceFrame;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Entry point for the AIU CSE233 Round-Robin Racing Game.
 * Supported modes:
 *   (default)               -> Swing GUI (main thread acts as Round-Robin Scheduler)
 *   --cli                   -> Console ASCII mode (supports --cars=N --distance=D --quantum=Q --delay=MS --no-bonus --stop-first)
 *   --test                  -> Automated 7-test verification suite + saves docs/test_evidence.txt
 *   --capture-screenshots   -> Runs a real seeded GUI race and saves 3 PNG screenshots under docs/screenshots/
 *
 * Owned by: Abdulrahman Mohamed (24100577)
 */
public class Main {

    /** Coordinates GUI button triggers back to the main thread so `main` runs the scheduler. */
    private static final class MainCoordinator {
        private final ReentrantLock lock = new ReentrantLock();
        private final Condition commandAvailable = lock.newCondition();
        private RaceConfig pendingRaceConfig = null;
        private boolean pendingTests = false;
        private boolean exitRequested = false;

        void submitStartRace(RaceConfig cfg) {
            lock.lock();
            try {
                pendingRaceConfig = cfg;
                commandAvailable.signalAll();
            } finally {
                lock.unlock();
            }
        }

        void submitRunTests() {
            lock.lock();
            try {
                pendingTests = true;
                commandAvailable.signalAll();
            } finally {
                lock.unlock();
            }
        }

        void requestExit() {
            lock.lock();
            try {
                exitRequested = true;
                commandAvailable.signalAll();
            } finally {
                lock.unlock();
            }
        }

        Command awaitNext() throws InterruptedException {
            lock.lock();
            try {
                while (!exitRequested && pendingRaceConfig == null && !pendingTests) {
                    commandAvailable.await();
                }
                if (exitRequested) {
                    return Command.exit();
                }
                if (pendingTests) {
                    pendingTests = false;
                    return Command.runTests();
                }
                RaceConfig cfg = pendingRaceConfig;
                pendingRaceConfig = null;
                return Command.startRace(cfg);
            } finally {
                lock.unlock();
            }
        }

        static final class Command {
            enum Type { START_RACE, RUN_TESTS, EXIT }
            final Type type;
            final RaceConfig config;

            Command(Type type, RaceConfig config) {
                this.type = type;
                this.config = config;
            }

            static Command startRace(RaceConfig cfg) { return new Command(Type.START_RACE, cfg); }
            static Command runTests() { return new Command(Type.RUN_TESTS, null); }
            static Command exit() { return new Command(Type.EXIT, null); }
        }
    }

    private static volatile RoundRobinScheduler activeScheduler;

    public static void main(String[] args) throws Exception {
        for (String arg : args) {
            if ("--help".equalsIgnoreCase(arg) || "-h".equalsIgnoreCase(arg)) {
                printUsage();
                return;
            }
            if ("--test".equalsIgnoreCase(arg)) {
                runTestMode();
                return;
            }
            if ("--cli".equalsIgnoreCase(arg)) {
                runCliMode(args);
                return;
            }
            if ("--capture-screenshots".equalsIgnoreCase(arg)) {
                runScreenshotCaptureMode();
                return;
            }
        }
        runGuiMode();
    }

    private static void printUsage() {
        System.out.println("AIU CSE233 - Round-Robin Racing Game");
        System.out.println("Usage: java -cp out/production/RoundRobinRacingGame com.aiu.os.rrrace.Main [options]");
        System.out.println();
        System.out.println("Modes:");
        System.out.println("  (no args)              Launch Swing GUI dashboard (main thread runs RR scheduler)");
        System.out.println("  --cli                  Run ASCII terminal mode");
        System.out.println("  --test                 Run all 7 automated verification tests & save docs/test_evidence.txt");
        System.out.println("  --capture-screenshots  Run a seeded race and capture 3 PNG screenshots under docs/screenshots/");
        System.out.println("  --help, -h             Display this help message");
        System.out.println();
        System.out.println("CLI options (used with --cli):");
        System.out.println("  --cars=N               Number of racing cars (3-6, default: 5)");
        System.out.println("  --distance=D           Finish-line distance in units (default: 100)");
        System.out.println("  --quantum=Q            Time quantum in simulation steps per turn (default: 3)");
        System.out.println("  --delay=MS             Animation delay per step in ms (default: 40)");
        System.out.println("  --no-bonus             Disable Weather Thread, Boost Zones, Obstacles & Random Events");
        System.out.println("  --stop-first           Stop race immediately when the first winner finishes");
    }

    private static void runTestMode() {
        List<RaceTestSuite.TestResult> results = RaceTestSuite.runAllAndSave(RaceTestSuite.defaultEvidencePath());
        boolean allPassed = results.stream().allMatch(r -> r.passed);
        if (!allPassed) {
            System.exit(1);
        }
    }

    private static void runCliMode(String[] args) {
        int cars = 5;
        double distance = 100.0;
        int quantum = 3;
        long delay = 40L;
        boolean bonus = true;
        boolean stopFirst = false;

        for (String arg : args) {
            if (arg.startsWith("--cars=")) {
                cars = Integer.parseInt(arg.substring("--cars=".length()));
            } else if (arg.startsWith("--distance=")) {
                distance = Double.parseDouble(arg.substring("--distance=".length()));
            } else if (arg.startsWith("--quantum=")) {
                quantum = Integer.parseInt(arg.substring("--quantum=".length()));
            } else if (arg.startsWith("--delay=")) {
                delay = Long.parseLong(arg.substring("--delay=".length()));
            } else if ("--no-bonus".equalsIgnoreCase(arg)) {
                bonus = false;
            } else if ("--stop-first".equalsIgnoreCase(arg)) {
                stopFirst = true;
            }
        }

        RaceConfig config = new RaceConfig(
                RaceConfig.createDefaultCars(cars),
                distance,
                quantum,
                delay,
                stopFirst,
                bonus,
                600L,
                2026L
        );

        ConsoleRenderer renderer = new ConsoleRenderer();
        renderer.printInitialConfig(config);

        RoundRobinScheduler scheduler = new RoundRobinScheduler(config, renderer::renderUpdate);
        RaceSnapshot finalSnapshot = scheduler.runRace();
        renderer.printFinalResults(finalSnapshot);
        System.out.println(scheduler.getSchedulerMetricsSummary());
    }

    private static void runGuiMode() throws Exception {
        installDarkFriendlyLookAndFeel();
        MainCoordinator coordinator = new MainCoordinator();
        RaceFrame[] frameRef = new RaceFrame[1];

        SwingUtilities.invokeAndWait(() -> {
            RaceFrame frame = new RaceFrame(new RaceFrame.RaceActionListener() {
                @Override
                public void onStartRequested(RaceConfig config) {
                    coordinator.submitStartRace(config);
                }

                @Override
                public void onPauseToggleRequested() {
                    RoundRobinScheduler sched = activeScheduler;
                    if (sched != null) {
                        sched.setPaused(!sched.isPaused());
                    }
                }

                @Override
                public void onStopRequested() {
                    RoundRobinScheduler sched = activeScheduler;
                    if (sched != null) {
                        sched.requestStop();
                    }
                }

                @Override
                public void onResetRequested(RaceConfig config) {
                    activeScheduler = null;
                }

                @Override
                public void onRunTestsRequested() {
                    coordinator.submitRunTests();
                }
            });
            frame.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosing(java.awt.event.WindowEvent e) {
                    RoundRobinScheduler sched = activeScheduler;
                    if (sched != null) {
                        sched.requestStop();
                    }
                    coordinator.requestExit();
                }
            });
            frameRef[0] = frame;
            frame.setVisible(true);
        });

        // Main thread itself stays as the Round-Robin Scheduler host loop
        while (true) {
            MainCoordinator.Command cmd = coordinator.awaitNext();
            if (cmd.type == MainCoordinator.Command.Type.EXIT) {
                break;
            }
            if (cmd.type == MainCoordinator.Command.Type.RUN_TESTS) {
                Path evidencePath = RaceTestSuite.defaultEvidencePath();
                RaceTestSuite.runAllAndSave(evidencePath);
                String text = "Tests completed.";
                try {
                    text = Files.readString(evidencePath, StandardCharsets.UTF_8);
                } catch (IOException ignored) {
                }
                frameRef[0].showTestSummaryDialog(text);
                continue;
            }
            if (cmd.type == MainCoordinator.Command.Type.START_RACE) {
                RoundRobinScheduler scheduler = new RoundRobinScheduler(
                        cmd.config,
                        snapshot -> frameRef[0].updateSnapshotAsync(snapshot)
                );
                activeScheduler = scheduler;
                RaceSnapshot finalSnap = scheduler.runRace();
                frameRef[0].updateSnapshotAsync(finalSnap);
                activeScheduler = null;
            }
        }
    }

    private static void runScreenshotCaptureMode() throws Exception {
        installDarkFriendlyLookAndFeel();
        Path shotsDir = Paths.get("docs", "screenshots");
        Files.createDirectories(shotsDir);

        RaceConfig config = new RaceConfig(
                RaceConfig.createDefaultCars(5),
                100.0,
                3,
                18L,
                false,
                true,
                220L,
                2026L
        );

        RaceFrame[] frameRef = new RaceFrame[1];
        SwingUtilities.invokeAndWait(() -> {
            RaceFrame frame = new RaceFrame(null);
            frame.showInitialConfig(config);
            frame.setVisible(true);
            frame.validate();
            frameRef[0] = frame;
        });

        Thread.sleep(250L);
        captureOnEdt(frameRef[0], shotsDir.resolve("01_initial_setup.png"));

        AtomicBoolean midCaptured = new AtomicBoolean(false);
        RoundRobinScheduler scheduler = new RoundRobinScheduler(config, snapshot -> {
            SwingUtilities.invokeLater(() -> frameRef[0].applySnapshot(snapshot));
            if (!midCaptured.get() && snapshot.getCurrentTurn() >= 11 && snapshot.getActiveCarIndex() >= 0) {
                if (midCaptured.compareAndSet(false, true)) {
                    try {
                        Thread.sleep(40L);
                        SwingUtilities.invokeAndWait(() -> {
                            frameRef[0].applySnapshot(snapshot);
                            try {
                                frameRef[0].captureScreenshot(shotsDir.resolve("02_mid_race_round_robin.png"));
                            } catch (IOException e) {
                                throw new RuntimeException(e);
                            }
                        });
                    } catch (Exception e) {
                        System.err.println("[Screenshot] Mid-race capture error: " + e.getMessage());
                    }
                }
            }
        });

        RaceSnapshot finalSnap = scheduler.runRace();
        SwingUtilities.invokeAndWait(() -> frameRef[0].applySnapshot(finalSnap));
        Thread.sleep(200L);
        captureOnEdt(frameRef[0], shotsDir.resolve("03_final_leaderboard.png"));

        SwingUtilities.invokeAndWait(() -> frameRef[0].dispose());
        System.out.println("[Screenshots] Saved 3 PNG screenshots to: " + shotsDir.toAbsolutePath());
    }

    private static void captureOnEdt(RaceFrame frame, Path path) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                frame.captureScreenshot(path);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        });
    }

    private static void installDarkFriendlyLookAndFeel() {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {
        }
    }
}
