# Duramax Command

Native Android OBD-II diagnostic scanner and live vehicle monitor for **2006–2010 GM 6.6L LMM Duramax** diesel trucks and the **Allison 1000** 6-speed automatic transmission, built with Kotlin, Jetpack Compose, and Material 3.

## Features

- **Dashboard**: Real-time Vehicle Speed (0–120 MPH) and Engine Speed (0–4,000 RPM) arc gauges, active gear badge, torque converter clutch (TCC) lock & slip status, engine load bar, live Coolant / Trans Fluid / Boost / EGT Bank 1 metric cards, powertrain system health, and a 60-second dual temperature trend chart.
- **Transmission (Allison 1000 · TCM 7E2)**: P/R/N/D range indicator and gear badge, TCM fluid temperature, TCC slip speed, line pressure, input/output shaft speeds, and requested vs. actual shift state.
- **Diagnostics**: Mode 03 DTC scan across ECM (`7E0`) and TCM (`7E2`), diesel-aware Mode 01 PID 01 I/M readiness monitors (including DPF, EGR, Boost, NOx/SCR, NMHC, and Exhaust Gas sensors), and Mode 04 DTC clearing with confirmation.
- **All Data**: Live searchable stream of all 18 Mode 01 and GM Mode 22 parameters with ECM/TCM module filtering.
- **Real ELM327 Connectivity & Demo Mode**: Supports paired Classic Bluetooth SPP adapters and Wi-Fi TCP ELM327 adapters (default `192.168.0.10:35000`) with full AT initialization (`ATZ`, `ATE0`, `ATL0`, `ATS0`, `ATH0`, `ATSP0`/`ATSP6`, `0100` probe). Includes an explicitly badged Demo mode for exploring the UI without a physical truck/adapter.
