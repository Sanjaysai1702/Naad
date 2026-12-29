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
| [ ] L2 🟠 | Custom lyrics and sharing need verification | Check import, editing, per-track offsets, persistence and sharing previews. Decode escaped punctuation and handle duet tags. | Import valid and invalid LRC, restart, edit and preview sharing without sending. |
| [ ] L3 🟠 | Multilingual rendering needs device checks | Preserve Telugu and Hindi shaping, Arabic and Hebrew direction, mixed punctuation and large fonts. | Check full-screen and preview layouts, highlighting and line wrapping. |
| [ ] L5 🟠 | Karaoke and AutoMix optional assets need review | Confirm redistribution rights, disclose download size and source, verify integrity, and support cancellation, retry and removal. | Test first use, low storage, interrupted or corrupted assets and playback with no model installed. |

## 6. Playlists, library and accounts

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [ ] B1 🟠 | Import progress and retry behavior incomplete | Keep the unified import button. Track batches, show matched and missing counts, resume safely and retain manual repairs. | Test Spotify, YouTube Music and JioSaavn links, private lists, invalid URLs, more than 50 tracks and interrupted imports. |
| [ ] B2 🟠 | Playlist song suggestions need refinement | Use playlist context, exclude existing recordings and respect write access. | Check empty, mixed and read-only playlists, add a suggestion and refresh. |
| [ ] B3 🟠 | Pinning and custom covers need verification | Preserve order and cover selection locally. Handle lost image access and avoid oversized artwork. | Pin, reorder, change cover, restart, delete and restore. |
| [ ] B4 🟠 | A library can appear missing after sign-in or a profile change | Identify ownership of device versus account playlists, history, likes and stats. Preserve existing storage keys and migrate safely. Never merge users by display name. | Test signed out, two profiles with identical names, sign-out, expired sessions and an in-place upgrade. Check data is neither hidden nor exposed to another account. |

## 7. Offline downloads and storage

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [ ] D1 🟠 | Download all may miss tracks | Process complete authorized playlists with bounded concurrency, per-track status and clear unavailable-item counts. | Compare source and saved counts across multiple pages, duplicate entries and partial failures. |
| [ ] D2 🟠 | Pause, resume and automatic retries need reliability checks | Persist progress, resume only when the source supports it, verify completion and limit retries. Honor cancellation and Wi-Fi-only rules. | Pause, kill app, reconnect, switch networks and simulate expired links. Check for partial or duplicated files. |
| [ ] D3 🟠 | Offline lyrics and cache clearing need verification | Separate permitted saved lyrics, downloads, artwork and user data from disposable cache files. | Clear cache, restart in airplane mode, play saved tracks and check lyrics, playlists and statistics. |
| [ ] D4 ⚪ | Storage quotas and import limits missing | Estimate space, enforce size and track-count limits, reserve free space and clean temporary files. Never silently remove saved songs. | Test full storage, oversized imports, simultaneous downloads and cancellation. |

## 8. Replay and statistics

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [ ] R1 🟠 | Favourite album and language reports incomplete | Aggregate by stable album and language identifiers. Preserve an unknown category and avoid double counting. | Compare with known play records, collaborations and missing metadata. |
| [ ] R2 🟠 | Listening streaks need boundary checks | Define a qualifying day and calculate local-day streaks from real playback. | Test midnight, skipped days, timezone changes and restart. |
| [ ] R3 ⚪ | Daily trends missing | Add daily time and play totals using compact on-device rollups. | Reconcile daily totals with weekly and monthly reports. |
| [ ] R4 🟠 | Podcast filtering and share cards need verification | Exclude identified podcasts from music rankings. Keep shared summaries free of private identifiers. | Test mixed histories, ties, missing artwork and share previews. |

