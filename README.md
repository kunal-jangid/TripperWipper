# TripperWipper

**TripperWipper** is an Android companion app for motorcycles equipped with the **Royal Enfield Tripper Pod (`RE_DISP`)** Bluetooth display (Hunter 350, Meteor 350, Classic 350, Himalayan, Guerrilla 450).

It sends live turn-by-turn directions from **Google Maps** directly to your bike's Tripper Pod, records your rides with speed-coded maps, and tracks your fuel mileage (`km/L`).

---

## Features

- **Google Maps to Tripper Pod Navigation:**
  - Automatically reads active turn-by-turn directions, distance to next turn, and ETA from the standard Google Maps app and displays them on your bike's Tripper Pod.
  - Supports first-time 6-digit PIN pairing and automatic background reconnection when you turn on the ignition.
  - Customize the pod's idle screen (**Native Clock** or **GPS Compass**), bottom display (**ETA**, **Time Remaining**, or **Total Distance**), **Left-Hand / Right-Hand** roundabout direction, **12h / 24h** clock format, and **Day / Night** backlight mode.
- **Ride & Speed Tracker:**
  - Automatically records your route and speed when connected to the bike (or manually anytime using **Start GPS Ride**).
  - View completed rides on an interactive map color-coded by speed brackets (`< 20`, `20–50`, `50–80`, and `> 80 km/h`) with moving time, average speed, and top speed.
  - Export any ride as a **`.gpx`** file.
- **Fuel & Mileage Tracker (`km/L`):**
  - Log your starting odometer & refuel once as a baseline, then log every refuel (odometer, litres, and price/L) to automatically calculate total cost and **`km/L` mileage**.
  - Highlights each refuel in **Green** (above your average mileage) or **Red** (below your average mileage) and lets you export your full fuel log to **CSV**.
- **Desk Simulator:**
  - Preview a virtual Tripper Pod inside the app to test Google Maps directions and display settings without being next to your motorcycle.

---

## Installation & Setup

1. Download and install the latest **`TripperWipper-vX.Y.Z.apk`** from the [**Releases**](../../releases) page.
   - *Note for Android 14+ / Samsung One UI:* Because the app is distributed directly via GitHub rather than the Play Store and uses `NotificationListenerService` to read Google Maps directions, tap **More details → Install anyway** if Play Protect prompts you. On Android 13+, open **Settings → Apps → TripperWipper → ⋮ (top-right menu) → Allow restricted settings** so Android lets you toggle Notification Access on.
2. Open **TripperWipper → Settings** and complete the 4 quick setup buttons:
   1. **BLE & Location Permissions:** Tap **Grant** to allow Bluetooth and GPS access.
   2. **Companion Device (`RE_DISP`):** Turn your motorcycle ignition **ON** and tap **Associate** within 30 seconds. Enter the 6-digit PIN shown on your Tripper Pod once to save it.
   3. **Google Maps Notification Access:** Tap **Enable** and turn on access for *TripperWipper Maps Bridge*.
   4. **Unrestricted Battery:** Tap **Exempt** so your phone keeps the Tripper Pod connection alive while your screen is off in your pocket.
3. Start any navigation route in **Google Maps**—directions will automatically appear on your Tripper Pod.
