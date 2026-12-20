# CSE233 Operating Systems — Project Report  
## Round-Robin Racing Game

**Institution:** Alamein International University (AIU) — Faculty of Computer Science & Engineering  
**Course:** Operating Systems (`CSE233`)  
**Due Date:** `21/12/2026`  
**Language & Runtime:** Java (JDK 17 + Built-in Swing/Java2D GUI, cross-platform on Windows & Ubuntu Linux)

---

## 1. Team Members & Responsibilities

Each team member owns a dedicated package/module, implementation responsibility, testing scope, and report section:

| # | Student Name | Student ID | Primary Role | Code Ownership | Testing & Report Ownership |
|---|---|---|---|---|---|
| 1 | **Abdulrahman Mohamed** | `24100577` | Team Lead & Round-Robin Scheduler | `RaceConfig.java`, `RoundRobinScheduler.java`, `Main.java` | Tests #1, #2, #5; Architecture & Scheduler sections |
| 2 | **Youssef El-Serafy** | `24100476` | Shared State & Synchronization | `RaceState.java`, `RaceSnapshot.java`, `TurnRecord.java` | Tests #4, #6; Shared Variables & Mutex/Condition protocol |
| 3 | **Adham** | `24100500` | Car Model & Car Thread Engine | `CarStatus.java`, `Car.java`, `CarThread.java` | Test #3; Car Thread lifecycle & movement rules |
| 4 | **Khaled Mohamed** | `24100541` | Bonus Environment & Weather Thread | `WeatherCondition.java`, `TrackFeature.java`, `TrackEnvironment.java`, `WeatherUpdateThread.java` | Test #7 (Bonus); Weather, Boosts, Obstacles & Random Events |
| 5 | **Hassan Yasser** | `24100535` | GUI Animation, Console UI, Tests & Docs | `ConsoleRenderer.java`, `TrackPanel.java`, `RaceFrame.java`, `RaceTestSuite.java` | Automated Test Suite runner, `README.md`, Screenshots & Report assembly |

---

## 2. System Architecture & Design

The system directly applies **Lab 6 (Multithreading & Mutex Synchronization)** and **Lab 7 (Round-Robin Scheduler & Dispatcher)** in a modular architecture that separates configuration, thread execution, synchronization, bonus environment mechanics, and presentation.

```text
                      +-----------------------------------+
                      |   main Thread                     |
                      |   (RoundRobinScheduler)           |
                      +-----------------+-----------------+
                                        |
                    grantTurnAndWait()  |  turnCompletedSignal
                                        v
+-------------------+   lock / signals  +-----------------------------+
| WeatherUpdate     |------------------>|         RaceState           |
| Thread (Bonus)    |  updateWeather()  |  ReentrantLock (fair=true)  |
+-------------------+                   |  - Condition[] carSignals   |
                                        |  - Condition turnCompleted  |
                                        |  - Condition pauseResumed   |
                                        |  - Condition weatherChanged |
                                        +--------------+--------------+
                                                       |
                awaitCarTurn() / completeCarTurn()     |  Immutable RaceSnapshot
                     +---------------------------------+------------------+
                     |                                                    |
                     v                                                    v
   +--------------------------------------+             +--------------------------------+
   | CarThread-1 ... CarThread-N          |             | RaceFrame (EDT) /              |
   | (1 dedicated thread per racing car)  |             | ConsoleRenderer (CLI)          |
   +--------------------------------------+             +--------------------------------+
```

---

## 3. Thread Responsibilities

1. **`main` Thread (`RoundRobinScheduler`):**
   - Initializes `TrackEnvironment` and `RaceState`.
   - Spawns `N` car worker threads (`CarThread-1` … `CarThread-N`) and, when bonus features are enabled, one dedicated `WeatherUpdateThread`.
   - Executes the cyclic Round-Robin loop (`cycleNumber = 1, 2, ...`), skipping any car whose status is `FINISHED`.
   - Grants one time quantum to each eligible car via `grantTurnAndWait()`, blocking until that car signals turn completion.
   - Stops cleanly when all cars finish (default) or immediately when the first winner crosses the finish line (if `Stop on 1st Winner` is enabled).
   - Calls `signalRaceEnd()`, interrupts any sleeping threads if stopping early, and performs `join(5000)` on **every** created worker thread, verifying `TERMINATED` state.
2. **Car Threads (`CarThread-1` … `CarThread-N`):**
   - Block on their private `Condition` (`carTurnSignals[carIndex]`) until explicitly granted a turn.
   - Acknowledge weather updates posted by `WeatherUpdateThread`.
   - If `BLOCKED` (skip counter > 0 due to oil slick obstacle or engine breakdown), consume the skip turn and yield immediately.
   - Otherwise transition to `RUNNING`, advance for `timeQuantumSteps` simulation steps applying weather, boost zones, obstacle zones, and random events, and check finish-line crossing.
   - Transition to `WAITING`, `BLOCKED`, or `FINISHED`, append a `TurnRecord`, and signal `turnCompletedSignal`.
