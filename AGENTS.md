# AGENTS.md

## Conventions

Access-flag wrappers (file grouping, member order, exceptions):
[docs/access-flags.md](docs/access-flags.md) — bilingual; keep
[docs/access-flags.zh-CN.md](docs/access-flags.zh-CN.md) in sync when editing.

## Verification

`./gradlew :<module>:check` runs compile, tests, ktlint (Spotless), detekt, explicit-API
checks, and Kotlin ABI validation (`<module>/api/<module>.api` dump).
