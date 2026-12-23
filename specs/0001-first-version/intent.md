# 0001 First version: intent

## Why

HC wants to know, at a glance and without opening anything, whether
Gitomat (gm) is busy and whether something is waiting for HC. Today that
means opening the dashboard. A lamp on the Android home screen answers
both questions with one look.

## What the first version does

- One 1x1 Android home-screen widget: a solid dark rounded-square tile
  with a round lamp in the middle and the cream Gitomat "G" on the lamp.
- The lamp is **green** when at least one gm run is working in any
  project, **red** when nothing is running, and **grey** when gmlamp
  cannot get or understand gm's status.
- An **orange ring** around the lamp means a run needs HC's attention.
  No ring otherwise, and never a ring on a grey lamp.
- No words on the widget. Only the tile, the lamp, the G, and the ring
  when needed.
- Tapping the widget opens the Gitomat dashboard in the browser.
- The status comes from gm's `status.json` over HC's tailnet. gmlamp only
  reads it.

## What it does not do

Everything listed under "Permanent non-goals" in `VISION.md`. In
particular: no notifications, no run lists, no commands to gm, no
accounts, no analytics. Also no third-party libraries (`AGENTS.md`) and
no Gradle (agreed with HC for this spec).

## Done when

- `./test.sh` passes on a machine with only a JDK.
- `./build.sh` produces a debug-signed APK on a machine with a JDK, the
  Android SDK command-line tools, and `zip`.
- HC can sideload the APK, add the widget, and see the lamp match the
  dashboard, with the tap opening the dashboard.

The details are in `spec.md`. The order of work is in `plan.md`.
