# 0002 v0.2: plan

Build order for `spec.md`. Each item is one gm ticket and one small,
reviewable change, and it names the spec sections it implements. As
`AGENTS.md` requires, nothing is merged to `main` without HC's approval.

Tickets 1 to 4 fit `VISION.md` as it is now. Ticket 0 is the vision
gate (spec section 0). Tickets 5 and 6 must not start until ticket 0 is
merged.

0. **Amend `VISION.md` for opt-in alerts.** (HC; `review` workflow.)
   The ticket must say explicitly that it changes the protected file
   `VISION.md`. It applies the wording in spec section 0, or HC's own
   version of it. If HC declines, drop tickets 5 and 6 and the
   notification parts of ticket 7.

1. **Adaptive icon and settings screen with the URL.**
   Spec sections 1 (version, the non-notification files), 2, 4.1 to 4.4
   (without the notification controls and without `POST_NOTIFICATIONS`).
   Adds `GmUrl.java` and `GmUrlTest.java` (spec section 7). It removes
   the `status_url` resource, and makes the widget fetch and tap use the
   stored URL, with the shared `PendingIntent` from spec 4.1. Done when
   `./test.sh` and `./build.sh` pass and steps 1 to 3 of spec section 9
   pass.

2. **Fetch deadline, retry, and discarding superseded refreshes.**
   Spec section 3 (3.1 to 3.3), in `Refresh`, `LampWidget`, and the
   Refresh part of `LampTest`. Done when `./test.sh` and `./build.sh`
   pass and steps 4 and 5 of spec section 9 pass. Until this ticket
   lands, a slow refresh for an old URL can still overwrite a newer one.
   That is acceptable only because no alerts exist yet.

3. **Release build.**
   Spec section 5, in `build.sh` only. Done when step 6 of spec section 9
   passes. This ticket must not create, commit, or upload any key.

4. **README.**
   Spec section 8, without the notification bullet.

5. **Alert rules and tests.** (After ticket 0.)
   `Runs.java`, `Alerts.java`, and `AlertsTest.java`, and `test.sh`
   compiling them. Spec sections 6.2 to 6.4 (including the URL-changed
   reset and the postable rule in 6.3, and `Alerts.postFailed` in 6.4)
   and 7. No Android code.
   First re-check the run field names (`project`, `run_id`, `state`)
   against real `gm --json status` output (spec 6.4). Done when
   `./test.sh` passes.

6. **Notifications on the phone.** (After ticket 5.)
   `Notices.java`, `ic_notify.xml`, the `POST_NOTIFICATIONS` permission,
   the controls in spec section 6.5, the wiring in spec section 6.6, and
   `clearAlerts` in spec section 6.7. The alert step runs only for the
   latest refresh, inside the lock (spec 3.3 and 6.6). Requires ticket 2.
   Done when `./test.sh` and `./build.sh` pass and steps 7 to 13 of spec
   section 9 pass.

7. **README: alerts.**
   The notification bullet of spec section 8.

Signing keys, app stores, CI, and publishing releases are out of scope.
HC builds and keeps the release key by hand.
