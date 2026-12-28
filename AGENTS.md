# AGENTS.md — Android Portable Dyno

Instructions for AI agents (and humans) working on this repository.

## What this app is

An Android road dyno: it measures engine torque/power during real driving using GNSS speed, a user-entered vehicle mass, and a gear ratio derived from an in-app RPM calibration (1000/2000/3000 RPM points). See `README.md` for the full measurement principle.

## Language and style

- Code, comments, identifiers, commit messages: **English**.
- User-facing UI strings and validation messages: **Polish** (the user is Polish-speaking). Keep existing Polish message style.
- Kotlin official code style (`kotlin.code.style=official` in `gradle.properties`).
- No code comments unless they explain a non-obvious physical/algorithmic decision; the existing `dyno/` classes document the physics in KDoc — keep that pattern.

## Architecture rules

- `domain/` is platform-independent (no Android imports). `SpeedSource` is the only abstraction over where speed samples come from.
- `dyno/` contains pure physics/calibration logic with **no Android dependencies** — it must stay unit-testable on the JVM.
- `gnss/` adapts Android LocationManager to `SpeedSource`. Vehicle speed comes **only** from the GPS provider's `Location.speed`.
- `service/` owns the recording state machine (foreground service).
- `chart/` renders the result chart: `ChartGeometry` is pure JVM math (axis ranges/projection, unit-tested); `PowerTorqueChartRenderer` draws torque [Nm] and power [kW] as two lines vs RPM (or speed) using android.graphics only — **no chart-library dependencies**; `ChartPngSaver` writes PNG to `Pictures/RoadDyno/` via MediaStore.
- `data/` is Room; `export/` writes CSVs; `replay/` re-feeds recorded samples through `SpeedSource`.

## Physics rules (do not violate)

1. **Raw samples are immutable.** Never edit, filter destructively, or "fix" recorded samples. All derived values are computed from raw data.
2. **Torque is the primary quantity, power is derived.** From acceleration: wheel force `F = m · dv/dt` (least-squares slope of `v²(t)` over a **time-based** window, scaled by `m/2` — no fixed sample count), wheel torque `M = F · r_wheel`, and only then power `P = M · ω`. **Never compute torque from power** (`M = P/ω`) — torque is the physical value, power is the result of calculations using torque.
3. Coast-down losses are a **loss torque**, interpolated **only at matching speeds**; never invent a drag model or fabricate missing coast data. Corrected torque = wheel torque + loss torque; corrected power = corrected torque · ω.
4. RPM comes only from the gear-ratio calibration (`RPM = k · speed`), never from an arbitrary offset at standstill.
5. One START/STOP = one pull (accelerate → clutch → coast). Reject recordings containing multiple pulls or gaps crossing the run.
6. Note: the legacy seed `DynoEngine` computes torque from power (`M = P · 60 / (2πn)`) — when rewriting from scratch, invert this chain (torque first, then `P = M · ω`).
7. **DIN 70020 correction** (`dyno/Din70020.kt`): reference atmosphere 1013 mbar / 20 °C / dry air (no humidity term); factor `k = (1013/p) · (T/293)^0.5`, applied as `P_norm = k · P_measured` to the **corrected (engine) torque and power only**, never to raw samples or wheel values. Ambient temperature/pressure are user inputs stored with the session; without them no DIN values are produced.

## Testing

- Unit tests live in `app/src/test/` (JUnit 4) and cover `dyno/`, `measurement/`, `replay/`, and mapping logic. Add tests for every change to physics or calibration.
- Run: `gradle :app:testDebugUnitTest` (no wrapper checked in; CI uses Gradle 8.13 + JDK 17).
- Also run `gradle :app:assembleDebug` before opening a PR.

## Git workflow

- Work on a `vibe/<slug>-<suffix>` branch; open a **draft PR** to `main` when the branch has commits.
- Commit only the files the task changed (`git add <path>...`), never `git add -A`.
- Never push to `main` directly; never force-push. If a push is rejected as non-fast-forward, fetch and rebase, do not merge blindly.
- PR body: fill the Summary / Verification sections (commands run). Close a linked issue with `Closes #<number>` when applicable.

## Safety and scope

- Never commit secrets, tokens, keystores, or signed URLs. `allowBackup=false` is set — keep it.
- Do not add dependencies unless already used by the project or clearly required; prefer what `app/build.gradle.kts` already declares.
- Do not make the app reachable from the network or weaken permissions; this is an offline, on-device measurement tool.
- Keep `minSdk 31`, `targetSdk 36`, package `com.roaddyno.app`.

## Useful commands

```bash
gradle :app:testDebugUnitTest     # unit tests
gradle :app:assembleDebug         # debug APK -> app/build/outputs/apk/debug/
git status --short                # check for stray build artifacts before committing
```
