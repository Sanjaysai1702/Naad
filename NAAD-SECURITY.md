# Naad Android security checklist

- Android cleartext policy is disabled and the network security config disallows cleartext. Confirm HTTP requests fail on a device, including through third-party and native libraries.
- Android automatic backup is disabled. Naad checks GitHub release metadata, download size, SHA-256, package ID, signing certificate and increasing version code before handing updates to Android for user confirmation. Build 55 retains the build 54 signing identity for compatibility. Keep the original signing key private.
- The Google WebView login is disabled. A supported browser-based OAuth integration and fail-closed migration of existing credentials are pending. Other integration token stores have not been audited.
- Connect to PC is disabled, including startup from a previously enabled preference. Upstream supports pairing, but transport TLS and certificate trust between the phone and desktop still need implementation and tests.
- YouTube playlist import already requires HTTPS, an exact recognized host, no credentials or custom port, and a valid playlist ID. Other input paths still need review.
- Release minification is already enabled. Test a signed release to verify retention rules and app behavior.
- Local Gradle properties and keystores are ignored. Keep secret values out of BuildConfig and packaged resources. A full source, dependency and history secret scan is pending.
- For current runtime coverage and remaining gaps see the network inventory below.

AuthStore now uses encrypted-only preferences for its session cookies and integration secrets. If secure storage cannot initialize, reads return no credential and writes do not persist. The legacy plaintext credential preference file is deleted rather than migrated. Existing users of that fallback will need to reconnect the affected integrations. Last.fm credentials entered via build configuration are no longer embedded in the APK. Runtime values remain supported through AuthStore.

A targeted source scan found one API-key-shaped literal in a third-party integration. Its ownership and intended use still need review before release. This was not a Git history scan.

Additional review: Connect currently opens ws:// in desktop/src/connect/link.ts and listens with Ktor CIO on Android. The existing pairing confirmation and sealed messages do not provide TLS. To enable Connect, both ends need WSS, a phone identity bound to the pairing confirmation, persistent certificate trust, and rejection of certificate changes. Connect remains disabled.

The API-key-shaped value is used as the x-goog-api-key header by the upstream YouTube playback integration. The source does not establish ownership, restrictions, or authorization for redistribution. Do not treat it as a private app credential or claim it has been cleared for release.

YouTube import now bounds input size, rejects control characters, limits recognized paths, and rejects duplicate playlist IDs. No playlist endpoint is selected directly from the pasted URL.

TLS transition: PC now dials WSS using the platform certificate verifier, with no cleartext retry. Android's currently disabled CIO listener binds only loopback as defense in depth. The pinned CIO server engine delegates to its plain HTTP backend, so a TLS-capable listener and certificate enrollment are still required before Connect can be enabled.

The desktop client now records the TLS leaf certificate fingerprint after the existing pairing approval. It validates the system trust chain and hostname before exchanging pairing messages. Connections to a previously paired phone with a missing or changed fingerprint cannot resume. Previously paired devices without a fingerprint must be paired again. The desktop must already trust the issuing CA and the certificate must identify the address used by Connect. The Android TLS policy gate is still off pending device verification.

Rollback: At the user's request, the experimental TLS listener, desktop certificate pinning, certificate enrollment, and API-key edits were reverted. The prior Connect transport and upstream API configuration are back. General Android cleartext restrictions remain in source and Connect interoperability has not been verified after the rollback. Earlier TLS transition notes describe superseded work.

## Network privacy inventory for the v57 upgrade branch

Evidence categories used below:
- **PREVIOUS DEVICE OBSERVATION** Realme 7 (`RMX2151`, Android 12, `uid=10489`) socket/logcat check — all remote sockets on port `443` (`usesCleartextTraffic="false"` in merged release manifest), 15s idle `0 B` RX / `0 B` TX, `Q2_LOGCAT_CLEAN`.
- **CONTROLLED TESTS** JVM unit tests (`Q4NetworkPrivacyTest`, `Q5PersonalizationPrivacyTest`, `E2FeedRefreshTest`, `FinalFourUpgradesTest`) using `MockWebServer` / loopback `ServerSocket` and synthetic inputs.
- **SOURCE REVIEW** Static inspection of client code and build defaults; live third-party TLS payload inspection was not performed.

