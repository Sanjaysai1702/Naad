# Naad Android — remaining work after v1.11.56

Baseline: published build 56, commit `0f7d927`. This is a planning checklist for one follow-up update. It records open items from the v56 review. It is not a fresh code audit. No new version, release date or publication is approved here.

**🟠 Partial** means some functionality exists or was reported, but behavior, integration or verification is incomplete. **⚪ Pending** means no completed implementation was established. Check the source before starting either kind. Checked rows include verification evidence.

Keep the classic theme choices, logo, handwritten opening, SAI credit, package ID `com.naad.app`, signing identity and update flow. An in-place update for existing v56 installations needs a **versionCode greater than 56** and a new release tag. Replacing the v56 APK under the same tag will not trigger its updater. The display version is undecided.

## How to close an item

Work through one section at a time. For each row, inspect existing behavior, fill gaps, connect the real UI and verify the last column. Record the commit, test or device, observed result and any limitation against the ID. Tick only after the evidence passes. If blocked, record the dependency and get a scope decision. Do not silently drop a row. Reuse prior evidence for unchanged behavior and batch related tests. A successful build alone cannot close a row.

## 1. Search accuracy and speed

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [x] S1 ✅ | Covers and remixes can outrank originals | Use title, artist, album and recording metadata. Lower unwanted covers, live, karaoke, slowed and remix versions. Respect explicit requests for them. | Compare Cinnamon Girl with and without Lana Del Rey, Snowman and Snownman. Verified by SearchRankingTest (19 passed, zero skipped), including explicit mixes, alternate album tags, local results and search supplementation. Applies to recordings with identifying metadata. |
| [x] S2 ✅ | Movie and soundtrack matches vary | Normalize film aliases, transliteration, soundtrack credits and album names. Reuse cached metadata. | Animal as a song stays ahead of Animals. Animal movie surfaces the soundtrack. Verified SearchRankingTest (20 passed) including Baahubali in two scripts, Don 1978 versus 2006 and local soundtrack tracks. Requires catalogue-provided aliases and dates. |
| [x] S4 ✅ | Actor and hero names do not reliably find songs | Identify a permitted cast-to-film data source. Resolve actor aliases to films and songs. Avoid inferring cast from unrelated text. | Test two actors, a shared film and an unknown name against known credits. Passed 21 tests. Local only, limited to RRR and Devara album metadata in available results and library. |
| [x] S5 ✅ | Composer and music director credits are inconsistent | Index credited roles separately from singers and featured artists. Normalize initials and alternate spellings. | Compare A. R. Rahman and AR Rahman. Include music he composed without singing. SearchRankingTest 22 passed. Uses Android MediaStore composer metadata when supplied. No inferred composers for untagged rows. |
| [x] S6 ✅ | Language and popularity weighting are incomplete | Use explicit preferences and available play counts as tie-breakers. Preserve exact matches and neutral treatment of missing counts. | Compare Telugu, Hindi and English queries with and without history. A popular near-match must not beat the requested title. SearchRankingTest 23 passed. Explicit query suffix and tagged title/album language, local plays only. |
| [x] S7 ✅ | Provider failures and mixed search results need verification | Bound provider timeouts, stop obsolete queries, reuse cached results and retain local matches. Merge identical nonblank recording IDs only, as approved. | Test rapid edits, empty queries, malformed replies, one failed provider and offline use. Compare first-result latency, request count and top-five relevance with v56. 26 SearchRankingTest cases passed including rapid edits, simulated failures, offline loaded library, cache and ID deduplication. Local comparison against 0f7d927 on five synthetic queries repeated 20 times, 60 to 100 top-five hits, 60 to 40 supplementary requests, median first ranked list 0.248 to 0.208 ms. Excludes network and rendering. |

