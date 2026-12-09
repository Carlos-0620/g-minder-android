# G-Minder

An Android reminder app built with **Kotlin**, **Jetpack Compose** and **Material 3**. G-Minder connects everyday tasks with places, with a current prototype focused on reminder entry, navigation, Android intents and a theme that adapts to surrounding light.

## Current status

**Milestone 3 - in development.** Reminders now store place names, support several weekly repeat days and allow completed tasks to be deleted. Enabling reminder notifications also starts nearby monitoring, which continues while another app is visible or the phone is locked.

The local design preview adds a first-use welcome, a local display-name profile and a navigation drawer. This profile is not authentication: it has no password, identity verification, sync or security lock. Google sign-in remains planned for Milestone 3.

**Milestone 2 preparation — sensor reliability.** The light-sensor callback now safely ignores missing readings. The theme decision is isolated for automated checks covering invalid readings, threshold boundaries and fluctuating light levels. Foreground arrival checks also validate location age and reported accuracy.

**Settings** and **My profile** are available through the hamburger menu, alongside Home, My reminders and About G-Minder. Settings contains a compact automatic-theme switch with light/theme status, and a reminder-radius slider.

The adaptation control uses a full-width, labelled switch row with a minimum 48 dp height. Users can tap its label or switch, and accessibility services receive a single switch control. Status text distinguishes automatic mode being off, waiting for a reading, an unavailable sensor and unsupported hardware.

## Features

- Welcome and local-profile setup, followed by Home, My Reminders, Create Reminder, Choose Location, Pin on Map, Reminder Details, My profile, Settings and About.
- First launch shows a welcome screen and local profile setup. A saved profile opens Home on subsequent launches; its name can be edited through My profile.
- Home uses a centred greeting, six minimalist outline activity shortcuts without visible labels, active/completed count cards and one main New reminder button. Icon shortcuts fill the task title; all have accessibility descriptions.
- Reminder entry with required-field validation and optional notes.
- Active and Completed filters, with completion updates saved through Room.
- An explicit Android intent that opens reminder details and passes task information.
- An implicit Maps intent that displays a selected place in a compatible installed app.
- A live ambient-light reading and optional automatic light/dark theme.
- Optional current-location capture when choosing a reminder's place, with approximate/precise permission support, reported accuracy and Maps preview.
- An interactive map picker: pan, zoom, tap to drop or move a pin, then confirm its coordinates for the reminder.
- Sensor availability checks and foreground lifecycle handling.
- Saved appearance preferences and small UI-state restoration.
- A saved global reminder radius from 100 m to 1 km in 100 m steps (default 200 m). This range is used automatically by nearby monitoring when reminder notifications are enabled.

The app starts with an empty reminder list. Create reminders using place search, a map pin or captured current coordinates; preset sample locations and prefilled demonstration reminders have been removed. Saved reminders are stored locally using Room and SQLite.

## Local reminder database

Room stores each reminder's ID, title, notes, confirmed coordinates, completion status and creation time in the app-private `reminders.db` database. Both Details and arrival-alert completion actions update this database. Reactive queries refresh reminder lists, Home counts and eligible arrival targets after changes. Database reads and writes run asynchronously; save controls prevent repeated taps, and failures show a retryable error without discarding the form.

Saved reminders survive process termination and phone restarts. Settings and the local profile name continue to use SharedPreferences. Unsubmitted form drafts remain temporary. No account, cloud service or internet connection is needed for local storage; place search and online map tiles still need internet. Clearing app data or uninstalling can remove locally stored reminders.

Schema version 1 is exported under `app/schemas` for future migrations. Destructive migration fallback is not enabled. Earlier builds did not have permanent reminder storage to migrate. Monitoring starts off in a new process even though reminder records are restored; background alerts and cloud sync remain later work.

Verification on 25 November 2026: all 42 JVM tests passed, alongside three on-device Room tests covering file close/reopen, completion/reactivation, duplicate-ID protection, empty state and ordering. The normal handset flow also saved a grocery reminder with notes and a Tesco map location, retained it after force-stop/relaunch, and retained its completed status after a second force-stop/relaunch. A physical phone reboot and storage-failure recovery have not been tested.

