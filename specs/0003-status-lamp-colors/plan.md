# 0003 Status lamp colors: plan

Build order for `spec.md`. Each item is one gm ticket and one small,
reviewable change, and names the spec sections it implements. As
`AGENTS.md` requires, nothing is merged to `main` without HC's approval.

The `VISION.md` amendment (spec section 6) is part of this spec ticket,
so no build ticket waits on a vision change.

1. **New palette and the error lamp on the widget.**
   Spec sections 1 (version and `lamp_blue.xml`), 2, 3, and 4.1. Adds
   `lamp_blue.xml` (`#2c63e6`), changes the ring stroke to `#f08a24`,
   adds `Lamp.Kind.ERROR` with the precedence in 2.2, maps the kinds to
   drawables in `LampWidget.lampDrawable` (made package-private), and
   adds the `ERROR` row to the idle and unreachable conditions in
   `Alerts`. Tests: the `LampTest`, `LayoutTest`, and `ERROR` parts of
   `AlertsTest` from spec section 7. Done when `./test.sh` and
   `./build.sh` pass and steps 1 to 5 of spec section 9 pass.
   These parts must land together, so the widget never shows a real gm
   error as grey or as another colour.

2. **Faster unreachable alert and the new labels.**
   Spec sections 4.2 to 4.4. Changes the unreachable options to
   `{1, 2, 5, 15}` with default 2, adds `Alerts.graceMin` and uses it
   in `LampWidget.alertSettings`, and changes `switch_idle` to
   "Idle (blue)". Tests: the grace parts of `AlertsTest` from spec
   section 7. Done when `./test.sh` and `./build.sh` pass and steps 6
   and 7 of spec section 9 pass (step 7 without the badge check).

3. **Lamp badge on notifications.** (After ticket 1.)
   Spec section 5. Adds `Badge.java`, passes the `Lamp` from
   `LampWidget.updateAlerts` to `Notices.post`, and sets the large icon.
   No text, channel, or icon change. Done when `./test.sh` and
   `./build.sh` pass and steps 7 to 10 of spec section 9 pass.

4. **README.**
   Spec section 8. (After tickets 1 to 3.)

Signing keys, app stores, CI, and publishing releases are out of scope.
