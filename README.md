# Android Portable Dyno (Road Dyno)

Android app (Kotlin) that measures **engine torque and power during real road driving** — a portable, in-car dynamometer. It uses the phone's **GNSS (GPS) speed signal** plus the phone's other sensors, instead of a stationary roller dyno.

Target device: **Samsung Galaxy S25** (minSdk 31, targetSdk 36).

## Measurement principle

1. The user enters the **actual measured vehicle mass** (car + driver + load) and the **gear** used for the pull.
2. The app derives the **gear ratio** from GPS speed: the user holds the engine at 1000, 2000 and 3000 RPM and confirms each point in the app; the average of the resulting ratios is used as the measurement ratio (RPM = k · speed).
3. A measurement run is: **accelerate to maximum engine RPM → press the clutch → coast** until the car slows down. Both phases are recorded with one START/STOP.
4. **Wheel torque** is the primary measured quantity: from acceleration, wheel force `F = m · dv/dt` (via least-squares slope of `v²(t)` over a time window, so it works at any sampling rate), then `M_wheel = F · r_wheel`.
5. The **coast-down phase** registers drivetrain losses (rolling resistance, aero, drivetrain) as a loss torque, interpolated at matching speeds and added to wheel torque to get **corrected engine torque**.
6. **Power** is the derived quantity, computed from torque and angular velocity: `P = M · ω = M · 2π · n / 60` (equivalently `P = M · v / r`). Torque is never computed from power — torque is the physical quantity, power is the result of calculations using torque.

Raw samples are never modified; all derived values (power, torque, losses) are computed from the raw data and exported separately.

## DIN 70020 correction

Measured net power/torque is additionally corrected to the **DIN 70020** reference atmosphere:
**1013 mbar, 20 °C (293 K), dry air** (the norm has no humidity term). The correction factor is

`k = (1013 / p) · (T / 293)^0.5`  →  `P_norm = k · P_measured` (same factor for torque),

where `p` [mbar] and `T` [K] are the ambient temperature and pressure entered for the run.
The user enters both values in the setup screen; they are stored with the session and the
DIN-corrected curve is shown on the result screen and in the exported dyno CSV.

## Features

- GNSS speed logging (GPS provider, high accuracy) in a foreground service, with GNSS status diagnostics (satellites used, raw measurement rate).
- RPM calibration dialog: capture speed at 1000 / 2000 / 3000 RPM on the selected gear.
- Run configuration: vehicle mass, gear, tyre size, calibration.
- Live recording view: current speed, sampling rate, gap/anomaly statistics, distance.
- Session history stored locally (Room), CSV export of **raw samples** and a separate CSV of the **derived dyno curve**.
- Replay of recorded runs (realtime or max speed) for offline analysis and testing.
- **Chart of torque and power vs engine RPM** (two lines, corrected values after coast-down losses), rendered without external chart libraries and saveable as **PNG into `Pictures/RoadDyno/`** (gallery-visible, shareable by e-mail).

## Tech stack

- Kotlin 2.x, Jetpack Compose (Material 3), Coroutines/Flow
- Android LocationManager (GNSS), foreground service with location type
- Room (SQLite) for sessions and raw samples
- JUnit 4 unit tests for the physics/calibration logic

## Project structure

```
app/src/main/java/com/roaddyno/app/
├── domain/       # SpeedSample model, SpeedSource interface (platform-independent)
├── gnss/         # Phone GNSS speed source, GNSS status monitor, Location -> SpeedSample mapping
├── dyno/         # Physics: DynoEngine (power/torque), RunConfiguration, RPM calibration, tyre geometry, CSV reader
├── measurement/  # Sampling statistics (rate, gaps, anomalies)
├── service/      # Foreground MeasurementService (recording state machine)
├── data/         # Room database, entities, DAO, repository
├── export/       # Raw CSV exporter, derived dyno CSV writer
├── replay/       # ReplaySpeedSource for recorded runs
└── ui/           # Compose screens and ViewModels
```

## Build and test

No Gradle wrapper is checked in; CI uses Gradle 8.13 with JDK 17.

```bash
gradle :app:testDebugUnitTest   # unit tests
gradle :app:assembleDebug       # debug APK
```

CI (`.github/workflows/android.yml`) runs tests and builds the debug APK on every push.

## Downloading the installable APK

The `Build installable APK` workflow (`.github/workflows/apk.yml`) runs on every push to `main` (and manually via *workflow_dispatch*) and commits the freshly built, installable debug APK into the **`builds/`** folder of the repository:

- `builds/latest.apk` — always the newest build
- `builds/android-road-dyno-<commit>.apk` — per-commit history

Download `builds/latest.apk` from GitHub (open the file → Download), copy it to your phone and install it (allow "install from unknown sources" on Android). The APK is debug-signed, so it installs alongside nothing and can be reinstalled over itself.

## CI status

Latest verified run on PR #8 (`vibe/readme-agents-078338`), commit `ea81c60` (DIN 70020 + review fixes):

- **Result: success** — `gradle :app:testDebugUnitTest :app:assembleDebug` passed in 1m26s
- Run: [actions/runs/52210815772](https://github.com/bmateuszideas/Android-Portable-Dyno/actions/runs/52210815772) (2026-12-28)

## Permissions

`ACCESS_FINE_LOCATION`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS` (Android 13+).

## Status

Work in progress — the app is being rewritten from scratch; see `AGENTS.md` for contributor instructions.
