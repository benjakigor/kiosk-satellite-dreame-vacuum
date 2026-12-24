# Dreame Vacuum Card for Kiosk Satellite

A native dashboard card for [Kiosk Satellite](https://github.com/jxlarrea/kiosk-satellite) that follows the Dreame app,
for robots run by the [Tasshack `dreame_vacuum`](https://github.com/Tasshack/dreame-vacuum) Home Assistant integration.
Needs Kiosk Satellite 2026.12.29 or newer.

## What it does

- **Map** on the left: the live picture of the integration's map camera (robot, charger, rooms, walls, path). Tap a room on the map to select it. The round button in the corner turns the map by 90 degrees, as the Dreame app's map rotation does.
- **Controls** on the right: one Start / Pause / Resume button, Dock, Locate, cleaning mode (Sweep / Mop / Sweep & Mop), suction power, water volume, cleaning times (x1, x2, x3).
- **Floors and rooms**: switch the saved map, tap rooms to select several, then press **Start**: it cleans the selected rooms, or the whole map when none is selected, as many times as **Cleaning times** says. The button reads **Start all rooms** or **Start N selected**; a small **Clear** button next to the room hint drops the selection. The selection is kept by the plugin itself: no Home Assistant helper is needed. The card shows the Dreame camera picture and lays the room selection over it, as the Home Assistant map cards do. The floor switch sits in its top-left corner. The map shows while the vacuum works; when idle the room list takes its place and a Map button brings the map back for selecting on it. While it cleans, only Pause and Dock (Stop) react; room and floor selection and the settings are hidden. Map height only shows while the vacuum cleans, so set it during a cleaning.
- **Map and zones** and **No-go zones** buttons above the floor chips open two full-screen map views (see below).
- **Popup** (tap the header, no map): consumables (long press to reset), carpet, obstacle avoidance, tight mopping, resume cleaning, customized cleaning, cleaning sequence, multi-floor map, Do not disturb, child lock, voice volume, totals.


## Card settings

| Setting | Default | Meaning |
| --- | --- | --- |
| Vacuum | `vacuum.l10s_pro` | The vacuum entity |
| Label | entity name | Optional title |
| Entity prefix | `l10s_pro` | Object id used to find `select.<prefix>_cleaning_mode`, `switch.<prefix>_carpet_boost`, `camera.<prefix>_map`, ... |
| Show map / Map height | on / 300 | Map block |

## Selecting rooms on the map

The plugin works out where each room sits in the map picture from the map camera's calibration points and room boxes.
It downloads the picture once per map, finds the floor pixels and gives each to a room whose box holds it, preferring the room whose colour, sampled around its label, is closest and, for rooms drawn alike, the one whose box it sits most centrally in, so the touch areas follow the rooms' real shapes. If the picture cannot be
decoded, the rooms' boxes are used instead.
It uses the Home Assistant address Kiosk Satellite is already set up with. The plugin's **Home Assistant URL** setting only
overrides it, for example with an address that reaches the picture faster. If the picture cannot be read, the card says why
on the map and the room buttons keep working.
Rooms are drawn as boxes, so rooms that overlap are told apart by drawing the smaller one on top.

## Installation

### Community Plugins (Recommended)

Dreame Vacuum Card is listed in [Community Plugins](https://kiosksatellite.com/plugins/). Use the button below to open it in your Kiosk Satellite and install it.

[![Install in Kiosk Satellite](https://kiosksatellite.com/img/badges/plugin-add.svg)](https://kiosksatellite.com/redirect/plugin/?repository=benjakigor/kiosk-satellite-dreame-vacuum)

Or search for `Dreame Vacuum Card` in **Settings > Plugin Manager > Browse plugins** in Kiosk Satellite.

### Manual

1. Open **Settings > Plugin Manager** in Kiosk Satellite and turn on **Enable Plugins**.
2. Choose **Add plugin**, paste `https://github.com/benjakigor/kiosk-satellite-dreame-vacuum` and choose **Preview**.
3. Review the plugin and choose **Trust and install**.
4. Add the card: **Add card > Dreame Vacuum**.

Requires the [Dreame Vacuum](https://github.com/Tasshack/dreame-vacuum) Home Assistant integration (HACS) and Kiosk Satellite 2026.12.29 or later.

_This is an unofficial plugin. It is not affiliated with Dreame or Tasshack._

## Security

- The plugin never receives Home Assistant credentials. It acts through Kiosk Satellite's own connection.
- It makes these Home Assistant calls: `dreame_vacuum.vacuum_clean_segment`, `dreame_vacuum.vacuum_clean_zone`, `dreame_vacuum.vacuum_set_restricted_zone`, `vacuum.start`, the vacuum's pause, return and locate services and the selects for mode, suction and water, on the vacuum entity the card names, after checking that the entity is a `vacuum.*` id, the map name is short and plain and the room ids are numbers.
- It reads the vacuum's attributes, the map camera's attributes (also its walls and zones, through a Home Assistant template subscription) and the three cleaning selects, and makes one network request of its own: the map camera's picture, fetched from your Home Assistant address (never redirected, only a `/api/camera_proxy/camera.*` path, at most 6 MB) when the map changes. Nothing is sent anywhere else.
- Declared capabilities: `dashboard.card`, `host.read`, `ha`, `view`.
- The repository holds no addresses, tokens or credentials. Releases are built and attached by GitHub Actions only.

## Development

```
python3 tools/test.py                 # checks manifest, templates and, with an Android SDK, compiles and tests the Java
python3 tools/build.py --android-platform 35    # builds dist/dreame-vacuum-<version>.zip
```

`tools/gen.py` regenerates the card templates and the manifest: `python3 tools/gen.py .`

## Release

Publish a GitHub release tagged `vX.Y.Z`. The workflow tests, builds and attaches the ZIP, its SHA-256 and the manifest.

## About this project

This plugin was built with the help of [Claude](https://claude.ai) (Anthropic's AI assistant), working with the repository owner:
Claude researched the Dreame app, the Home Assistant integration and the Kiosk Satellite plugin SDK, and wrote the card templates, the Java plugin and the tests.
The owner directed the design and tests it on a real kiosk. Treat it as community software: read the code before you install it.

## Map and zones view

The **Map and zones** button opens a full-screen view (needs Kiosk Satellite 2026.12.29 or later). It draws the camera picture, the robot (red ring) and the charger (green ring).

- **Select: Rooms** taps rooms to clean, as on the card.
- **Select: Zone** shows one rectangle: drag it or its corners over the area and press **Clean zone** (`dreame_vacuum.vacuum_clean_zone`). The number of passes can be changed.
- **Mode / Suction / Water** pills switch to the next option on every tap.

## No-go zones view

The **No-go zones** button opens a second view for the map's restricted areas, also those drawn in the Dreame app. The **Tool** button cycles **No-go zone**, **No-mop zone**, **Wall** and **Remove**. Add the drawn rectangle or line with the big button; in Remove, tap an item and press **Delete selected**, or **Delete all** (tap twice). The plugin calls `dreame_vacuum.vacuum_set_restricted_zone`, which replaces the whole set, so it always sends back what the map already holds and writes nothing when it cannot read all of it.

## Feedback

Version 1.0 is the first stable release. If something does not work on your robot, please [open an issue](https://github.com/benjakigor/kiosk-satellite-dreame-vacuum/issues). If the plugin is useful to you, a star on the repository is very welcome.
