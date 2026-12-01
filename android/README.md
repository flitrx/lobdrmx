# Duramax Command — Android

Native Android OBD-II scanner for the **2008 Chevrolet Silverado 2500HD,
LMM 6.6L Duramax (Allison 1000)**, ported from the Figma Make web app in
this repo (`src/App.tsx`). Same theme, same gauge set, same 18 PIDs.

## What it is

- Kotlin + Jetpack Compose, `minSdk 26`, `targetSdk 34`, `compileSdk 34`.
- Application ID: `com.duramax.command`.
- Real ELM327 connectivity over **Bluetooth Classic SPP** and **Wi-Fi TCP**.
  Demo mode exists only as an explicitly labeled demo — it is **off by
  default** and can never be mistaken for live data.

## Build

1. Open this repository in **Android Studio** (Ladybug or newer).
2. Let Gradle sync (downloads AGP 8.5.2, Kotlin 2.0.20, Compose BOM
   2024.09.00 — first sync needs internet).
3. Build → **Make Project**, or from the terminal:

   ```bash
   cd android
   ./gradlew assembleDebug
   ```

   The APK lands at `app/build/outputs/apk/debug/app-debug.apk`. Install it
   on a phone with `adb install app/build/outputs/apk/debug/app-debug.apk`.
   (If `./gradlew` says "Permission denied", run `chmod +x gradlew` first.)

> Note: this project was authored and statically reviewed without an
> Android SDK in the authoring environment, so a full Gradle build has not
> been run yet. The first Android Studio sync/build is the verification
> step — please report any compile error back against this README.

## Connect a Bluetooth ELM327 adapter

1. Pair the adapter in Android Settings → Bluetooth first (most ELM327
   clones use PIN `1234` or `0000`).
2. Open the app → **Connect** (or tap CONNECT ADAPTER).
3. Grant Bluetooth permissions when asked.
4. Under **Bluetooth adapter**, tap your paired adapter's name.
5. The app sends the ELM327 init sequence (`ATZ`, `ATE0`, `ATL0`, `ATS0`,
   `ATH0`, `ATSP0` with fallback to `ATSP6` for CAN 11-bit 500k), probes
   `0100`, then starts polling at ~4 Hz. Watch the init log on the
   connection screen if anything fails.

## Connect a Wi-Fi ELM327 adapter

1. Join the adapter's Wi-Fi network from Android Settings (most adapters
   broadcast their own SSID, e.g. `OBDII` / `WiFi_OBDII`).
2. In the app → **Connect** → **Wi-Fi adapter**.
3. Enter the adapter's IP (default `192.168.0.10`) and port
   (default `35000`), then tap **Connect via Wi-Fi**.

## Demo mode

- The **Demo** toggle lives only on the connection screen and is **off by
  default**.
- Turning it on disconnects any real adapter and feeds simulated values
  (same base values and sine-wave wobble as the web app's demo stream).
- While demo is on, an amber **DEMO — SIMULATED DATA, NOT LIVE FROM YOUR
  TRUCK** banner sits at the top of every screen, and the connection state
  reads `DEMO`.
- Demo mode is for showing the UI without a truck. It never presents
  simulated values as live data.

## Screens

- **Dashboard** — speed (0–120 MPH) and RPM (0–4,000) gauges, gear / TCC
  lock / slip, coolant, trans fluid, boost, EGT Bank 1, system health,
  60-second temperature trend.
- **Transmission** — Allison 1000 / TCM 7E2: TCM temp, TCC slip, line
  pressure, input/output shaft speed, gear selector, requested vs actual
  gear, shift state.
- **Diagnostics** — Mode 03 DTC scan (ECM 7E0 and TCM 7E2), I/M readiness
  monitors, Mode 04 clear codes (with the readiness-reset warning).
- **All data** — all 18 parameters with search and ECM/TCM filter,
  polling at ~4 Hz.

## PIDs (same as the web app)

Mode 01: `010C` RPM, `010D` speed, `0104` engine load, `0105` coolant,
`015E` boost, `015C` oil temp, `010F` intake air temp, `012F` DPF soot
load. Mode 22 (GM): `2221` fuel rail pressure, `2219` EGT bank 1,
`2234` DPF differential pressure, `2201` trans fluid, `2202` actual
gear, `2203` requested gear, `2204` TCC slip, `2240` input shaft speed,
`2250` output shaft speed, `2251` line pressure.

Two labels in the web app are non-standard J1979 mappings and are kept
verbatim so the numbers match the web app: `015E` is shown as **Boost
pressure** (J1979 says engine fuel rate) and `012F` as **DPF soot load**
(J1979 says fuel level). The formulas in `obd/Pids.kt` are the standard
J1979/Mode 22 decodes for those bytes, labelled as the web app labels
them. See the comments in `Pids.kt` for the exact math.

## Notes / known omissions

- The web app's Transmission page shows solenoid states (A on / B off /
  C on / TCC on) as **hardcoded values with no PID behind them**. This app
  omits them rather than inventing data.
- The web app's "pressure regulator 62%" shift-state value is likewise
  static with no PID; it is omitted here.
- Mode 22 PIDs are GM extended DIDs for the LMM/Allison; if a PID returns
  `NO DATA` on a given truck, the app shows a dash for that parameter and
  keeps polling the rest.

## Permissions

- `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN` — connect to / list adapters
  (Android 12+).
- `ACCESS_FINE_LOCATION` — Bluetooth discovery on older Android versions.
- `INTERNET`, `ACCESS_NETWORK_STATE` — Wi-Fi ELM327 adapters.