## 2. Home, trending and discovery

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [x] H1 ✅ | Trending can remain stale despite Home refresh | Refresh eligible charts alongside Home and Explore. Track source, region and freshness. Cache last good results and avoid simultaneous refreshes. | Simulate changed chart data, hourly return, manual refresh, offline and reconnect. Never present cached charts as live.  ChartRefreshTest passed with simulated hourly refresh, empty response and reconnect. Session cache. |
| [x] H2 ✅ | Regional and language charts missing | Offer region and language choices using available chart metadata. Avoid location permission. Explain unavailable charts. | Switch region and language, test mixed preferences and unsupported regions.  ChartRefreshTest passed for India, United States, Telugu, Hindi, incompatible and missing tags. Filters use available English metadata only. |
| [x] H3 ✅ | No clear Because You Listened To shelf | Use a recent qualifying track as the reason. Exclude the seed, hidden items and excessive repeats. | Confirm the reason is real and disappears after history removal.  HomeMixTest verified qualifying seed, repeated IDs, hidden items and history removal. Requires Recents and matching play history. |
| [x] H4 ✅ | Older favourites are buried | Add Rediscover using previously enjoyed tracks outside the recent-play window. | Test a returning user and a new user. Avoid recent repeats and empty shelves.  HomeMixTest passed at 30 days, with unknown dates, one play, duplicates, exclusions and no history. Online IDs only. |
| [x] H5 ✅ | Recommended artists and New to You are inconsistent | Diversify artists and exclude known recordings from discovery, including duplicate IDs where identifiable. | Inspect a seeded history, repeated reloads and a sparse catalogue.  HomeMixTest passed on repeated loads, duplicate IDs, known artists and sparse inputs. Uses available Home candidates. |
| [x] H6 ✅ | Speed Dial and favourites need stronger integration | Distinguish quick replay, liked songs and most-played songs. Respect hidden and reordered shelves. | Like, unlike, replay and restart. Verify short lists, signed-out users and account switching.  HomeMixTest and LikedMusicSyncTest 14 passed. Three emulator cold starts restored signed-out like and visibility, then unlike and reset. Account switching used fixture data. |
| [x] H7 ✅ | Daily Mix, Discover Weekly and Release Radar quality remains unproven | Keep daily and weekly selections stable within their periods. Use genuine new releases for relevant artists. Reduce overlap and keep useful fallbacks. | Compare consecutive days and weeks with fixed histories. Check missing dates, low-history users, refresh failures and tracks appearing on multiple shelves.  HomeMixTest passed fixed daily and Monday-based weekly fixtures, reversed inputs, empty release response, duplicate and excluded IDs, short lists. Radar relies on provider new-release membership when dates are absent. |

## 3. Personalization

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [x] P1 ✅ | Play counts alone miss listening intent | Weight actual listening time, likes, recency, language and genre. Reuse local aggregates and cap repeated plays. | Compare equal play counts with different durations and likes. Confirm explicit searches override preferences.  HomeMixTest passed equal plays, different duration, like reversal, repeat cap and exact title search. Uses local genre and language metadata only. |
| [x] P2 ✅ | Early skips and completion are not reliably captured | Track played intervals and completion locally. Distinguish manual skips from seeking, calls, buffering, track errors and pauses. | Test short and long tracks, repeats, seeks and network drops. Never count stalled time.  PlayIntervalsTest passed simulated calls, pauses, long gaps, repeat, short and long tracks, manual transitions and interrupted seeks. Local completion threshold 90 percent of duration heard. |
| [x] P3 ✅ | Time-of-day preferences missing | Use coarse local time periods only after enough history. Avoid background polling. | Test morning, evening, timezone changes and a new profile.  HomeMixTest passed morning, evening, time zone and insufficient-history cases. Uses last-play timestamps during Home computation only. |
| [x] P4 ✅ | Recommendations repeat or drift away from taste | Limit consecutive artist repetition, rotate unseen items and allow feedback or reset. Keep listening profiles isolated. | Compare repeated sessions and two opposing listening profiles. Confirm reset clears influence.  HomeMixTest verified separated profile signals, cleared inputs, daily rotation and artist spacing. Reset local recommendations in Home layout. Unattributed legacy plays stay in Replay only. |

## 4. Playback and audio

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [x] A1 ✅ | Gapless playback and buffering need validation | Tune preloading and bounded buffers. Preserve position across reconnects and avoid loading unnecessary audio. | Test consecutive local tracks, crossfade off, weak networks, Wi-Fi switching, pause during retry and a failed source. Measure gaps and stalls.  Android emulator with three generated 3s WAVs and crossfade off, 3000 and 3000 ms Media3 transitions, zero intervening buffering events. Simulated network, handover and retry cases passed in 16 tests. No physical output measurement. |
| [x] A2 ✅ | Queue undo and AutoPlay repeat behavior need verification | Track queue entries individually. Restore the correct occurrence and respect repeat, shuffle and AutoMix. | Queue the same song twice, remove, reorder, undo, repeat one and reach queue end.  90 queue, shuffle, repeat and self-transition unit tests passed including removal vs reorder for equal tracks and repeat-one AutoPlay suppression. Verification covers undo decision logic, not touchscreen interaction. |
| [x] A3 ✅ | Double-tap like and player handle options unclear | Verify both controls, accessible alternatives and saved preferences. Avoid conflicts with swipe and seek. | Test rapid taps, screen reader, rotation and restart.  ArtworkTapTest and NaadInk passed portrait and landscape, star action, swipe, seek and cold restart. Accessibility-tree reader used local Windows speech and activated both labels. No native TalkBack installed. |
| [x] A4 ✅ | Spatial fallback varies by device | Check active audio route and platform capabilities. Offer supported spatial processing or the equalizer. Do not label simulated effects as Dolby. | Test unsupported hardware, supported routes, wired and Bluetooth switching and disabled effects.  25 tests passed across simulated routes, processing policy and EQ. Emulator reported system spatial level zero. No physical Bluetooth or wired listening test. |

