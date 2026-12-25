# gmlamp Vision

## North star

gmlamp is a lamp for Gitomat (gm) on HC's Android home screen.

One look tells HC two things:

- **Is work happening?** The lamp is green when at least one gm run is
  active in any project (for example queued, changing, checking, or
  landing). It is red when nothing is running.
- **Does something need me?** An orange ring appears around the lamp when
  a run needs HC's attention (for example accepted runs waiting to be
  merged, stale accepted runs, failed reviews, or errored runs). No ring
  when nothing needs attention.

If gmlamp cannot get or understand gm's status, it shows a distinct
"unknown" look (for example a grey lamp). It never shows a green, a red,
or an attention ring (or the absence of one) it cannot back up.

Tapping the lamp opens the Gitomat dashboard in the browser:
https://gitomat.anaconda-richter.ts.net/

## How it works

- gmlamp is a single 1x1 Android home-screen widget.
- It periodically fetches
  https://gitomat.anaconda-richter.ts.net/status.json over HC's Tailscale
  tailnet. That URL returns the same JSON as `gm --json status`.
- From the runs in that JSON it works out the two facts above and draws
  the lamp.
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
