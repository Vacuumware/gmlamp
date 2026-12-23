# 0001 First version: plan

Build order: five gm tickets. Each ticket is one small, reviewable change
and refers back to `spec.md` by section. Do them in this order. Every
ticket, including ticket 0, is merged to `main` only with HC's approval,
as `AGENTS.md` requires.

0. **Set the test command.**
   The `test` step in `.gitomat/workflows/default.md` is currently
   `run: [""]`, so no ticket can pass the default workflow yet. This
   ticket fixes that, so it cannot itself use the default workflow; it
   uses the `review` workflow instead, which has no test step. HC
   makes the one change in the ticket, and the two review checks only
   review it. Because `.gitomat/` is protected, the ticket must say
   explicitly that it changes `.gitomat/workflows/default.md`. The change:
   - set the `test` step to `run: ["./test.sh"]`;
   - add an executable placeholder `test.sh`:
     ```sh
     #!/bin/sh
     # Placeholder until ticket 1 adds the real tests (spec section 7).
     echo "no tests yet"
     ```
   Once it is merged, every ticket below runs under a valid default
   workflow.

1. **Status logic and tests.**
   Add `src/app/gmlamp/Json.java`, `src/app/gmlamp/Lamp.java`,
   `test/app/gmlamp/LampTest.java`, and `.gitignore` (`build/`), and
   replace the placeholder `test.sh` with the real one. Spec sections 2,
   3, 4, 7. No Android code yet. Done when `./test.sh` compiles and runs
   `LampTest` with only a JDK and passes. Review must confirm the
   placeholder is gone.

2. **Build script and static widget.**
   Add `AndroidManifest.xml`, all of `res/` (strings, widget info,
   layout, tile, ring, three lamps, the G), a `LampWidget` whose
   `onUpdate` only shows the grey lamp and sets the tap to open the
   dashboard, and `build.sh`. Spec sections 1, 2, 5, 6.1, 6.2, 8.
   Done when `./build.sh` produces `build/gmlamp-debug.apk` and HC can
   sideload it, add the widget, see the grey lamp with the G and no
   text, and tap through to the dashboard.

3. **Fetch status and draw the lamp.**
   Make `LampWidget.onUpdate` fetch the status off the main thread with
   `goAsync` and draw the lamp and ring from `Lamp`. Spec sections 6.3
   and 6.4. Done when `./test.sh` and `./build.sh` pass and HC's manual
   check in spec section 10 passes.

4. **README.**
   Add `README.md` as described in spec section 9.

Releases, signing keys other than the local debug key, app stores, and
CI are out of scope for all of these tickets.
