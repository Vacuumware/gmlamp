# 0003 Status lamp colors: intent

## Why

The lamp used red for "nothing is running". Red reads as "broken", so an
idle factory looked like a broken one, and a real gm error had no colour
of its own. gm now reports errors separately in `overall.error` (gitomat
spec `0007-status-lamp-colors`). HC finalized gmlamp's palette on
26 Dec 2026, so the lamp can tell idle, running, and broken apart at a
glance.

HC also said that an unreachable gm means "flying blindly". That alert
should come quickly, not after 15 minutes.

And on Samsung One UI the left notification icon is always the
launcher icon, so a notification cannot show the lamp's state there.
A state-coloured lamp on the right side of each notification can.

## What changes

- **Lamp colours.** Blue `#2c63e6` idle, green `#2fbf5a` running, red
  `#d94040` error, grey `#7a828c` unreachable or unreadable. Red
  outranks green, and green outranks blue.
- **Ring.** The orange ring (`#f08a24`) still means "needs attention".
  It goes with any colour except grey. The gap between lamp and ring
  stays as it is.
- **Honest grey.** Grey still means "gmlamp does not know". It never has
  a ring, and a new widget starts grey.
- **Unreachable alert.** Delays of 1, 2, 5, or 15 minutes, default 2.
- **Labels.** "Idle (blue)" and "Unreachable (gray)" on the settings
  screen. There is no error alert.
- **Notification badge.** Each alert notification shows the lamp, in
  its current colour and with the ring when needed, as its large icon.
  The text of every notification stays exactly as it is.
- **Vision.** `VISION.md` describes the new lamp.

## What it does not do

- No error alert, and no new alert of any kind.
- No new lamp rules of gmlamp's own. gm decides running, attention, and
  error. gmlamp only reads `overall`.
- No change to the launcher icon, the notification small icon, the
  notification texts, or the settings screen's layout.
- No third-party libraries.

## Done when

- `./test.sh` passes with only a JDK.
- `./build.sh` builds the APK.
- On HC's phone the widget and the notification badges show the colours
  above, and the unreachable alert arrives about 2 minutes after
  Tailscale goes off.

The details are in `spec.md`. The order of work is in `plan.md`.
