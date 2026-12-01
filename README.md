# LMM Duramax OBD Scanner

A free OBD2 scanner for **2006–2010 GM 6.6L LMM Duramax** diesel trucks
(built around a 2008 Chevrolet Silverado 2500HD): live engine and Allison
transmission data, DPF and boost monitoring, and diagnostic trouble code
read/clear — in the browser and as a native Android app.

## Two parts

| Part | What it is |
|---|---|
| **Web app** | React 19 + Vite + Tailwind (built with Figma Make). Runs in any browser with no install. |
| **Android app — "Duramax Command"** | Native Kotlin + Jetpack Compose app. Connects to a real ELM327 adapter over Bluetooth or WiFi. |

## Download the Android app (free)

**[duramax-command-v1.0.0-debug.apk](android/releases/duramax-command-v1.0.0-debug.apk)** — 22.81 MiB

- SHA-256: `af54b2a7596adefa58ceb1d8ed56ce312ce68abebe671a5802d1c487ac6cb71d`
- Debug build, not a Play Store release. Sideload it: allow "Install unknown
  apps" for your browser/file manager, then open the APK.
- Requires Android 8.0 (API 26) or newer and an ELM327 adapter (see below).

## Features

- **18 live PIDs** — RPM, speed, coolant temp, fuel rail pressure, boost
  (Mode 01 PID 5E), DPF soot mass (Mode 01 PID 2F), exhaust gas temps, gear,
  TCC slip, input/output shaft speeds, line pressure, and more, with the same
  labels, units, and ranges in the web app and the Android app
- **GM Mode 22 data** — 10 manufacturer-specific DIDs for Duramax/Allison
  detail the generic PIDs don't cover
- **Readiness monitors** — Mode 01 PID 01 decode (diesel-aware; DPF monitor
  handled correctly)
- **DTC read / clear** — Mode 03 read, Mode 04 clear, including per-module
  codes (e.g. transmission via ATSH7E2)
- **Real ELM327 connection** — Bluetooth Classic SPP or WiFi TCP (default
  `192.168.0.10:35000`); full init sequence (ATZ, ATE0, ATL0, ATS0, ATH0,
  ATSP0 with ATSP6 fallback) and an `0100` probe before polling
- **Demo mode** — clearly badged DEMO on every screen, off by default;
  turning it on disconnects any real adapter. Simulated values are never
  presented as live data.

## Connect an adapter

1. Plug an ELM327 adapter into the truck's OBD2 port (under the dash).
2. **Bluetooth:** pair the adapter in Android settings, then pick it in the
   app's Connection screen. The app needs Bluetooth + location permission
   (Android requires location permission for Bluetooth scanning).
3. **WiFi:** connect the phone to the adapter's WiFi network, then enter the
   adapter's IP and port in the app (default `192.168.0.10:35000`).
4. Pick a tab — Dashboard, Transmission, Diagnostics, or All Data — and it
   starts polling.

## Live web app

The web version runs at **https://flitrx.github.io/lobdrmx/** (GitHub Pages
deployment in progress — the link goes live once Pages is enabled for this
repo). Same 18 PIDs, same layout, demo feed included for exploring without an
adapter.

## Build it yourself

### Web app

```sh
npm install
npm run dev      # local preview
npm run build    # production build in dist/
```

### Android app

```sh
cd android
./gradlew assembleDebug   # APK lands in app/build/outputs/apk/debug/
```

Needs JDK 17 and Android SDK 34 (build-tools 34.0.0). The Gradle wrapper is
included.

## Honest limits

- **No live-adapter test yet.** The app's real Bluetooth/WiFi ELM327 path,
  the PID math (35/35 checks against known raw values), and the APK itself
  (package, permissions, signature, contents) have all been verified — but no
  on-truck connection to a real adapter has been run yet. That test needs a
  phone, an adapter, and an LMM truck.
- The APK is a **debug build**, not a signed Play Store release.
- The emulator is not supported: the app is built for a physical phone +
  physical adapter (or demo mode).
- GM Mode 22 DIDs and the non-standard `015E` (boost) / `012F` (soot)
  mappings are specific to this generation of Duramax/Allison; other trucks
  may report different data for those PIDs.

## Files

- `index.html`, `src/`, `package.json`, `vite.config.ts` — the web app
- `android/` — the native Android app (Gradle project, Kotlin + Compose)
- `android/releases/duramax-command-v1.0.0-debug.apk` — the built APK
- `android/README.md` — Android build notes
