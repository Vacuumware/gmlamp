# gmlamp Vision

## North star

gmlamp is a lamp for Gitomat (gm) on HC's Android home screen.

One look tells HC three things:

- **Is work happening?** The lamp is green when at least one gm run is
  active in any project (for example queued, changing, checking, or
  landing). It is blue when nothing is running and nothing is wrong.
- **Is something broken?** The lamp is red when gm reports an error (for
  example an errored run, a run log gm cannot read, a project problem,
  or a stopped gm daemon). Red outranks green and blue.
- **Does something need me?** An orange ring appears around the lamp when
  a run needs HC's attention (for example passed runs waiting to be
  merged, stale runs, failed runs, or errored runs). The ring is
  independent of the colour and can go with blue, green, or red. No
  ring when nothing needs attention.

If gmlamp cannot get or understand gm's status, the lamp is grey with
no ring. It never shows a colour or an attention ring (or the absence
of one) it cannot back up.

Tapping the lamp opens the Gitomat dashboard in the browser:
https://gitomat.anaconda-richter.ts.net/

## How it works

- gmlamp is a single 1x1 Android home-screen widget.
- It periodically fetches
  https://gitomat.anaconda-richter.ts.net/status.json over HC's Tailscale
  tailnet. That URL returns the same JSON as `gm --json status`.
- From gm's own summary in that JSON it reads the three facts above and
  draws the lamp. gm decides what counts as running, broken, or needing
  attention.
- gm owns the `/status.json` endpoint. gmlamp only reads it.
- A small settings screen, opened from the app icon, holds the Gitomat
  URL and the opt-in alert switches (off by default, with OS-controlled
  sound and quiet hours).

## Core philosophy

- **Tiny.** One widget, one lamp, one ring, one tap target.
- **Honest.** Unknown is shown as unknown. A failed fetch or unreadable
  status is never shown as a real state.
- **Read-only.** gmlamp looks at gm. It never acts on it.
- **Native and boring.** Plain Android framework code in Java or Kotlin.
  No cross-platform runtime. Avoid third-party libraries; any exception
  needs HC's approval and an MIT-compatible licence (see `AGENTS.md`).
- **Free and open.** MIT licence. No accounts, no cloud service, no
  lock-in.

## Permanent non-goals

gmlamp will never:

- Control, change, or send commands to gm.
- Become a general dashboard or list runs. The browser dashboard does
  that.
- Require an account, a cloud service, or any server other than gm's own
  dashboard.
- Collect analytics or send data anywhere.
- Run on platforms other than Android.

## Deferred

Nothing is deferred yet. New ideas start as gm tickets and must fit this
vision.
