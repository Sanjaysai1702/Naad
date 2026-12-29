# Naad development rules

Apply these defaults to future Naad work unless the user requests otherwise.

- Start from the existing app. Reuse working features, components and dependencies. Preserve the UI, logo and opening animation unless a change is requested.
- Keep edits within the requested scope. Avoid unrelated refactoring, formatting, dependency upgrades and redesigns.
- Inspect only the relevant files and diffs. Reuse current evidence. Skip repeated searches, setup and research unless something changed or a specific question remains.
- Batch related changes before testing. Run the smallest set of checks that covers the affected behavior. Expand testing only for a concrete risk or failure.
- Skip app builds for documentation, planning and project instructions. Avoid a full build after each edit. When a release is requested, run one final incremental release build after the changes. Rebuild only if a fix or changed input requires it.
- Preserve Android package ID `com.naad.app`, signing identity, update compatibility and existing user data. Keep signing keys and secrets out of Git. For releases, verify the higher version code, package ID, signer and updater-compatible asset name.
- Keep work local unless the user authorizes publishing. Never delete project files, releases or user data as routine cleanup.
- Keep messages brief. Report the result, relevant checks and any unverified behavior. Avoid repeating plans, logs or explanations.

## Lessons learned (verification & completion discipline)

- Never declare an upgrade row or task "100% done" on code edits, unit tests, or static audits alone. A checklist row is complete ONLY when every acceptance criterion in its Verification column has actually passed and been observed (unit test, emulator, physical device, release artifact, or static inspection — labeled explicitly).
- Keep `NAAD_REMAINING_UPGRADES.md` strictly accurate: never tick `[x]` without recorded passing evidence, never leave stale blockers (e.g., removed URLs or already-run CI), and state exact remaining gaps honestly when blocked on hardware, accounts, or licenses.
- Before pushing or closing UI/asset fixes, verify edge cases end-to-end on real builds: cache invalidation when overwriting shared file paths (`PlaylistCovers`), boundary enforcement across *all* providers/entry points (not just Spotify), full inventory + toggles for optional online services (not only local history), and inspecting the actual **merged release manifest** + shrunk APK behavior.
- Never extrapolate a single happy-path screen check as full QA: run matched `v56` (`0f7d927`) vs candidate comparisons (battery/wake locks, network requests/bytes, peak/retained RAM, launch/jank, ARM64 & universal APK sizes) and a real in-place upgrade over `v56` without uninstalling.
- Keep signing keys (`S:\Naad\Signing-Key\`, `keystore.properties`, `*.keystore`, `*.jks`) and `local.properties` strictly local and out of Git/logs/chat; never publish releases without explicit user approval.
