# Naad Android security checklist

- Android cleartext policy is disabled and the network security config disallows cleartext. Confirm HTTP requests fail on a device, including through third-party and native libraries.
- Android automatic backup is disabled. Naad checks GitHub release metadata, download size, SHA-256, package ID, signing certificate and increasing version code before handing updates to Android for user confirmation. Build 55 retains the build 54 signing identity for compatibility. Keep the original signing key private.
- The Google WebView login is disabled. A supported browser-based OAuth integration and fail-closed migration of existing credentials are pending. Other integration token stores have not been audited.
- Connect to PC is disabled, including startup from a previously enabled preference. Upstream supports pairing, but transport TLS and certificate trust between the phone and desktop still need implementation and tests.
- YouTube playlist import already requires HTTPS, an exact recognized host, no credentials or custom port, and a valid playlist ID. Other input paths still need review.
- Release minification is already enabled. Test a signed release to verify retention rules and app behavior.
- Local Gradle properties and keystores are ignored. Keep secret values out of BuildConfig and packaged resources. A full source, dependency and history secret scan is pending.
- No runtime traffic audit or device privacy verification has been completed.

AuthStore now uses encrypted-only preferences for its session cookies and integration secrets. If secure storage cannot initialize, reads return no credential and writes do not persist. The legacy plaintext credential preference file is deleted rather than migrated. Existing users of that fallback will need to reconnect the affected integrations. Last.fm credentials entered via build configuration are no longer embedded in the APK. Runtime values remain supported through AuthStore.

A targeted source scan found one API-key-shaped literal in a third-party integration. Its ownership and intended use still need review before release. This was not a Git history scan.

Additional review: Connect currently opens ws:// in desktop/src/connect/link.ts and listens with Ktor CIO on Android. The existing pairing confirmation and sealed messages do not provide TLS. To enable Connect, both ends need WSS, a phone identity bound to the pairing confirmation, persistent certificate trust, and rejection of certificate changes. Connect remains disabled.

The API-key-shaped value is used as the x-goog-api-key header by the upstream YouTube playback integration. The source does not establish ownership, restrictions, or authorization for redistribution. Do not treat it as a private app credential or claim it has been cleared for release.

YouTube import now bounds input size, rejects control characters, limits recognized paths, and rejects duplicate playlist IDs. No playlist endpoint is selected directly from the pasted URL.

TLS transition: PC now dials WSS using the platform certificate verifier, with no cleartext retry. Android's currently disabled CIO listener binds only loopback as defense in depth. The pinned CIO server engine delegates to its plain HTTP backend, so a TLS-capable listener and certificate enrollment are still required before Connect can be enabled.

The desktop client now records the TLS leaf certificate fingerprint after the existing pairing approval. It validates the system trust chain and hostname before exchanging pairing messages. Connections to a previously paired phone with a missing or changed fingerprint cannot resume. Previously paired devices without a fingerprint must be paired again. The desktop must already trust the issuing CA and the certificate must identify the address used by Connect. The Android TLS policy gate is still off pending device verification.

Rollback: At the user's request, the experimental TLS listener, desktop certificate pinning, certificate enrollment, and API-key edits were reverted. The prior Connect transport and upstream API configuration are back. General Android cleartext restrictions remain in source and Connect interoperability has not been verified after the rollback. Earlier TLS transition notes describe superseded work.