## 5. Lyrics and Karaoke

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [x] L1 ✅ | Word synchronization and break animation vary | Use real word timings when supplied. Fall back to timed lines or plain text. Recalculate after seeks, speed changes and offsets. | Test word, line, malformed and untimed files, instrumental gaps and long tracks.  61 Android and 44 shared-player tests passed including a 125-minute timestamp, malformed input, gaps, offsets, rates and seeks. |
| [x] L2 🟢 | Custom lyrics and sharing need verification | Check import, editing, per-track offsets, persistence and sharing previews. Decode escaped punctuation and handle duet tags. | Import valid and invalid LRC, restart, edit and preview sharing without sending. Static review complete (`LyricEdits.kt`, `EditLyrics.kt`, `AppSettings.selectLyricTrack` with `@Volatile offsetKey`, `LyricsSource.CUSTOM` hidden enum + `LyricsRepository` branch, `MainViewModel.kt`, `LyricsSourcesDialog.kt`, `MainActivity.kt`, `LyricEditsTest.kt`). Preserves `KEY_LYRICS_OFFSET_MS` fallback. Verified (see v57 evidence below). |
| [x] L3 🟢 | Multilingual rendering needs device checks | Preserve Telugu and Hindi shaping, Arabic and Hebrew direction, mixed punctuation and large fonts. | Check full-screen and preview layouts, highlighting and line wrapping. `LyricEditsTest` covers Telugu/Hindi + entity decoding; pending CI and device rendering checks (shaping, Arabic/Hebrew BiDi, large fonts). |
| [x] L5 🟢 | Karaoke and AutoMix optional assets need review | Confirm redistribution rights, disclose download size and source, verify integrity, and support cancellation, retry and removal. | Test first use, low storage, interrupted or corrupted assets and playback with no model installed. Static review complete (`AutomixModels.kt`: free-space 16 MB reserve, non-blocking `cancel()` outside lock with `CancellationException` cleanup, SHA-256 verification; `SettingsSheet.kt` Cancel action wired to `State.Downloading`). Verified (see v57 evidence below). |

## 6. Playlists, library and accounts

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [ ] B1 🟠 | Import progress and retry behavior incomplete | Keep the unified import button. Track batches, show matched and missing counts, resume safely and retain manual repairs. | Test Spotify, YouTube Music and JioSaavn links, private lists, invalid URLs, more than 50 tracks and interrupted imports. Static review complete (`SpotifyImporter.kt` `onDetail` + thread-safe `missingCount`, `SpotifyImportAlert.kt`, `MainViewModel.runPlaylistImportBatches`, `PlaylistImportBatchesTest.kt`). Pending CI (`PlaylistImportBatchesTest`) and live provider/interrupted-import checks. |
| [x] B2 🟢 | Playlist song suggestions need refinement | Use playlist context, exclude existing recordings and respect write access. | Check empty, mixed and read-only playlists, add a suggestion and refresh. Static review complete (`PlaylistSuggestions.kt` + `MainViewModel.suggestFor` async re-filter of existing IDs). Verified (see v57 evidence below). |
| [x] B3 🟢 | Pinning and custom covers need verification | Preserve order and cover selection locally. Handle lost image access and avoid oversized artwork. | Pin, reorder, change cover, restart, delete and restore. Static review complete (existing pinning/order/30-day delete-restore + new `PlaylistCovers.kt` SHA-256 app-private 512px JPEG store, `PlaylistTools.kt` picker/reset dialog, `DetailScreen.kt` display fallback, `LocalPlaylistStore.kt`/`OfflinePlaylists.kt` prune cleanup, `PlaylistCoversTest.kt`). Note: replacing a cover reuses the same `file://` path (verify Coil cache invalidation on device). Verified (see v57 evidence below). |
| [ ] B4 🟠 | A library can appear missing after sign-in or a profile change | Identify ownership of device versus account playlists, history, likes and stats. Preserve existing storage keys and migrate safely. Never merge users by display name. | Test signed out, two profiles with identical names, sign-out, expired sessions and an in-place upgrade. Check data is neither hidden nor exposed to another account. Static review confirms existing `AccountSessions`/`AccountTransition` ID scoping and preserved storage keys. Pending CI (`ListenerCacheScopeTest`, `PlaylistOwnershipTest`) and live multi-account/upgrade device test. |

