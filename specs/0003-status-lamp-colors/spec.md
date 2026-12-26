# 0003 Status lamp colors: spec

Read `VISION.md`, `specs/0001-first-version/spec.md`, and
`specs/0002-v0.2/spec.md` first. This file only describes what changes.
Anything it does not mention stays as in 0001 and 0002. Where this file
and 0001 or 0002 disagree, this file wins. `VISION.md` wins over all of
them.

The meaning of `overall` comes from the Gitomat contract, gitomat spec
`specs/0007-status-lamp-colors/spec.md` (sections 3, 4, 5, and 8). The
colours come from HC's palette of 26 Dec 2026, which wins over that spec
where they differ.

## 1. Version and files

- `AndroidManifest.xml`: `android:versionCode="3"` and
  `android:versionName="0.3"`.
- Platform, SDK levels, language, and tools stay as in 0001 and 0002.
  Still Java, no Gradle, and no third-party libraries.

New files:

```
res/drawable/lamp_blue.xml      idle lamp (section 3)
src/app/gmlamp/Badge.java       notification large icon (Android; section 5)
```

Changed files: `Lamp.java`, `Alerts.java`, `LampWidget.java`,
`Notices.java`, `SettingsActivity.java` (section 4.3 only),
`res/drawable/ring.xml`, `res/values/strings.xml`, `LampTest.java`,
`AlertsTest.java`, `LayoutTest.java`, and `README.md`.

`lamp_red.xml`, `lamp_green.xml`, `lamp_grey.xml`, `tile.xml`, `g.xml`,
`g_layer.xml`, `widget.xml`, the launcher icon, and `ic_notify.xml` keep
their content. `lamp_red.xml` now means error, not idle.

`Lamp` and `Alerts` still import nothing from `android.*`.

## 2. Reading the status

### 2.1 The fields

gmlamp reads `data.overall` as in 0001 section 3, now with three
booleans:

```json
{"running": true, "needs_attention": false, "error": false}
```

What they mean is gm's business. gmlamp holds no rules for them. For
the reader, gitomat `0007` section 3 defines them like this:

- `running`: at least one run is busy in any project.
- `needs_attention`: there is a `passed` or `unvalidated` run that is
  still unmerged and has changes, or is stale (never once it is merged,
  cancelled, or superseded), or there is a `failed` or `error` run.
- `error`: there is an `error` run, a run log gm cannot read, a project
  problem, or the gm daemon is stopped.

### 2.2 The lamp kind

`Lamp.Kind` becomes `ERROR`, `RUNNING`, `IDLE`, `UNKNOWN`.
`Lamp.fromJson(body)` decides it, in this order:

1. `UNKNOWN` (no ring) in every case listed in 0001 section 4.3.
   `overall.running` and `overall.needs_attention` must still be
   present booleans.
2. `overall.error`:
   - missing: treated as `false`. An older gm does not send it.
   - present and a boolean: used as is.
   - present and anything else, including `null`: `UNKNOWN`. gmlamp
     does not guess.
3. `ERROR` if `error` is `true`;
4. else `RUNNING` if `running` is `true`;
5. else `IDLE`.

`attention` is `overall.needs_attention` for `ERROR`, `RUNNING`, and
`IDLE`. It is always `false` for `UNKNOWN`. `Lamp.unknown()` is
unchanged.

Only gm can say a state is real. A fetch that fails, times out, gives a
non-200 answer, or gives unreadable JSON is always `UNKNOWN`, never
`ERROR`.

## 3. Look

The layers, sizes, insets, and layout from 0001 section 5 stay. Only the
colours change.

| Lamp kind | Drawable | Colour | Ring |
|-----------|----------|--------|------|
| `IDLE` | `lamp_blue.xml` | blue `#2c63e6` | when `attention` |
| `RUNNING` | `lamp_green.xml` | green `#2fbf5a` | when `attention` |
| `ERROR` | `lamp_red.xml` | red `#d94040` | when `attention` |
| `UNKNOWN` | `lamp_grey.xml` | grey `#7a828c` | never |

