# TripperWipper

**TripperWipper** is an Android motorcycle cockpit and companion app designed for riders. It offers two release editions:

1. **`standalone` Edition (`TripperWipper-vX.Y.Z-standalone.apk`):**
   - **100% Clean Manifest & Zero Play Protect Friction:** Free of sensitive notification listener and Bluetooth permissions. Installs seamlessly without sideloading fraud warnings.
   - **In-App Turn-by-Turn Navigation:** Built-in free OpenStreetMap / OSRM routing engine with live turn arrows, distances, and road names directly rendered onto the app's virtual motorcycle dial.
   - **GPS Ride & Speed Logger:** Records your route, speed brackets (`< 20`, `20–50`, `50–80`, `> 80 km/h`), elevation, and exports `.gpx` files.
   - **Fuel & Mileage Tracker:** Calculates and tracks real-world `km/L` efficiency with color-coded economy indicators and CSV exports.

2. **`full` Edition (`TripperWipper-vX.Y.Z-full-tripperpod.apk`):**
   - **Royal Enfield Tripper Pod (`RE_DISP`) Companion:** Bridges live turn-by-turn directions from **Google Maps** to the motorcycle's physical BLE navigation pod (Hunter 350, Meteor 350, Classic 350, Himalayan, Guerrilla 450).
   - Requires Android's Notification Access (`NotificationListenerService`) to mirror navigation notifications to the handlebar pod.

---

## Features

- **In-App Turn-by-Turn Routing (Standalone Edition):**
  - Integrated OpenStreetMap / OSRM routing engine.
  - Generates turn cues, distance countdowns, and displays them on the interactive virtual Tripper Pod cockpit dial.
- **Google Maps to Tripper Pod Mirroring (Full Edition):**
  - Automatically reads active turn-by-turn directions, distance to next turn, and ETA from the Google Maps app and broadcasts them over BLE to your bike's Tripper Pod.
  - Supports first-time 6-digit PIN pairing and background auto-reconnect when ignition turns ON.
  - Customizes the pod's idle screen (**Native Clock** or **GPS Compass**), bottom display (**ETA**, **Time Remaining**, or **Total Distance**), **Left-Hand / Right-Hand** roundabout direction, **12h / 24h** clock format, and **Day / Night** backlight mode.
- **Ride & Speed Tracker (Both Editions):**
  - Automatically records your route and speed when connected to the bike (or manually anytime using **Start GPS Ride**).
  - View completed rides on an interactive map color-coded by speed brackets (`< 20`, `20–50`, `50–80`, and `> 80 km/h`) with moving time, average speed, and top speed.
  - Export any ride as a **`.gpx`** file.
- **Fuel & Mileage Tracker (`km/L`) (Both Editions):**
  - Log your starting odometer & refuel once as a baseline, then log every refuel (odometer, litres, and price/L) to automatically calculate total cost and **`km/L` mileage**.
  - Highlights each refuel in **Green** (above your average mileage) or **Red** (below your average mileage) and lets you export your full fuel log to **CSV**.
- **Virtual Tripper Cockpit (Both Editions):**
  - Interactive virtual motorcycle dial display to preview live navigation cues and telemetry.

---

## Installation & Setup

Download the appropriate APK from the [**Releases**](../../releases) page:

### Option A: Standalone Edition (`TripperWipper-vX.Y.Z-standalone.apk`) — Recommended for General Use & Testing
1. Download and install the APK directly onto your Android device.
2. Because it does not request any sensitive notification listener permissions, Android and Google Play Protect install it without security prompts.
3. Open **TripperWipper**, grant standard Location permissions, and enter your destination to navigate on the virtual cockpit.

### Option B: Full Tripper Pod Edition (`TripperWipper-vX.Y.Z-full-tripperpod.apk`) — For Royal Enfield Tripper Pod Hardware
1. Download and install the APK.
   - **Note on Play Protect:** In India on Android 14+, Google's fraud scanner flags sideloaded APKs requesting `NotificationListenerService` as sensitive.
   - If Play Protect warns you, allow the installation or temporarily toggle Play Protect off during install, then re-enable.
   - Go to **Phone Settings → Apps → TripperWipper → ⋮ (top right) → Allow restricted settings** to grant Notification Access.
2. Open **TripperWipper → Settings** and complete the quick setup buttons:
   1. **BLE & Location Permissions:** Grant Bluetooth scan/connect and location access.
   2. **Companion Device (`RE_DISP`):** Turn motorcycle ignition **ON** and associate your Tripper Pod.
   3. **Google Maps Notification Access:** Enable access for *TripperWipper Maps Bridge*.
   4. **Battery Optimization:** Exempt app so the background service keeps the pod updated.
3. Start navigation in **Google Maps**—directions will stream to your bike's Tripper Pod.