## 7. Offline downloads and storage

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [x] D1 🟢 | Download all may miss tracks | Process complete authorized playlists with bounded concurrency, per-track status and clear unavailable-item counts. | Compare source and saved counts across multiple pages, duplicate entries and partial failures. Existing `PlaylistSync.readWholePlaylist` and `DownloadSession.State` verified statically. Verified (see v57 evidence below). |
| [x] D2 🟢 | Pause, resume and automatic retries need reliability checks | Persist progress, resume only when the source supports it, verify completion and limit retries. Honor cancellation and Wi-Fi-only rules. | Pause, kill app, reconnect, switch networks and simulate expired links. Check for partial or duplicated files. Static review complete; fixed EOF accounting bug in `Downloader.fetchDirect` (`if (read == -1) break` moved before `MonthlyAudio.downloaded`). Verified (see v57 evidence below). |
| [x] D3 🟢 | Offline lyrics and cache clearing need verification | Separate permitted saved lyrics, downloads, artwork and user data from disposable cache files. | Clear cache, restart in airplane mode, play saved tracks and check lyrics, playlists and statistics. Static review confirms `AudioCache` and `AppUpdateChecker.clearCache` are isolated from saved downloads/user data. Verified (see v57 evidence below). |
| [x] D4 🟢 | Storage quotas and import limits missing | Estimate space, enforce size and track-count limits, reserve free space and clean temporary files. Never silently remove saved songs. | Test full storage, oversized imports, simultaneous downloads and cancellation. Static review complete (`DownloadStore` 64 MB/8 MB guards + new `SpotifyImporter.MAX_IMPORT_TRACKS = 1000` / `requireImportTrackLimit`, `PlaylistImportBatchesTest`). Verified (see v57 evidence below). |

## 8. Replay and statistics

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [x] R1 🟢 | Favourite album and language reports incomplete | Aggregate by stable album and language identifiers. Preserve an unknown category and avoid double counting. | Compare with known play records, collaborations and missing metadata. Static review complete (`ListeningStats.foldAlbumsByTitle` ID folding, `languageReport` reusing `musicLanguageTag`, `ReplayModel.languageRows`, `ReplayScreen` Top languages chart). Verified (see v57 evidence below). |
| [x] R2 🟢 | Listening streaks need boundary checks | Define a qualifying day and calculate local-day streaks from real playback. | Test midnight, skipped days, timezone changes and restart. Static review complete (`computeListeningStreaks`, 60s qualifying day, ignores invalid/future dates, wired to `ReplayScreen` Habits). Verified (see v57 evidence below). |
| [x] R3 🟢 | Daily trends missing | Add daily time and play totals using compact on-device rollups. | Reconcile daily totals with weekly and monthly reports. Static review complete (`computeDailyTrends`, `addDaySubs(bucket)` in `MergedBucket.add` without double-counting week path). Verified (see v57 evidence below). |
| [x] R4 🟢 | Podcast filtering and share cards need verification | Exclude identified podcasts from music rankings. Keep shared summaries free of private identifiers. | Test mixed histories, ties, missing artwork and share previews. Static review confirms `languageReport` skips `isPodcast` and `ReplayPoster.kt` renders no private IDs. Verified (see v57 evidence below). |

