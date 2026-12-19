# Round-Robin Racing Game — CSE233 Operating Systems Project

**Alamein International University (AIU)**  
Faculty of Computer Science & Engineering  
Course: Operating Systems (`CSE233`)  
Due Date: `21/12/2026`

A multithreaded **Round-Robin Racing Game** written in **Java (JDK 17 + built-in Swing GUI)**. Each racing car runs on its own dedicated thread, the **`main` thread** acts as the **Round-Robin Scheduler**, and all shared state is strictly protected with a fair **Mutex (`ReentrantLock`)** and **Condition Variables** with **zero busy waiting**.

---

## Team Members & Responsibilities

| # | Name | Student ID | Role | Owned Files |
|---|---|---|---|---|
| 1 | **Abdulrahman Mohamed** | `24100577` | Team Lead, Race Setup, Round-Robin Scheduler & Entry Point | `config/RaceConfig.java`, `scheduler/RoundRobinScheduler.java`, `Main.java` |
| 2 | **Youssef El-Serafy** | `24100476` | Shared State & Synchronization (Mutex + Condition Variables) | `sync/RaceState.java`, `sync/RaceSnapshot.java`, `sync/TurnRecord.java` |
| 3 | **Adham** | `24100500` | Car Model & Car Thread Execution Engine | `model/CarStatus.java`, `model/Car.java`, `thread/CarThread.java` |
| 4 | **Khaled Mohamed** | `24100541` | Bonus Systems (Weather Thread, Boost Zones, Obstacles, Events) | `environment/WeatherCondition.java`, `environment/TrackFeature.java`, `environment/TrackEnvironment.java`, `environment/WeatherUpdateThread.java` |
| 5 | **Hassan Yasser** | `24100535` | GUI Animation, Console Renderer, Automated Tests & Docs | `ui/ConsoleRenderer.java`, `ui/TrackPanel.java`, `ui/RaceFrame.java`, `test/RaceTestSuite.java`, `README.md`, `docs/*` |

---

## Project Structure

```text
RoundRobinRacingGame/
├── .idea/                              # IntelliJ IDEA project metadata (JDK 17)
├── RoundRobinRacingGame.iml            # IntelliJ module definition
├── run_windows.bat                     # Compile & run script (Windows)
├── run_ubuntu.sh                       # Compile & run script (VMware Ubuntu)
├── README.md                           # Build/run instructions and overview
├── docs/
│   ├── PROJECT_REPORT.md               # Full OS design & synchronization report
│   ├── test_evidence.txt               # Generated evidence from 7 automated tests
│   └── screenshots/
│       ├── 01_initial_setup.png
│       ├── 02_mid_race_round_robin.png
│       └── 03_final_leaderboard.png
└── src/com/aiu/os/rrrace/
    ├── Main.java                       # Entry point (GUI / CLI / Tests / Screenshots)
    ├── config/RaceConfig.java          # Race parameters & validation
    ├── model/
    │   ├── CarStatus.java              # WAITING, RUNNING, BLOCKED, FINISHED
    │   └── Car.java                    # Car attributes & snapshot copy helper
    ├── environment/
    │   ├── WeatherCondition.java       # CLEAR (1.0x), RAIN (0.7x), FOG (0.8x)
    │   ├── TrackFeature.java           # Boost Zone / Obstacle Zone definitions
    │   ├── TrackEnvironment.java       # Feature generation & random events
    │   └── WeatherUpdateThread.java    # Dedicated dynamic weather worker thread
    ├── sync/
    │   ├── RaceState.java              # Fair ReentrantLock + Condition Variables
    │   ├── RaceSnapshot.java           # Immutable state snapshot for UI/CLI
    │   └── TurnRecord.java             # History record of each RR scheduling turn
    ├── thread/
    │   └── CarThread.java              # Dedicated thread per racing car
    ├── scheduler/
    │   └── RoundRobinScheduler.java    # Cyclic Round-Robin scheduler on `main`
    ├── ui/
    │   ├── ConsoleRenderer.java        # ASCII track renderer for CLI mode
    │   ├── TrackPanel.java             # Dark Java2D animated racing track
    │   └── RaceFrame.java              # Complete Swing dashboard & controls
    └── test/
        └── RaceTestSuite.java          # 6 required test cases + Bonus Test #7
```