## 9. Privacy and security

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [ ] Q1 🟠 | Permission and exported-component review incomplete | Map each permission and externally reachable component to a feature. Remove unnecessary access, request permissions when needed and preserve denial paths. | Inspect the merged release manifest. Test denial, revocation and app startup without optional grants. |
| [ ] Q2 🟠 | Authentication and credential handling need review | Review Google login, scopes, session expiry, sign-out and app-private token encryption. Scan source, history, logs and release output for private credentials. Rotate any exposed secret with owner approval. | Test revoked credentials, account switching, invalid redirects and redaction. Document remaining public client identifiers separately. |
| [ ] Q3 🟠 | Analytics and third-party tracking status uncertain | Inventory dependencies, initializers and outgoing requests. Disable unnecessary reporting and minimize metadata. | Compare first launch, idle, search, playback and sign-out with optional services disabled. |
| [ ] Q4 ⚪ | Full network audit missing | Record destination, purpose, trigger and data categories for each service using synthetic test data. Review redirects, media URLs and HTTPS enforcement. | Check idle, sign-in, search, lyrics, artwork, downloads, add-ons and updates. Document unknown traffic and limitations. |
| [ ] Q5 ⚪ | Privacy dashboard and service consent controls missing | Explain local storage and online disclosures. Allow disabling optional services and personalization without disabling basic playback. | Verify defaults, opt-in and revocation. Check that disabled services stop sending requests. |
| [ ] Q6 🟠 | Selective deletion needs verification | Allow separate removal of search history, listening history, recommendations and cache. Explain consequences before deletion. | Clear one category at a time and verify unrelated playlists, downloads and profiles survive. |

## 10. Battery and background work

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [ ] E1 🟠 | Idle battery drain unmeasured | Stop hidden animations, unnecessary playback timers and visualizers. Release wake locks and audio resources when no longer required. | Compare idle, paused, screen-off playback and notification controls against v56. Confirm background music still works. |
| [ ] E2 🟠 | Refreshes and retries may wake the phone unnecessarily | Coalesce Home, chart and library requests. Use freshness windows and bounded backoff. Respect metered networks and battery saver. | Count wakeups, network calls and transferred bytes on repeated opens, offline retries and reconnection. |

## 11. RAM, startup, performance and APK size

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [ ] M1 🟠 | Artwork and long lists can increase RAM | Decode artwork at display size, cap memory caches, release unused images, cancel obsolete requests and avoid retaining closed screens. | Compare peak and retained memory after scrolling large libraries, switching albums, rotating and returning Home. |
| [ ] M2 🟠 | AutoMix, Karaoke and audio buffers may retain memory | Reuse bounded buffers, limit preloading and dispose inactive model sessions and decoders. | Record memory before, during and after long playback, rapid skips, toggling effects and stopping playback. Check low-memory recovery. |
| [ ] M3 🟠 | Startup and interface responsiveness unmeasured | Defer nonessential setup, keep disk and network work off the UI thread and avoid repeated computations during scrolling. Preserve splash timing. | Compare cold and warm launch, time to usable Home, dropped frames and input latency. Test offline launch. |
| [ ] M4 🟠 | Unused dependencies and bundled assets need review | Inspect APK contents and dependency sizes. Remove only proven unused items. Reuse optional asset handling from L5. | Compare matching ARM64 and universal builds, installed size and first-use download cost. Check release-only crashes after shrinking. |

## 12. Branding, interface and release readiness

| ID / status | Problem | Required change and optimization | Verification |
|---|---|---|---|
| [ ] U1 🟠 | Unwanted inherited branding or links may remain | Audit visible names, translated resources, settings, notifications, widgets, errors, update notes and outbound links. Preserve legal attribution and compatibility identifiers. | Check installed APK in multiple languages and follow visible support links. Do not rename working data keys or the package ID. |
| [ ] U2 🟠 | Layout and transition coverage incomplete | Fix clipping, control positions, text scaling, safe areas, accessibility and uneven transitions while keeping the current theme. | Inspect Home, Search, Library, player, queue, lyrics, downloads, statistics, Settings and updater on compact, large and landscape screens with large text and reduced motion. |
| [ ] U3 🟠 | Extended playback and end-to-end device checks incomplete | Test real device playback with authorized media, Bluetooth, calls, sleep, background controls, low storage, interruptions and long queues. | Record device and duration, failures and recovery. Retest affected flows after fixes. |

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