3. **`WeatherUpdateThread` (Bonus):**
   - Runs independently of the Round-Robin turn cycle.
   - Sleeps for `weatherIntervalMs`, selects a new `WeatherCondition` (`CLEAR`, `RAIN`, or `FOG`), acquires the mutex via `raceState.updateWeather()`, updates the shared weather and `weatherVersion`, and calls `weatherChangedSignal.signalAll()`.
4. **Swing EDT (GUI Mode Only):**
   - Renders immutable `RaceSnapshot` copies produced under the lock—never reads or mutates live `Car` objects directly, eliminating UI race conditions.

---

## 4. Round-Robin Scheduling Algorithm & Time Quantum

- **Time Quantum Definition:** Measured in **simulation steps per turn** (configurable from `1` to `10`, default `3`). With a step delay of `90 ms`, one turn equals roughly `270 ms` of visible animation. In headless automated tests, step delay is `0 ms` for deterministic high-speed verification.
- **Movement Rule per Step:**
  $$\Delta_{\text{step}} = \text{baseSpeed} \times M_{\text{weather}} \times M_{\text{feature}} \times M_{\text{event}}$$
  When bonus mode is disabled, $M_{\text{weather}} = M_{\text{feature}} = M_{\text{event}} = 1.0$.
- **Pseudocode:**
```text
cycle = 0; turn = 0
while (not stopRequested and not terminationConditionMet):
    cycle++
    for i = 0 to numCars - 1:
        if car[i].status == FINISHED:
            continue                              // Skip finished cars
        turn++
        grantTurnAndWait(i, cycle, turn)          // Signal Car i & block until done
        if stopOnFirstWinner and hasWinner():
            break
signalRaceEnd()
joinAllCarThreadsAndWeatherThread()
```

---

## 5. Shared Variables & Synchronization Mechanism

All shared state lives inside `RaceState.java` and is protected by **one fair mutual exclusion lock**:
```java
private final ReentrantLock lock = new ReentrantLock(true);
```
and four condition variable channels:
- `Condition[] carTurnSignals`: One condition variable per car thread so **only the scheduled car wakes up** (zero thundering herd, zero busy waiting).
- `Condition turnCompletedSignal`: Blocks the `main` scheduler thread until the active car finishes its quantum.
- `Condition pauseResumedSignal`: Suspends the scheduler cleanly when the user clicks **Pause**.
- `Condition weatherChangedSignal`: Signals weather updates from `WeatherUpdateThread`.

| Shared Variable | Type | Readers / Writers | Protection Mechanism |
|---|---|---|---|
| `cars` (position, status, rank, turnsTaken, skip/boost counters) | `List<Car>` | `main`, `CarThread-i`, UI snapshots | `lock` + ownership check `assertTurnOwnershipLocked(carIndex)` ensuring only the active car mutates its position |
| `activeCarIndex` | `int` | `main`, `CarThread-i` | `lock` + `carTurnSignals[i].await()` loop |
| `turnInProgress` | `boolean` | `main`, `CarThread-i` | `lock` + `turnCompletedSignal.await()` loop |
| `currentCycle`, `currentTurn` | `int` | `main`, `CarThread-i`, UI | `lock` |
| `currentWeather`, `weatherVersion` | `WeatherCondition`, `int` | `WeatherUpdateThread`, `CarThread-i`, UI | `lock` + `weatherChangedSignal.signalAll()` |
| `raceRunning`, `racePaused`, `raceCompleted` | `boolean` | `main`, all worker threads | `lock` + `signalAll()` on end/resume |
| `winnerName`, `finishingOrder` | `String`, `List<Car>` | Active `CarThread`, `main`, UI | `lock` (assigned strictly upon crossing finish line) |
| `recentLogs`, `turnHistory` | `Deque<String>`, `List<TurnRecord>` | `main`, `CarThread-i`, `WeatherUpdateThread` | `lock` + deep-copied into immutable `RaceSnapshot` |

**No Busy Waiting Guarantee:** Every waiting point uses a `while (predicate) condition.await();` loop inside `lock.lock() / finally { lock.unlock(); }`. Spurious wakeups are safely re-checked, and `signalRaceEnd()` wakes every waiting thread so shutdown never deadlocks even if the race is paused or stopped early.

---

## 6. Bonus Extensions Implemented (All 6)

1. **Obstacle Zones:** `Oil Slick` (`0.65×` speed, 35% chance to block next turn) and `Gravel Trap` (`0.70×` speed).
2. **Boost Zones:** `Turbo Strip` (`1.45×` speed) and `Nitro Pad` (`1.50×` speed).
3. **Dynamic Weather Conditions:** `Clear Sky` (`1.0×`), `Heavy Rain` (`0.7×`), `Dense Fog` (`0.8×`).
4. **Separate `WeatherUpdateThread`:** Periodically switches weather conditions under the mutex and increments `weatherVersion` so every car thread receives and logs weather notifications.
5. **Random Individual Events:** `ENGINE_BREAKDOWN` (6% chance per step → car becomes `BLOCKED` and loses next turn) and `NITRO_BOOST` (8% chance per step → `1.45×` boost for the turn).
6. **Live GUI Animation (`RaceFrame` + `TrackPanel`):** Dark-themed Java2D track showing lanes, active-turn blue glow, checkered finish line, boost/obstacle regions, rain/fog overlays, status badges, cyclic turn-order timeline chips, car state table, and real-time synchronization log.