| Service | Destination | Purpose | Trigger | Data Categories | Optional | Disabled Behavior | Verification |
|---|---|---|---|---|---|---|---|
| YouTube Music / Innertube | `music.youtube.com`, `www.youtube.com`, `youtubei.googleapis.com` | Home, search, streaming, playback | User launch, search, play | Queries, track IDs, session cookies when signed in | Core | Playback requires network or saved local files | DEVICE OBSERVED + CONTROLLED-TEST VERIFIED (signed-out header omission & URL validation) |
| Artwork CDNs | `i.ytimg.com`, `lh3.googleusercontent.com`, `misc.scdn.co` | Album/artist thumbnails | UI list/player render | Image URLs | Core | Uses local/cached art offline | SOURCE REVIEWED |
| Lyrics providers | `lrc.red`, `lrclib.net`, `lyrics.kugou.com`, `lyrics-api.binimum.org`, `lyrics-api.boidu.dev`, `unison.boidu.dev`, `genius.com` | Synced/plain lyrics | Track load with lyrics enabled | Track title, artist, duration | Yes | Custom/offline lyrics still work | SOURCE REVIEWED |
| Playlist import | `open.spotify.com`, `api.spotify.com`, `www.jiosaavn.com` | User-initiated playlist import | Paste link + tap Import | Playlist URL/ID | Yes | No background traffic; `youtubePlaylistId` enforces HTTPS + exact host | DEVICE OBSERVED + CONTROLLED-TEST VERIFIED |
| Optional audio models | `github.com/kushagrasinghx/BitChord/releases/download/v1.11.1` | Automix/Karaoke ONNX weights | User taps Download | HTTPS GET | Yes | Absent model skips feature; source disclosed in Settings | DEVICE OBSERVED |
| Update checker | `api.github.com` (`Sanjaysai1702/Naad`) | Check newer Naad release | Launch (if enabled) or manual check | App version | Yes | Toggle `Check for updates on launch` stops startup requests | SOURCE REVIEWED |
| Scrobbling / Presence / Discord | `ws.audioscrobbler.com`, `api.listenbrainz.org`, `discord.com`, `api.bitchord.kushagrasingh.in` | Optional integrations | User opt-in / API keys | Track metadata | Yes | Disabled by default (`LASTFM_*`, `LISTEN_TOGETHER_SERVER`, `ADDON_AUTH_SERVER` blank `""`) | SOURCE REVIEWED |

**Evidence boundary** — No TLS-intercepting proxy body inspection was run against live third-party provider responses. This document does not claim universal privacy guarantees.

### Local follow-up for Q4

The table above is a source inventory. The previous Realme observation belongs to an earlier build. A connection on port 443 does not identify its transmitted fields. No live personal account is needed to repeat these controlled checks.

| Path | What the test observes | Limits |
|---|---|---|
| Launch update check | Real release check constructs an unauthenticated GitHub request when enabled. The disabled path returns before dispatch. Metadata redirects are disabled. | A synthetic response replaces GitHub. This does not install an APK. |
| ListenBrainz | The production now-playing builder supplies a token header and track metadata. Opt-out or a stale token blocks dispatch. | Controlled transport. No provider account or real song is used. |
| Resonance | The production builder checks opt-in, HTTPS destination, user and credential before sending. A foreign origin, sign-out or opt-out prevents use of the saved credential. | Synthetic server and simulated response. |
| Local recommendations | Controller tests switch off listening-based ranking and reject prior continuations. | Signed-in provider history and recommendations have separate controls. |
| Download recovery | One local synthetic server receives a range and a representation validator. Private staging stores the partial bytes, format identity and validator. | Provider credentials and signed media URLs are excluded from the transfer checkpoint. |
| Queued scrobbles | Source review covers account and opt-in rechecks at dispatch for Last.fm, ListenBrainz and Resonance. | Sending a request already accepted by a provider cannot be undone. |

The tests use controlled endpoints or intercept a request before it leaves the client. They do not certify all network traffic. Google sign-in, provider search, lyrics, artwork, optional add-ons, redirects outside the tested clients, and idle traffic on a physical device still need observation on this exact build for a device-wide claim. User-configured services may introduce additional destinations. Never publish request bodies or credentials in test reports.
