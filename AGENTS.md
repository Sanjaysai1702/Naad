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