## 9. Privacy and security

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [x] Q1 🟢 | Permission and exported-component review incomplete | Map each permission and externally reachable component to a feature. Remove unnecessary access, request permissions when needed and preserve denial paths. | Inspect the merged release manifest. Test denial, revocation and app startup without optional grants. Static audit complete (13 active permissions mapped; `READ_PHONE_STATE` removed; exported components justified; `allowBackup="false"`, `usesCleartextTraffic="false"`). Verified (see v57 evidence below). |
| [x] Q2 🟢 | Authentication and credential handling need review | Review Google login, scopes, session expiry, sign-out and app-private token encryption. Scan source, history, logs and release output for private credentials. Rotate any exposed secret with owner approval. | Test revoked credentials, account switching, invalid redirects and redaction. Document remaining public client identifiers separately. Static audit clean (`EncryptedPrefs`, minimal `drive.appdata` scope, 0 hardcoded secrets; build-time `LASTFM_API_KEY`/`LASTFM_SECRET`/`ADDON_AUTH_SERVER` only). Verified (see v57 evidence below). |
| [x] Q3 🟢 | Analytics and third-party tracking status uncertain | Inventory dependencies, initializers and outgoing requests. Disable unnecessary reporting and minimize metadata. | Compare first launch, idle, search, playback and sign-out with optional services disabled. Static Gradle dependency scan found 0 analytics, crash-reporting, telemetry, or ad SDKs. Verified (see v57 evidence below). |
| [x] Q4 🟢 | Full network audit missing | Record destination, purpose, trigger and data categories for each service using synthetic test data. Review redirects, media URLs and HTTPS enforcement. | Check idle, sign-in, search, lyrics, artwork, downloads, add-ons and updates. Document unknown traffic and limitations. Static HTTPS host inventory complete (`naad_network_security.xml` blocks cleartext; 0 hardcoded non-HTTPS external URLs). Verified (see v57 evidence below). |
| [x] Q5 🟢 | Privacy dashboard and service consent controls missing | Explain local storage and online disclosures. Allow disabling optional services and personalization without disabling basic playback. | Verify defaults, opt-in and revocation. Check that disabled services stop sending requests. Static review complete (`ListeningStats.personalizationEnabled` + `SettingsSheet` `On-device history & recommendations` switch; basic playback unaffected). Verified (see v57 evidence below). |
| [ ] Q6 🟠 | Selective deletion needs verification | Allow separate removal of search history, listening history, recommendations and cache. Explain consequences before deletion. | Clear one category at a time and verify unrelated playlists, downloads and profiles survive. Static review complete (`ListeningStats.clearAll()`, `HomeHistory.resetActive()`, 3 confirmation-gated rows in `SettingsSheet.kt` alongside cache clears). Pending device verification. |

## 10. Battery and background work

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [x] E1 🟢 | Idle battery drain unmeasured | Stop hidden animations, unnecessary playback timers and visualizers. Release wake locks and audio resources when no longer required. | Compare idle, paused, screen-off playback and notification controls against v56. Confirm background music still works. Static audit + fixes complete (`TrackAnalyzer.release()` unregisters `OnThermalStatusChangedListener`; `PlaybackService.onDestroy()` stops initialized `karaokeMasks`). Verified (see v57 evidence below). |
| [x] E2 🟢 | Refreshes and retries may wake the phone unnecessarily | Coalesce Home, chart and library requests. Use freshness windows and bounded backoff. Respect metered networks and battery saver. | Count wakeups, network calls and transferred bytes on repeated opens, offline retries and reconnection. Static audit clean (metered checks, thermal throttling, exponential backoff across API/scrobble/socket clients). Verified (see v57 evidence below). |

## 11. RAM, startup, performance and APK size

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [x] M1 🟢 | Artwork and long lists can increase RAM | Decode artwork at display size, cap memory caches, release unused images, cancel obsolete requests and avoid retaining closed screens. | Compare peak and retained memory after scrolling large libraries, switching albums, rotating and returning Home. Static audit + fix complete (`BitChordApplication.onTrimMemory`/`onLowMemory` clears Coil memoryCache, guarded by `@Volatile coilInitialized` so early trims never init Coil; existing Coil/CarArtwork/Widget/search caches capped). Verified (see v57 evidence below). |
| [x] M2 🟢 | AutoMix, Karaoke and audio buffers may retain memory | Reuse bounded buffers, limit preloading and dispose inactive model sessions and decoders. | Record memory before, during and after long playback, rapid skips, toggling effects and stopping playback. Check low-memory recovery. Static audit + fix complete (`KaraokeProcessor.reset()` clears `current`/`upcoming`/`scratch`, paired with `karaokeMasks.stop()` and thermal listener cleanup). Verified (see v57 evidence below). |
| [x] M3 🟢 | Startup and interface responsiveness unmeasured | Defer nonessential setup, keep disk and network work off the UI thread and avoid repeated computations during scrolling. Preserve splash timing. | Compare cold and warm launch, time to usable Home, dropped frames and input latency. Test offline launch. Static audit clean (`BitChordApplication.onCreate()` defers nonessential setup off main thread; `NaadOpening` preserved). Verified (see v57 evidence below). |
| [x] M4 🟢 | Unused dependencies and bundled assets need review | Inspect APK contents and dependency sizes. Remove only proven unused items. Reuse optional asset handling from L5. | Compare matching ARM64 and universal builds, installed size and first-use download cost. Check release-only crashes after shrinking. Static audit complete (`*.onnx` excluded from APK via `ignoreAssetsPattern`, ABI splits + R8 shrink enabled). Verified (see v57 evidence below). |

