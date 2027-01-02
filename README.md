# Tbilisi Arrivals

Real-time Tbilisi bus arrivals for Android, laid out like a station departure board. It also tells you **when to leave** so you spend less time waiting at the stop.

<p>
  <img src="docs/screenshots/nearby.png" width="240" alt="Nearby stops with live arrivals">
  <img src="docs/screenshots/favorites.png" width="240" alt="Favorite stops">
  <img src="docs/screenshots/go.png" width="240" alt="GO countdown: leave now for bus 345">
</p>

## Features

- **Nearby stops.** The closest stops to you, each showing live arrivals (`DUE`, `N MIN`).
- **Favorites.** Star a stop, choose which bus routes it shows, and rename it (for example "HOME").
- **Home-screen widget.** Shows your three nearest favorites one at a time, with `» NEXT` to switch between them and `⟳ REFRESH` to update. The widget redraws only from data a background worker already fetched; it never makes network calls itself.
- **Trips with automatic alerts.**
  - Set up a commute, for example `HOME → WORK, MON–FRI 08:00–08:45`.
  - During that window the app plans the trip itself, using TTC's own journey planner: it compares stops, buses, the metro and transfers.
  - It uses your real walking time to the first stop.
  - You get an alert 5 minutes before you need to leave, then another at leave time. Nothing to tap.
  - During the window it follows the bus itself. If the leave time moves by 3 minutes or more while you're still at home, you get another alert. If you don't leave, it offers the next bus.
- **Accuracy score.** The app watches buses reach your stop and scores the live times against what really happened: one overall percentage, plus each route's score, its usual lateness, and how many buses never came. It is measured on your phone during trips, `GO` and the live tracker.
- **A second check on every live time.** When a bus's position says it is further off than TTC's minutes claim, both show (`~10 MIN (TTC 3)`) and your leave time follows the position.
- **Automatic walk timing.** Geofences notice when you leave home and when you reach a stop, and record how long that walk took. This needs location set to "Allow all the time".
- **When to leave from a stop.**
  - Save the places you leave from, such as Home and Work.
  - When you're at one, each nearby favorite on the widget shows a line like `LEAVE 08:12 · 12`.
  - Tap `▶ GO` for a live countdown, shown both as a notification and in the app.
  - Tap `START WALK` at your door and `ARRIVED` at the stop. The app learns your real walking time from your last ten walks.
- **Themes.** Amber, green, ice, red, or your wallpaper's accent colours (Material You). The app and the widget always use the same theme.

## How trip alerts work

1. **First check.** An exact alarm fires 15 minutes before the trip's window opens. The app asks the TTC planner for itineraries leaving no earlier than the window start.
2. **Choosing.** The best itinerary is the one that arrives earliest. If two arrive at the same time, the one that lets you leave later wins.
3. **Leave time.** The first ride's departure, minus your walk to that stop, minus a margin: 1 minute at first, then the route's own once ten of its buses have been seen arriving, set to catch 9 of 10. Your walk is the median of your timed walks if you have any, otherwise the planner's estimate.
4. **Checks before you leave.** Each check replans with fresh data and sets the next alarm itself. You get a quiet `LEAVE 08:12` first, then a heads-up `LEAVE IN 5 MIN` 5 minutes before, then `LEAVE NOW`.
5. **Following the bus.** When the trip starts with a bus, the app checks that bus every 30 seconds during the window, with an ongoing notification, and alerts you again if the time moves by 3 minutes or more.
6. **Already left.** If a geofence saw you leave during the window, the alerts stop. If it can see that you haven't, the next bus is offered. Both need location set to "Allow all the time".

A real alert from testing:

```
LEAVE NOW · M1 → M2
HOME → WORK · BOARD M/S LIBERTY SQUARE 12:53 SCHED · ARRIVE 13:20 · WALK 5 MIN TIMED
```

Without the "Alarms & reminders" permission Android may deliver alerts minutes late. The app asks for it in settings.

## How the leave time works for a single stop

1. **Walk time.** At first the app estimates it: straight-line distance × 1.3 at walking pace. Once you've timed a walk, it uses the median of your last 10 timed walks for that place and stop. Timings under 30 s or over 30 min are thrown away.
2. **Target bus.** The first arrival due no sooner than your walk time plus the margin described above.
3. **Leave time.** That bus's arrival time, minus your walk, minus the margin. The bus after it is shown as a fallback.
4. **Display.** The widget shows a clock time (`LEAVE 08:12`), because it redraws only every 15–60 minutes and a countdown would go stale. A live countdown runs only when you start one with `▶ GO`. It refreshes every 30 s and stops after 20 minutes. After `ARRIVED` it stays on until your bus comes, which is how the app learns how accurate the times are.

<p>
  <img src="docs/screenshots/notification.png" width="520" alt="Ongoing notification: LEAVE NOW · 345">
</p>

<p>
  <img src="docs/screenshots/settings.png" width="240" alt="Settings with places and a HOME → WORK trip">
  <img src="docs/screenshots/route-picker.png" width="240" alt="Choosing routes for a favorite">
</p>

## Build

Requires Android Studio with AGP 9.3 (Kotlin built in) and JDK 17+. The app supports Android 8.0 (API 26) and up.

```bash
./gradlew assembleDebug        # build
./gradlew installDebug         # install on a connected device or emulator
./gradlew test                 # unit tests
./gradlew lint
```

## Architecture

- **`:app`**
  - Compose UI, structured as one state object per screen.
  - A Glance widget, with a WorkManager worker that refreshes its data.
  - Preferences DataStore for storage.
  - Ktor + OkHttp for networking.
  - A hand-written service locator (`Graph`) instead of a DI framework.
- **`:map`**: a self-contained OpenStreetMap (osmdroid) component that knows nothing about buses.

[`CLAUDE.md`](CLAUDE.md) explains the design decisions in detail.

## Data

Arrival data comes from the unofficial gateway behind [transit.ttc.com.ge](https://transit.ttc.com.ge), using the public key that site ships with. The key can change without notice. Everything you save (favorites, places, walk times and bus accuracy) stays on your phone. The app has no backend and no analytics.

Map data © OpenStreetMap contributors; basemap © CARTO.
