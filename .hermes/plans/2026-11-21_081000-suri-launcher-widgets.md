# 0.5.3 Launcher Widget Visual Pass

## Goal
Redesign all six Glance home-screen widgets so the actual launcher cards use a coherent Suri hierarchy and fill their host area purposefully, without removing actions or changing data semantics.

## Scope
- `app/src/main/java/com/hubra/app/widgets/HubraWidgets.kt`: shared rounded surface, palette-derived accents/card surfaces, consistent headings/rows, content-centered single-fact widgets, ellipsis-safe labels, per-kind refinements.
- `app/src/main/java/com/hubra/app/widgets/WidgetLayoutPolicy.kt`: account for rendered headers/rows/section labels and system font scale; size capacities from exact vertical budget.
- `app/src/test/java/com/hubra/app/WidgetLayoutPolicyTest.kt`: boundaries, host breakpoints, font scale and per-kind budgets.
- Versioned release metadata/artifacts only after launcher inspection: Gradle version, README, changelog, verification note, APK, checksum.

## Acceptance
- Inspect and capture the real launcher-hosted NEXT, TODAY, WEEK, TASKS, SPENDING, and OVERVIEW widgets.
- For each, check default and resized host sizes, light/dark theme, empty and populated data where practical, and visually balanced use of available card area.
- Check an enlarged system font scale; do not report app-screen evidence as widget evidence.
- Existing capabilities (course navigation, task completion, add actions, spending masking/account, overflow/configuration) remain discoverable and functional.
- Run `:core:test`, app Debug and Release unit tests, Debug and Release builds; verify release APK metadata/signature/checksum.

## Known issue/evidence
- A real AOSP launcher screenshot shows NEXT at 3x3 with only title/course/time/room at the top and a large blank lower half. Existing Glance title/header/data are top-aligned; the design needs thoughtful responsive composition, not just an outer corner radius.
- Resume baseline: 9 layout tests execute; the TASKS 140×100dp / fontScale 1.3 budget fails. Extra count headings, fixed-dp summary/amount slots and scaled empty padding do not match the policy.
- Composition: Monitor first — paper/ink palette, serif section headings, sans course/task text; remove duplicate headings and decorative rails rather than add panels.
- Use `SizeMode.Exact` only together with a genuinely bounded compact fallback for 51dp hosts and enlarged fonts; this avoids a measured 276dp-wide launcher host falling back to the 140×100 responsive bucket.
- Share explicit text line boxes, section/action heights and capacity with rendering. Compact cards keep a settings target beside their content when the normal header is suppressed.
- Parent owns Gradle and emulator-5554; read-only sizing and launcher-QA investigations run in parallel. Do not operate emulator-5580 or any physical device.

## Completion
- Final JVM XML: core 93, app Debug 125, app Release 125; no failed/error/skipped tests. Final Gradle command also completes lintDebug, Debug/AndroidTest APK and signed Release assembly.
- Final device widget suite: 4 tests pass on Android 35, including 54 composition/inflation frames, compact essential text, bitmap opacity and actual completion/quick-entry actions.
- Six real Launcher3 instances inspected at ordinary/enlarged font, dark theme, empty data and smaller viewport; actual resize handle geometry and host bounds are in the evidence index.
- Initial independent review was blocked. Five findings were fixed and parent-verified; no independent re-approval is claimed. API 26–30 launcher/opacity appearance and physical-device upgrade are untested.
- Release version is 0.5.3 / code 11; signing certificate matches 0.5.2. Exact artifact, checksums and limitations are in `docs/VERIFICATION-0.5.3.md`.
- Emulator synthetic fixture was restored and persisted Room payload read back: every original field matches except the intentionally advanced revision. Font scale and screen override restored to their original test values.