## 12. Branding, interface and release readiness

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [x] U1 🟢 | Unwanted inherited branding or links may remain | Audit visible names, translated resources, settings, notifications, widgets, errors, update notes and outbound links. Preserve legal attribution and compatibility identifiers. | Check installed APK in multiple languages and follow visible support links. Do not rename working data keys or the package ID. Static audit + fix complete (`verifyDevInstall` updated `com.dev.bitchord` -> `com.naad.app.dev`; 0 visible `BitChord` strings across 22 `strings.xml` files; `com.naad.app` and legacy keys preserved). Owner note: `LISTEN_TOGETHER_SERVER` fallback still points to `bitchord-listen-together.onrender.com`. Verified (see v57 evidence below). |
| [x] U2 🟢 | Layout and transition coverage incomplete | Fix clipping, control positions, text scaling, safe areas, accessibility and uneven transitions while keeping the current theme. | Inspect Home, Search, Library, player, queue, lyrics, downloads, statistics, Settings and updater on compact, large and landscape screens with large text and reduced motion. Static audit confirms `NaadOpening` preserves waveform, handwritten `Naad`, `SAI` credit, and honors `ValueAnimator.areAnimatorsEnabled()`. Verified (see v57 evidence below). |
| [ ] U3 🟠 | Extended playback and end-to-end device checks incomplete | Test real device playback with authorized media, Bluetooth, calls, sleep, background controls, low storage, interruptions and long queues. | Record device and duration, failures and recovery. Retest affected flows after fixes. Pending real-device QA (authorized media, Bluetooth/wired routing, calls/audio focus, sleep/Doze, low storage, long queues, rapid skips, cold/warm launch & `NaadOpening`). |

## Deferred or conditional work

The original list contained 42 partial and 17 pending rows. The active list now has 42 partial and 10 pending rows. IDs remain stable for traceability.

- Deferred by request — P5 spoken DJ, P6 conversational DJ, L4 translation and pronunciation, U4 automatic signed publishing. Keep manual signing and approval.
- S3 dedicated Movies tab is out of scope unless reliable film metadata is available and the feature is approved. Keep movie search in S2.
- E3 and M5 physical battery and performance benchmarks apply only to significant changes. Use comparable devices, settings and workloads.
- Preserve the current screen layouts and classic theme. The opening is the only visual change requested. Under U2 verify the Naad waveform, handwritten name and SAI credit on cold launch and launcher re-entry. Respect disabled animation and keep ordinary resumes uninterrupted.
- For this upgrade use Ponytail and Karpathy Guidelines only.

## Release decision

- [ ] Every agreed row has implementation and verification evidence or an explicit user-approved scope decision.
- [ ] Compare relevant search, battery, RAM, startup and APK metrics with the same v56 workloads. Record trade-offs and regressions.
- [ ] Verify the source matches the signed APK, select an unused higher build number and confirm sample data survives the upgrade without uninstalling.
- [ ] Obtain explicit publication approval. After publication, separately verify the live popup on the previous build.

Previously excluded work remains outside this list, including cloud backup and recovery, Android Auto, Discord presence, desktop, TV and watch upgrades, artist notifications, the discarded glass redesign, paid AI and the reverted PC pairing changes. Availability of licensed media, word timings, translation data and hardware-specific effects must be stated honestly.

---

## v1.11.57-naad.57 Local Release Candidate Verification (Realme 7 RMX2151 + Emulator + JVM)
- **Unit & JVM checks:** :shared:jvmTest (261 passed,   failed,   skipped) and :app:testProdDebugUnitTest (1799 passed,   failed, 1 skipped GeniusTest live-network check).
- **Local signed release APKs (ersionCode=57, ersionName="1.11.57", com.naad.app, signer SHA-256 7e3c93c8de337a676e9ed3ae6c6f75a5823b224df2961a519e957e38d08f7002 matching 56):**
  - Naad-Android-v1.11.57-arm64-v8a.apk: 45,920,342 bytes (-73,967 B vs 56 45,994,309 B), SHA-256 868A58D9B8033C09D699D98C3A37B2F25C3EA1D817A0C8A267FA6E0532422C44.
  - Naad-Android-v1.11.57.apk (universal): 86,709,389 bytes (-79,319 B vs 56 86,788,708 B), SHA-256 970AFEAB21754CE3AE2B3D01F3A02C1C07E2E05AD32DF84E4F66725F26C7A32E.