---

## 7. Automated Test Evidence (All 6 Required Cases + Bonus)

Full raw output is archived in [`docs/test_evidence.txt`](test_evidence.txt) (executed on `main` thread, **7 / 7 PASS**):

| Test Case | Requirement | Measured Evidence | Result |
|---|---|---|---|
| **Test 1: Normal Race** | 3+ cars follow strict cyclic RR order | 4 cars, 32 turns, `StrictCyclic=true`: `C1->C2->C3->C4->C1->C2->C3->C4->C1->C2->C3->C4` | **PASS** |
| **Test 2: Different Time Quantum** | Changing quantum changes progress per turn | `Q=1`: `2.50` units/turn (48 turns) vs `Q=4`: `10.00` units/turn (12 turns) | **PASS** |
| **Test 3: Car Finishes Early** | Finished car is skipped in later cycles | `Rocket` finished at Turn 4 (`totalTurns=2`), `Cruise` took 8 turns, `ReceivedTurnAfterFinish=false`, `SkippedFinishedChecks=6` | **PASS** |
| **Test 4: Simultaneous Access** | Shared positions & statuses updated safely | 6 cars + rapid Weather thread: `OwnershipViolations=0`, `MonotonicPosViolations=0`, `UniqueRanks=true`, `carWaits=112`, `schedulerWaits=112`, `signals=234`, `zeroBusyWait=true` | **PASS** |
| **Test 5: Race Termination** | Stops properly on ending condition | `StopOn1stWinner`: `completed=true, finishedCount=1`; `AllFinish`: `completed=true, finishedCount=3` | **PASS** |
| **Test 6: Thread Cleanup** | All threads joined & terminated safely | `CarThreads=5 allTERMINATED=true`, `WeatherThread=TERMINATED`, `SchedulerFlag=true` | **PASS** |
| **Test 7: Bonus Extensions** | Weather thread, boosts, obstacles, events | `WeatherChanges=24, CarWeatherAcks=121, BoostHits=30, ObstacleHits=49, ObstacleBlocks=7, Breakdowns=14, NitroBoosts=20` | **PASS** |

---

## 8. Execution Screenshots

1. **Initial Setup & Starting Grid** (`docs/screenshots/01_initial_setup.png`) — Shows configurable parameters, Boost/Obstacle zones, initial `WAITING` states, and `SCHEDULER: main`.

   ![Initial Setup and Starting Grid](screenshots/01_initial_setup.png)

2. **Mid-Race Round-Robin Execution** (`docs/screenshots/02_mid_race_round_robin.png`) — Shows `C1 Apex Red` highlighted as active (`RUNNING`), `C5 Cyber Violet` temporarily `BLOCKED` after an engine breakdown, live weather updates in the log, and the cyclic turn timeline (`C2 (cy1) -> C3 (cy1) -> C4 (cy1) -> C5 (cy1) -> C1 (cy2) -> ...`).

   ![Mid-Race Round-Robin Execution](screenshots/02_mid_race_round_robin.png)

3. **Final Leaderboard & Safe Cleanup** (`docs/screenshots/03_final_leaderboard.png`) — Shows winner announcement (`Blue Bolt`), finished cars skipped in late cycles (`C1(cy14) -> C3(cy14) -> C4(cy14) -> C5(cy14) -> C4(cy15) -> C5(cy15)`), complete final ranks, and `allThreadsTerminated=true`.

   ![Final Leaderboard and Safe Cleanup](screenshots/03_final_leaderboard.png)

---

## 9. GitHub Team Integration

All five team members contributed on independent feature branches targeting `main`, preserving clean module ownership with zero merge conflicts:

| # | Team Member | Student ID | GitHub Account | Feature Branch | Status |
|---|---|---|---|---|---|
| 1 | **Abdulrahman Mohamed** | `24100577` | `abdelrahman77mohammad-ops` | `feature/abdulrahman-scheduler-metrics` | Merged (`56a800e`) |
| 2 | **Youssef El-Serafy** | `24100476` | `elserafyyousef4-tech` | `feature/youssef-sync-telemetry` | Merged (PR #1, `401074f`) |
| 3 | **Adham** | `24100500` | `adhamwaheed1` | `feature/adham-car-engine` | Merged (PR #2, `081e46a`) |
| 4 | **Khaled Mohamed** | `24100541` | `km888569-Tyson` | `feature/khaled-environment-telemetry` | Merged (PR #3, `1d9d266`) |
| 5 | **Hassan Yasser** | `24100535` | `Hass427` | `feature/hassan-ui-tests-docs` | Merged (PR #4, `0ef5f6f`) |