## Place search

From **New reminder → Choose a location → Search places or pin on map**, enter a business name or address and tap **Search places**. Adding the town (for example, **Tesco Stillorgan Dublin**) helps distinguish branches. Select a result to centre the map and place a pin, adjust it by tapping if needed, then confirm **Use pinned location**. The reminder uses the confirmed coordinates for arrival checks.

Search uses [Photon](https://github.com/komoot/photon), based on OpenStreetMap data, with up to eight named results and their addresses. No result is automatically selected, including a single match. Results remain visible after choosing one, allowing branch comparison and another selection. The final map confirmation remains explicit. Only submitted search text is sent to the search provider. If Photon is unavailable, Android geocoding provides an alternative. Typing and phone coordinates are not sent to the search service. Mobile data or Wi-Fi is needed; no search API key or location permission is required.

HTTPS requests run on a background worker, with connection/read deadlines and a 15-second UI timeout. Cancellation and request identifiers prevent stale responses from replacing newer input. Up to twenty queries are cached for the life of the screen and uncached requests are spaced by at least 1.2 seconds. No-results and connection errors leave manual map selection available. The public Photon demo permits reasonable project usage but has no availability guarantee; a distributed production release should use a suitable hosted or private service. Coverage and ranking are not guaranteed, so users should inspect addresses and pins rather than assume the first result is correct.

Automated parser checks cover separate branches, named businesses at the same coordinate, address-only results, longitude/latitude ordering, invalid geometry, duplicates, result limits and malformed responses. Map script checks cover search centring, pin reuse, invalid coordinates and manual adjustment after search.

Handset verification on 25 November 2026 confirmed eight explicit choices for **Tesco Dublin**, retaining the list after selection and allowing another branch to be selected with a map pin preview. **Tesco Stillorgan** returned the Tesco and Tesco Off License entries on Old Dublin Road. These results depend on current provider coverage; a query can legitimately return one or no matches. Offline and timeout recovery have not yet been tested on the handset.

## Nearby reminders

Enable **Reminder notifications** in Settings or Nearby reminders. Android asks for location and notification permission as needed. The saved Settings radius is used immediately; there is no separate location-check switch.

A location foreground service keeps checking while another app is visible or the screen is locked. Its ongoing notification shows the current status and offers **Stop monitoring**. The app does not request unrestricted background location permission or restart itself at boot. After a phone restart or Android force-stop, reopen G-Minder to resume previously enabled monitoring.

An arrival requires a reading no older than 30 seconds, with distance plus reported accuracy inside the selected range. Alerts show the task and place name, open Details when tapped and offer **Mark completed**. A database claim prevents duplicate alerts across process restarts. Completing or reactivating a reminder resets that claim for its next cycle.

GPS updates use a 15-second minimum interval and stop when no active reminders remain. Listener cleanup occurs when monitoring stops. Weekly reminders reactivate at midnight on the next selected weekday; while monitoring is enabled, this is handled by the service as well as by the open app.

On 9 December 2026, a physical-phone check confirmed an arrival notification while MainActivity was stopped and completion from the notification, including saving the next repeat date. Database tests separately cover migration, deletion, recurrence and notification claims. Unit tests cover schedule dates, daylight saving, distance and accuracy handling. OEM battery restrictions may still delay or stop monitoring; the app does not promise operation after force-stop.

## Branding

G-Minder's vector mark combines a location pin with a checkmark. The orange mark is used on light backgrounds and a cream version on dark backgrounds. The welcome and Home screens share the same vector shape. Android launcher resources include a legacy icon, adaptive icon and monochrome layer for supported themed launchers.

Editable SVG files and the light/dark preview are in [`docs/branding`](docs/branding).

## Screenshots

These are Milestone 1 reference screenshots. The current local Home and menu design has since changed.

| My Reminders | Create Reminder | Choose Location | Reminder Details |
| --- | --- | --- | --- |
| <img src="docs/screenshots/my-reminders.png" width="200" alt="My Reminders showing task cards and status filters"> | <img src="docs/screenshots/create-reminder.png" width="200" alt="Create Reminder form with title, notes and location controls"> | <img src="docs/screenshots/choose-location.png" width="200" alt="Choose Location screen showing four sample places"> | <img src="docs/screenshots/reminder-details.png" width="200" alt="Reminder Details with Maps and completion actions"> |

## Adaptive theme

The ambient-light sensor reports illuminance in lux. With **Adapt to surrounding light** enabled:

- Below **30 lux**, G-Minder selects its dark theme.
- Above **80 lux**, it selects its light theme.
- Between those thresholds, it retains the previous theme to reduce flickering.

Turning adaptation off selects the light theme. This changes the app's colour palette, rather than the phone's brightness setting. Devices without a light sensor can still use the reminder screens.

## Current-location capture

From **New reminder → Choose a location**, tap **Use my current location**. Android asks for foreground location permission only when needed; approximate access is supported. A request stops after the first valid reading, after 20 seconds, when cancelled, when leaving the selection screen, or when the app leaves the foreground. Readings older than 30 seconds are ignored.

Enter a place name, then tap **Use this location** to return directly to the reminder title and notes. A missing name shows an inline validation error. Coordinates are saved to Room when the reminder is saved. Opening Maps sends the selected place to the chosen maps app. No background location permission, API key or account is required.

Physical-device checks still needed for this increment: allow precise access, allow approximate access, deny access, disable phone location services, cancel a request, leave the screen during capture, and save/reopen a reminder with captured coordinates. The new local tests cover coordinate ranges, freshness, accuracy handling and locale-independent Maps formatting; they do not simulate a GPS fix or permission dialogs.

## Map pin selection

Open **Choose a location → Pin a location on map**. Move or zoom the map, tap the desired place, enter its name and press **Use this location** to return directly to the reminder form. Back cancels the map choice without replacing the previously selected place. A previous coordinate selection or captured location centres the map; otherwise it starts in Dublin. The initial centre is not automatically selected.

Map selection does not request GPS permission. Map imagery needs internet. The app bundles Leaflet 1.9.4 locally (BSD licence in `app/src/main/assets/map/LEAFLET-LICENSE.txt`) and uses OpenStreetMap's standard tiles with visible attribution, an identifying app User-Agent and normal WebView caching. It does not prefetch or download offline map areas. Tile requests reveal the viewed map area to the tile provider. See [Leaflet](https://leafletjs.com/examples-v1/quick-start/) and the [OpenStreetMap tile usage policy](https://operations.osmfoundation.org/policies/tiles/).

The map WebView only loads bundled map resources and HTTPS tile images, blocks external navigation inside the view, and validates coordinates received from its JavaScript bridge. The map is destroyed when leaving its screen. Explicit viewport sizing fixes a zero-height map observed in Android's scrolling layout. Map rendering and tap-to-pin coordinates have been checked on the Samsung phone. Offline behaviour and rotation restoration still need handset checks. Background alerts remain planned.

`node tools/test-map-picker.cjs` checks the picker script's map-event/Android-bridge contract using a small Leaflet test double. It covers initial selection, moving a single pin, longitude wrapping, tile feedback and selection restoration; it does not render tiles or test WebView itself.

An isolated browser render of the bundled page also loaded real tiles and checked that two map-selection events produced one moved pin and the expected coordinates. This does not replace the pending Android WebView handset tests.

## Technology and structure

The [Milestone 1 design document](docs/g-minder%20Milestone%201.pdf) explains the scope, screen designs, navigation and implementation choices.

- Kotlin and Jetpack Compose
- Material 3 interface components
- Android activity-result APIs and explicit/implicit intents
- Android SensorManager and SensorEventListener
- SharedPreferences for appearance settings
- Gradle wrapper and version catalogue

```text
app/src/main/
  AndroidManifest.xml
  java/com/griffith/gminder/
    MainActivity.kt          Launcher and screen navigation
    data/local/              Room entity, DAO and database
    location/                GPS capture, arrival rules, range and search results
    navigation/              External Maps intent helper
    notifications/           Background location service, channels and actions
    reminders/               Weekly schedule rules
    profile/                 Local display-name validation
    sensors/                 Light readings, lifecycle and theme decisions
    ui/
      components/            Shared Page, icons, cards and navigation drawer
      home/                  Home screen and activity shortcuts
      location/              Map picker, place search and Nearby screen
      profile/               Welcome and profile forms
      reminders/             Details activity and reminder state
      settings/              Theme and reminder-range controls
      theme/                 Colour schemes and typography
  assets/map/                 Bundled Leaflet, picker page and third-party licence
```


Home, My Reminders, creation, location and settings use state-based navigation within MainActivity. Both the on-screen Back button and Android Back return from location selection to the form, from the form to the reminders list, and from the reminders list to Home. ReminderDetailsActivity is a separate Android activity. Both activities inherit the shared light-sensor behaviour.

## Run locally

1. Clone this repository and open its root folder in Android Studio.
2. Install the SDK requested by the project and allow Gradle sync to finish.
3. Select the `app` configuration and an Android device or emulator with **API 24 or later**.
4. Run the app and complete the first-use local profile. A physical device with an ambient-light sensor is useful for testing the adaptive theme.

The project currently compiles and targets API 37. Android Studio's bundled JDK was used for development. Machine-specific SDK paths are excluded from version control.

If a synced folder such as OneDrive locks generated build files on Windows, add `gminder.buildRoot=C\:/Users/YOUR_USER/AppData/Local/G-Minder/build` to the untracked `local.properties` file, then sync Gradle. This relocates generated output only. Without this optional property, Gradle uses its usual project build folders.

An optional command-line build, with a suitable JDK and Android SDK configured:

```powershell
.\gradlew.bat :app:assembleDebug
```

The debug APK is generated under `app/build/outputs/apk/debug/`.

## Validation

The local welcome/Home preview has been rendered on the Samsung phone. Empty profile names are blocked, creating the local Carlos profile opens Home, and all six icon shortcuts expose meaningful accessibility descriptions without visible labels. Each shortcut was checked against its suggested reminder title. Drawer routes to Settings, My profile, My reminders and About work; profile saving and introduction preview were checked, and restarting the app restored the profile directly to Home.

The Settings radius is saved to SharedPreferences when the slider gesture finishes and restored on the next app launch. Unit tests check the supported values, rounding and invalid saved values. The radius describes distance from the selected point, not a circle's circumference. It controls the distance used by reminder notifications; enabling notifications also starts the location service.

On the Samsung phone, changing the slider to 700 m and restarting the app restored 700 m correctly. It was then returned to the 200 m default.

Milestone 1 feedback informed the current layout: sensor controls moved into Settings, duplicate introduction text removed from My Reminders, body text standardised to 16 sp with 14 sp supporting text, and colour schemes/theme extracted into separate files. Text remains scalable through Android's font setting. New milestone documentation should prioritise behaviour, navigation and testing over extended colour-choice explanations; the next demo can show only the app screen.

The project has been built and run on a physical Samsung Android phone. Manual checks confirmed reminder creation, Maps opening and completion updates. The personalised place list and screen navigation have also been checked on the device. Local unit tests cover the light-to-theme decisions, including invalid readings and hysteresis. These tests do not replace physical sensor and lifecycle checks.

Run the local tests with `./gradlew :app:testDebugUnitTest` (or `.\gradlew.bat :app:testDebugUnitTest` on Windows).

## Planned development

- Further battery optimisation and broader device testing
- Optional fingerprint or device-unlock protection
- Google sign-in and account synchronisation (Milestone 3)
- Broader accessibility, lifecycle and device testing

These items describe future work and are not presented as current features.

## Project context

Developed as a staged Mobile Development project at Griffith College Dublin. This repository preserves the implementation history and will evolve alongside later milestones.

**Project author:** Carlos David Urra Cabello