- `lamp_blue.xml` is `lamp_red.xml` with the colour changed: an
  `<inset>` of 8dp around a 40dp solid oval, so it is 56dp square like
  every other layer.
- `ring.xml`: only the stroke colour changes, from `#f2a51a` to
  `#f08a24`. Its size, inset, and 3dp stroke stay, so the clean gap
  between lamp and ring stays too.
- The G stays cream `#F6F3F2`. The tile stays `#2a3038`.
- The blue is the Gitomat web page's top-left brand block in dark theme
  (`--blue-action` in gitomat's `s-bahn.css`).
- `widget.xml` still starts with `lamp_grey` and the ring `gone`, so a
  new widget is grey with no ring until it has read a status.

`LampWidget.lampDrawable(Lamp.Kind)` maps each kind to its drawable as
in the table. It becomes package-private (`static int`), because the
badge (section 5) uses the same mapping.

## 4. Alerts

### 4.1 Which lamp kind turns which alert on or off

This replaces the table in 0002 section 6.3:

| Lamp kind | idle | unreachable |
|-----------|------|-------------|
| `IDLE` | on | off |
| `RUNNING` | off | off |
| `ERROR` | off | off |
| `UNKNOWN` | no news | on |

The idle alert means "the lamp is blue". An error is red, not blue, so
it ends an idle stretch and cancels an idle notification. The rules in
0002 section 6.3 are otherwise unchanged.

The action-needed alert is unchanged. It still comes from
`Runs.needingYou`, which still returns `null` when the lamp is
`UNKNOWN`. A body with a non-boolean `error` is now `UNKNOWN`, so it
gives `null` too.

**No error alert.** There is no separate alert for red. An `error` run
already reaches HC through "Action needed". A project problem or a
stopped daemon shows only on the lamp. An error alert, if HC wants one
later, is a new ticket.

### 4.2 Grace delays

| Alert | Options (minutes) | Default |
|-------|-------------------|---------|
| idle | 0, 5, 15, 30 | 5 (unchanged) |
| unreachable | 1, 2, 5, 15 | **2** |

In `Alerts`: `UNREACHABLE_GRACE_OPTIONS = {1, 2, 5, 15}` and
`DEFAULT_UNREACHABLE_GRACE_MIN = 2`. The idle constants stay.

The refresh runs about once a minute while the phone is awake (0001
section 6.3), so 1 and 2 minutes are real delays. Because a stretch
starts at the first refresh that sees it, a 1-minute grace posts at the
next unknown refresh, about a minute later. A single unknown refresh
that is followed by a good one never posts. While the phone sleeps,
alerts still arrive shortly after it wakes (0002 section 6.7).

### 4.3 Stored values that are no longer offered

A stored `unreachable_grace_min` of 30 is no longer an option. It, and
any other stored grace that is not in its option list, counts as that
alert's default: 2 for unreachable, 5 for idle. A stored 5 or 15 is
kept.

- New pure method `Alerts.graceMin(int[] options, int stored, int
  fallback)`: returns `stored` if it is one of `options`, else
  `fallback`.
- `LampWidget.alertSettings` passes both stored graces through it, so
  the alert decision uses the default, not 30.
- The settings screen already selects the default's position through
  `Alerts.graceIndex` (0002), so it shows "2 min". The spinner then
  reports that first selection, and because 2 differs from the stored
  30, the existing listener saves 2 and sends a refresh. This is
  harmless: the stored value now matches what was already in use.
  `SettingsActivity` needs no change for this beyond the new options.

### 4.4 Settings labels

In `res/values/strings.xml`:

- `switch_idle`: "Idle (blue)" (was "Idle (red)");
- `switch_unreachable`: "Unreachable (gray)" (unchanged);
- `switch_action`: "Action needed" (unchanged).

There is no "Error (red)" label, because there is no error alert (4.1).
The settings screen's layout is out of scope and stays as in 0002.

## 5. Notification badge

### 5.1 What it shows

Every alert notification gets a **large icon**: the widget's lamp,
drawn for the lamp of the refresh that posts it.

- Layers, back to front: tile, ring (only when the lamp has attention),
  lamp in its colour from section 3, G. These are the widget's own
  drawables, so the badge is the widget in small.
- So: idle notification, blue lamp; unreachable notification, grey lamp
  with no ring; action-needed notification, whatever the lamp is at that
  moment, with the ring if gm says something needs attention.
- The badge is drawn once, when the notification is posted. It is not
  redrawn while the notification stays up. This matches the text, which
  also only changes on a new post.

The small icon stays `ic_notify.xml`. The launcher icon stays the green
brand icon from 0002 section 2. On Samsung One UI the left notification
icon is that launcher icon and cannot be swapped per alert. The badge
shows on the right.

### 5.2 Drawing it

New Android class `Badge` with one method,
`static Bitmap draw(Context context, Lamp lamp)`. It uses only
`android.graphics.Bitmap`, `android.graphics.Canvas`, and
`android.graphics.drawable.Drawable`:

1. `side` = `context.getResources().getDimensionPixelSize(
   android.R.dimen.notification_large_icon_width)`.
2. Make a `Bitmap` of `side` x `side`, `ARGB_8888`, transparent, and a
   `Canvas` on it.
3. Load the layers with `context.getDrawable(...)`: `R.drawable.tile`,
   `R.drawable.ring` (only if `lamp.attention`),
   `LampWidget.lampDrawable(lamp.kind)`, and `R.drawable.g_layer`.
4. `size` = the tile's `getIntrinsicWidth()` (56dp in pixels). Give
   every layer `setBounds(0, 0, size, size)`.
5. `canvas.scale(side / (float) size, side / (float) size)`, then draw
   the layers in order.

Why scale the canvas instead of setting the bounds to `side`: the ring,
lamp, and G are `<inset>` drawables with insets in dp, and an inset does
not shrink when the bounds do. Drawing at the 56dp size and scaling the
canvas keeps every inset, stroke, and the ring gap in proportion, as
`fitCenter` does on the widget.

The ring's outer edge is inside the 56dp square's inscribed circle, so a
launcher or notification style that crops the large icon to a circle
cuts only the tile's corners, never the lamp or ring.

### 5.3 Wiring

- `Notices.post(context, kind, text, dashboardUrl)` gains a
  `Lamp lamp` parameter and adds
  `.setLargeIcon(Badge.draw(context, lamp))` to the builder.
- `LampWidget.updateAlerts` takes the `Lamp` (not only its kind), passes
  `lamp.kind` to `Alerts.decide` as before, and passes `lamp` to
  `Notices.post`.
- If drawing the badge throws, `Notices.post` throws. That is already
  handled as a failed post (0002 section 6.6) and retried next refresh.

### 5.4 Text stays the same

Titles, texts, channels, ids, and tap intent stay exactly as in 0002
section 6.1 and 6.4. The text comes only from `/status.json`:

| Kind | Text |
|------|------|
| idle | `No run is working.` |
| unreachable | `Can't read status. Is Tailscale on?` |
| action | the single run key `<project>/<run_id> · <state>`, for example `gitomat/ticket-074-run-001 · failed`, or `<n> runs need you` |

## 6. Vision

This ticket also amends `VISION.md`, with HC's explicit approval, so the
lamp it describes is the one above: blue idle, green running, red error,
grey unknown with no ring, and the orange ring for attention on any
colour but grey. The rest of `VISION.md` is unchanged. No build ticket
needs to touch it.

## 7. Tests

`./test.sh` stays as it is: the same files, still only a JDK, no
device, network, or tailnet. Only the test contents change.

`LampTest` adds or changes:

- `error` missing: `running` true gives `RUNNING`; `running` false
  gives `IDLE` (an older gm).
- `error` false: `RUNNING` and `IDLE` as before, with and without
  attention.
- `error` true: `ERROR` with `running` true and with `running` false;
  `attention` follows `needs_attention` (`ERROR` with ring, `ERROR`
  without).
- `error` present but `null`, a string, or a number: `UNKNOWN`, no ring.
- `error` true while `running` or `needs_attention` is missing:
  `UNKNOWN`.
- Every existing `UNKNOWN` case still gives no ring.
- Existing tests that expected the old kinds keep passing; only
  expectations about colours move to `LayoutTest`.

`AlertsTest` adds or changes:

- Lamp `ERROR` with idle on: no idle post, even after the grace; an
  idle notification that is showing is cancelled, and `idle_since` is
  reset to 0.
- Lamp `ERROR` with unreachable on: an unreachable notification that is
  showing is cancelled, and `unreachable_since` is reset.
- Unreachable at the new default: with grace 2, no post at 1 minute
  59.999 seconds, a post at exactly 2 minutes. With grace 1, a post at
  1 minute.
- Constants: `UNREACHABLE_GRACE_OPTIONS` is exactly `{1, 2, 5, 15}`,
  `DEFAULT_UNREACHABLE_GRACE_MIN` is 2, and the idle options and default
  are unchanged.
- `Alerts.graceMin`: 30 with the unreachable options and fallback 2
  gives 2; 5 and 15 are kept; 1 and 2 are kept; with the idle options,
  0 and 30 are kept and 7 gives 5.
- `Alerts.graceIndex` with the unreachable options: a stored 30 selects
  the index of 2 (that is 1). The existing check that used fallback 15
  with the old options is updated to the new options.

`LayoutTest` adds:

- `lamp_blue` in the list of drawables that must be 56dp square.
- A palette check that reads the colours from the resource XML
  (case-insensitive): `lamp_blue` solid `#2c63e6`, `lamp_green` solid
  `#2fbf5a`, `lamp_red` solid `#d94040`, `lamp_grey` solid `#7a828c`,
  `ring` stroke `#f08a24`, and the `g` path fill `#F6F3F2`.
- The `lamp` layer's initial `src` in `widget.xml` is
  `@drawable/lamp_grey`, and the `ring` layer is `gone`.

`Badge`, `Notices`, and the wiring in `LampWidget` are Android code.
`./build.sh` compiles them, and section 9 checks them.

## 8. README

`README.md` changes:

- **Alerts:** "Idle (blue)" with 0, 5, 15, or 30 minutes; "Unreachable
  (gray)" with 1, 2, 5, or 15 minutes, default 2; "Action needed"
  unchanged. Say that there is no error alert, and that `error` runs
  are covered by "Action needed". Say that each notification shows the
  lamp on its right side, in the colour it had when posted.
- **How status reaches the widget:** blue means nothing is running and
  nothing is wrong; green means at least one run is active; red means gm
  reports an error, and outranks green and blue; an orange ring means
  something needs attention and can appear with blue, green, or red;
  grey means gmlamp could not get or read the status, and never has a
  ring. A new widget starts grey.

## 9. Manual check for HC

With Tailscale on, install the new APK over 0.2 (same signing key):

1. A newly added widget is grey with no ring until its first refresh.
2. With nothing running, the lamp is blue. Start a run: it turns green
   within about a minute.
3. With something needing attention (for example a failed run), the
   orange ring shows, with a clear gap between ring and lamp, on blue or
   green.
4. If gm reports an error (for example an `error` run, or the gm daemon
   stopped while the dashboard still serves), the lamp is red, even
   while a run is busy.
5. Turn Tailscale off: the lamp goes grey with no ring, even if a run
   needed attention just before.
6. Open the settings. The switches read "Idle (blue)", "Unreachable
   (gray)", and "Action needed". The unreachable delays are 1, 2, 5,
   and 15 minutes. On an install that had 30 minutes stored, it now
   shows 2 minutes.
7. Turn "Unreachable (gray)" on with 2 minutes, and turn Tailscale off
   with the screen on. No notification for about 2 minutes, then one,
   with the text "Can't read status. Is Tailscale on?" and a grey lamp
   with no ring on its right. Turning Tailscale on clears it.
8. With "Idle (blue)" on and grace 0, and nothing running: the idle
   notification shows a blue lamp on its right (with the ring if
   something needs attention).
9. With "Action needed" on and a failed run: the notification shows the
   run key as before, and the lamp on its right matches the widget,
   ring included.
10. On Samsung One UI the left notification icon is still the green
    launcher icon. The lamp badge on the right is round and sharp, with
    the ring gap visible.
