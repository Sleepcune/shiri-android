# Performance implementation evidence — 2026-12-10

## Change

`StateRepository` now uses a Room-row-only JSON codec with `prettyPrint = false`. It reads existing pretty-printed rows and emits compact rows. Backup, API, domain undo records, transaction boundaries, revisions, and publication order remain unchanged.

## Payload size check

Synthetic `AppState` values were serialized with both the existing `HubraJson` codec and the Room-row codec. The sample contains `InitialData.create()` plus the listed number of simple tasks. This measures UTF-8 payload size, not end-to-end Room latency.

| Additional tasks | Pretty bytes | Compact bytes | Bytes saved |
|---:|---:|---:|---:|
| 100 | 60,127 | 29,477 | 50.98% |
| 1,000 | 498,427 | 249,977 | 49.85% |
| 10,000 | 4,908,427 | 2,481,977 | 49.43% |

No codec timing or real-device/Room P95 claim is made. Serialization still processes the full state; this change only removes formatting whitespace from private persisted rows.

## Verification

- `StateRowJsonTest` first failed to compile because the Room codec did not exist; after implementation, the focused test passed, including pretty-to-compact and compact-to-pretty decoding and a 20% minimum payload reduction assertion.
- Fresh focused regression passed with `--rerun-tasks`: the state-row test plus `CoreTest.transferIsAtomicAndIsNotExpense` and `CoreTest.undoRejectsChangesToSameRecordButAllowsUnrelatedChanges` (28 tasks executed).
- A separate synthetic size probe passed for 100, 1,000, and 10,000 tasks.
- Existing deprecation warnings in `SuriTheme.kt` remain unrelated.

## Logs

- `evidence/perf-implementation-2026-12-10/compact-json-red.log`
- `evidence/perf-implementation-2026-12-10/final-focused.log`
- `evidence/perf-implementation-2026-12-10/payload-size.log`
- `evidence/perf-implementation-2026-12-10/state-row-test.log`