---

## Prerequisites

- **Java JDK 17 or newer** (no external libraries required — pure JDK + Swing).
- Works identically on **Windows** (IntelliJ IDEA or Command Prompt) and **Ubuntu Linux** (VMware).

Install JDK 17 on Ubuntu if not already installed:
```bash
sudo apt update && sudo apt install -y openjdk-17-jdk
java -version
javac -version
```

---

## How to Build & Run

### Option 1: IntelliJ IDEA (Recommended for GUI Demo)
1. Open IntelliJ IDEA → **Open** → select `RoundRobinRacingGame`.
2. Verify Project SDK is set to **JDK 17** (`File → Project Structure → Project`).
3. Run `src/com/aiu/os/rrrace/Main.java`.

### Option 2: Windows Script
```bat
run_windows.bat
run_windows.bat --cli --cars=5 --distance=100 --quantum=3 --delay=40
run_windows.bat --test
```

### Option 3: VMware Ubuntu Script
```bash
chmod +x run_ubuntu.sh
./run_ubuntu.sh                   # GUI mode (if desktop session available)
./run_ubuntu.sh --cli             # Terminal ASCII mode
./run_ubuntu.sh --test            # Run all 7 automated tests & generate evidence
```

---

## Controls & Time Quantum Definition

- **Time Quantum Unit:** Measured in **simulation steps per turn** (configurable from `1` to `10` steps). During one turn, the scheduled car executes `quantum` movement steps (each step takes `Step Delay` ms for visible animation, or `0 ms` in instant test runs).
- **GUI Controls:**
  - **Cars (`3–6`)**: Number of racing car threads.
  - **Distance (`40–250`)**: Shared finish-line distance.
  - **Quantum (steps)**: Number of movement steps per Round-Robin turn.
  - **Step Delay (ms)**: Animation delay per step.
  - **Bonus Checkbox**: Toggle Weather Thread, Boost Zones, Obstacle Zones, and Random Events ON/OFF.
  - **Stop on 1st Winner**: Choose whether to stop immediately after the winner finishes or let all remaining cars complete the race.
  - **Start Race / Pause-Resume / Stop / Reset / Run 7 Tests**.
- **CLI Flags (`--cli`):**
  - `--cars=N`, `--distance=D`, `--quantum=Q`, `--delay=MS`, `--no-bonus`, `--stop-first`.

---

## Core & Bonus Features Summary

- **Core Requirements:** Configurable 3–6 car threads, shared finish line, configurable time quantum, cyclic Round-Robin scheduler on `main`, skipping finished cars, Mutex + Condition Variable signaling (no busy waiting), periodic track display with cycle/turn numbers, winner announcement + final ranking, safe `join()` cleanup for every thread, and all 6 required test cases with evidence.
- **All 6 Bonus Extensions Included:**
  1. Random/track **Obstacles** (`Oil Slick`, `Gravel Trap`) that reduce speed and can block a car for 1 turn.
  2. **Boost Zones** (`Turbo Strip`, `Nitro Pad`) that temporarily accelerate movement.
  3. **Dynamic Weather Conditions** (`Clear Sky`, `Heavy Rain`, `Dense Fog`) affecting speed multipliers.
  4. Separate **`WeatherUpdateThread`** that updates weather periodically and notifies car threads safely.
  5. **Random Individual Events** (`ENGINE_BREAKDOWN` → skip next turn, `NITRO_BOOST` → `1.45×` speed).
  6. **Dark Swing GUI Animation** with live car tracks, active Round-Robin glow, cyclic turn timeline, live thread status table, and synchronization log.

---

## Test Evidence & Documentation

- Detailed Design & OS Report: [`docs/PROJECT_REPORT.md`](docs/PROJECT_REPORT.md)
- Automated Test Evidence (7/7 PASS): [`docs/test_evidence.txt`](docs/test_evidence.txt)
- Screenshots: `docs/screenshots/01_initial_setup.png`, `02_mid_race_round_robin.png`, `03_final_leaderboard.png`
