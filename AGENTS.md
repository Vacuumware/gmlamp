# AGENTS.md

Rules for anyone, human or agent, changing this repository.

## What this repo is

gmlamp is a tiny native Android app: a 1x1 home-screen widget that shows
Gitomat (gm) status as a lamp. See `VISION.md` for what it does and what
it will never do. When this file and `VISION.md` disagree, `VISION.md`
wins.

## Keep it minimal and boring

- Build only what a ticket asks for. Do not invent features.
- Prefer the simplest code that works. No frameworks, abstractions, or
  configuration "for later".
- Plain Java or Kotlin with the Android framework only.
- No Flutter, React Native, or any other cross-platform runtime.

## Dependencies and licence

- The project is MIT licensed (see `LICENSE`).
- Avoid third-party libraries. Use the Android SDK and the language's
  standard library.
- If a dependency seems unavoidable, stop and ask HC first. Any approved
  dependency must have an MIT-compatible licence.
- No accounts, analytics, tracking, or cloud services.

## Readable code

- Write code a reader can follow without the author present.
- Use clear names and small functions.
- Comment only to explain a non-obvious *why*. Do not restate what the
  code does.

## Tests

- Add or update tests for new logic, especially the rules that turn the
  status JSON into the lamp state (running, attention, unknown).
- Tests must run locally without the tailnet, a device, or network
  access.
- The build and verification commands are defined in the spec. Until the
  spec defines them, do not guess; ask.

## Workflow

- All work goes through gm tickets. One ticket, one focused change.
- Keep diffs small and on topic.
- Never merge to `main`, publish releases, or change infrastructure
  (signing keys, stores, servers, CI, tailnet) without explicit approval
  from HC.

## Protected paths

Do not change these unless the ticket explicitly says to:

- `VISION.md`
- `AGENTS.md`
- `LICENSE`
- `.gitomat/`