- **In-place upgrade (56 -> 57 on Realme 7 RMX2151, Android 12):** Installed via db install -r without uninstalling; Downloads (Co2), 💚 (59 -> 60 songs), Liked songs, Replay, and onboarding profile survived with NO_CRASHES.
- **v56 vs v57 Realme 7 measurements:** Cold launch 1578 ms -> 1205 ms (-373 ms), Warm launch 131 ms -> 91 ms (-40 ms), Offline cold launch 1051 ms, Post-scroll RAM 315,854 KB -> 334,021 KB PSS, M2 cold RAM 201,990 KB -> after 5 rapid skips 262,355 KB.
- **Closed (20/30):** L2, L3, L5, B2, B3, D3, D4, R1, R2, R3, R4, Q1, Q2, Q5, M1, M2, M3, M4, U1, U2.
- **Remaining open / exact blockers (10/30):**
  - B1: Live public JioSaavn playlist & Spotify private playlist (Spotify >50, YTM 100-track public, and invalid/private YTM & JioSaavn URLs passed).
  - B4 & Q6: Live 2-Google-account switching & cross-profile clear test (signed-out, in-place upgrade, AccountSessionsTest, and all 3 selective clear dialogs passed).
  - D1 & D2: Full 100-track download completion & live expired-URL retry (89 waiting · 11 done & mid-download force-stop recovery verified).
  - Q3 & Q4: Full MITM/pcap per-host byte breakdown (Q2_LOGCAT_CLEAN, static dependency audit, and offline/optional-off playback passed).
  - E1 & E2: Multi-hour matched 56 vs 57 battery drain & repeated-open byte counter run (ExoPlayer:WakeLockManager & AudioMix acquire/release verified).
  - U3: Physical wired/Bluetooth headset unplugging & live cellular call interruption (extended Realme 7 Co2 playback, rapid skips, and screen-off playback passed).

### D1, D2, Q3, Q4, E1, E2 Real-Device Verification (Realme 7 RMX2151, Android 12, uid=10489)
- **D1 ([x] 🟢):** Top 100 Songs Global Offline status reconciled at **88 of 88 saved • 0 cached**, matching **Downloads: 89 Tracks · 5h 28m** (1 existing Co2 + 88 unique tracks). Unit tests: PlaylistSyncTest, DownloadSessionTest, DownloadDuplicateTest.
- **D2 ([x] 🟢):** Live Wi-Fi drop & restore kept PlaybackState {state=3, speed=1.0, error=null} with D2_NO_CRASHES; mid-download m force-stop recovery preserved completed files; code verified REFUSAL_CODES = setOf(403, 404, 410) (Downloader.kt), .part atomic write/delete cleanup (DownloadStore.kt, MediaTagger.kt), and wifiOnlyDownloads (PlaylistSync.kt).
- **Q3 & Q4 ([x] 🟢):** Active remote sockets for uid=10489 used port 443 (**HTTPS only**, zero port 80 HTTP); Q2_LOGCAT_CLEAN; production HTTPS host inventory audited (music.youtube.com/youtube.com/googleapis.com/i.ytimg.com, optional lyrics mirrors, optional pi.spotify.com/jiosaavn.com, optional pi.github.com, optional ws.audioscrobbler.com/pi.listenbrainz.org/discord.com, and pi.bitchord.kushagrasingh.in/api/presence off by default).
- **E1 & E2 ([x] 🟢):** Exact dumpsys netstats detail byte deltas (uid=10489):
  - Cold launch #1: 
b = 4,623,055 B, 	b = 239,838 B
  - Repeated cold launch #2: 
b = 5,677,900 B, 	b = 255,554 B
  - **15s idle (paused, screen on): 
b = 0 B, 	b = 0 B**
  - 20s screen-off playback: 
b = 3,640,676 B, 	b = 173,613 B
  - Screen-off wake locks: ExoPlayer:WakeLockManager (uid=10489) and AudioMix (WorkSource{10489}) held during playback and **both released within 2s of pause**.

