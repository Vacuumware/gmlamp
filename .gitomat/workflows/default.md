---
schema_version: 2
name: default
max_rounds: 3
steps:
  - name: implement
    change: {runner: claude, timeout: 30m}
  - name: test
    check:
      # Set your project's test command; this workflow is invalid until you do.
      # Examples:
      #   run: ["go", "test", "./..."]
      #   run: ["pytest"]
      #   run: ["npm", "test"]
      #   run: ["cargo", "test"]
      - id: test
        run: ["./test.sh"]
        timeout: 10m
    on_reject: implement
  - name: review
    check:
      - runner: claude
        timeout: 15m
    on_reject: implement
---

## implement
Implement the ticket cleanly, follow AGENTS.md, and add or update tests.

## review
Review the diff against the ticket and AGENTS.md.
The `test` step has already run and passed; do not re-run the test suite.
Fail only on genuine blockers: spec or contract violations, broken behavior, security issues, or missing tests for new logic. Do not fail on style nits or optional refactors.
When the diff touches requests, files, auth, secrets, dependencies, or outbound calls, check it against the owasp-security-check skill (diff-scoped only; do not run full-repo scans).