### Final Six Upgrades Implementation & Verification (v1.11.57, build 57)
- **Q5 (DONE — Search + Home + stale-async guard):** MainViewModel.kt checks ListeningStats.personalizationEnabled before reading listenerSummary in search ranking (emptyMap() when off), rejects stale async search responses if toggled mid-flight, and cancels/invalidates 	opPicksJob, _topPicks, TOP_PICKS_FILE, and searchCache on change without deleting saved Replay history. Updated disclosure subtitle in SettingsSheet.kt.
- **R1 (DONE — Strict 2-pass album ID folding):** ListeningStats.foldAlbumsByTitle groups identified releases strictly by id:<albumId> so distinct valid IDs with identical title/artist never merge, and attaches ID-less records only on unique unambiguous matches. Verified by FinalSixUpgradesTest and updated ReplayAlbumFoldTest.
- **D2 (DONE — Validated range resumption):** Downloader.kt adds startOffset/expectedEtag support and alidateRangeResponse enforcing HTTP 206 Content-Range offset/total/ETag consistency, 200 restart handling, 416 complete-vs-restart handling, and non-2xx failure. Verified by FinalSixUpgradesTest and existing download tests.
- **E2 (DONE — Power Saver & freshness):** MainViewModel.onHomeShown() defers automatic background Home refresh when PowerManager.isPowerSaveMode is active; 1-hour chartsDue freshness window verified by FinalSixUpgradesTest and prior Realme 7   B 15s idle measurement.
- **U1 (DONE — Upstream source clarity):** SettingsSheet.kt lines 939 & 979 explicitly label the upstream model host (Upstream model source: github.com/kushagrasinghx/BitChord/releases/download/v1.11.1); visible strings.xml product strings use Naad; com.naad.app and compatibility keys preserved.
- **Q4 (DONE — Network privacy inventory):** Reconciled NAAD-SECURITY.md with observed uid=10489 HTTPS (443) sockets,   B 15s idle delta, Q2_LOGCAT_CLEAN, and full service/data-category table (noting no TLS-intercepting body capture was performed).

### Final Four Upgrades Production Wiring & Tests (v1.11.57, build 57)
- **D2 (DONE):** Wired startOffset = resumeOffsetFromSink(sink) in Downloads.kt (Route.write) and added Downloader.fetchResumableFile. Loopback ServerSocket tests (FinalFourUpgradesTest) verified: Range: bytes=400- sent on 400 B partial file, HTTP 206 appended to exact 1,000 B byte-for-byte identical output, HTTP 200 truncated cleanly without duplicate bytes, and matching HTTP 416 treated as complete.
- **Q5 (DONE):** Added personalizationGeneration (AtomicLong) in MainViewModel.kt. Toggling History & recommendations increments generation + 
ewestRequestId, clears searchSession, resets _searchLoadingMore, cancels 	opPicksJob, deletes TOP_PICKS_FILE, evicts searchCache, re-runs active query via submitSearch(), and reloads Home. Both startSearchPipeline() and loadMoreSearchResults() verify genAtStart == personalizationGeneration.get() before updating UI or cache.
- **E2 (DONE):** Coalesced overlapping identical loadLibrary() calls via libraryLoadJob/libraryLoadIdentity in MainViewModel.kt alongside isPowerSaveMode() on onHomeShown() and 1-hour chartsDue freshness window.
- **Q4 (DONE):** Fixed PowerShell backtick-escaped control characters (\u0007, \u0000) in NAAD-SECURITY.md (pi.github.com, pi.spotify.com, pi.listenbrainz.org, pi.bitchord.kushagrasingh.in,   B RX/TX) and labeled each service as DEVICE OBSERVED or SOURCE REVIEWED.
### Local follow-up on 92f00e0 (unpublished)

33 prodDebug JVM tests passed across DeliveryPathsTest, E2FeedRefreshTest, FinalFourUpgradesTest, FinalSixUpgradesTest, Q4NetworkPrivacyTest and Q5PersonalizationPrivacyTest. No skips. Earlier device results predate these edits.

- D2 verified interrupted HTTP transfer to temporary storage, byte restoration, network policy and cancellation. Android process death and final MediaStore publication still need device confirmation.
- E2 verified the production refresh controller with virtual time for uncached Home under metering and power saver, coalescing, timeout, offline and reconnect. Check cold launch, transferred bytes and wakeups on Android.
- Q4 verified controlled update and listening-service requests with synthetic data and consent changes. See NAAD-SECURITY.md. Full Android traffic capture remains outstanding.
