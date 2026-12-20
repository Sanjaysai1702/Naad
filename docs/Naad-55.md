# Naad for Android 1.11.55

Build 55 uses the Android application ID `com.naad.app`. Install one APK over build 54. Choose the universal APK if you are unsure which CPU your phone uses. An Android prompt to uninstall the existing app is a reason to stop and check the signature. Uninstalling deletes app-private data.

## Where to find the changes

| Open | Try |
| --- | --- |
| Now playing or the song menu | Tap the heart. Signed-out likes appear in Library under Liked songs on this device. Signed-in YouTube tracks continue to use account likes. |
| Library | Open Recently deleted to restore a local playlist within 30 days. This restores its list of tracks only. Expired entries are purged when the store is loaded, accessed for recovery or changed. |
| Library → Smart playlists | Play your most frequent tracks or this week's tracks. Language groups rely on explicit tags in titles and album names. Monthly estimates count audio transfers since this update, including retries. They exclude artwork, model downloads and other traffic. |
| Playlist import | Review Spotify and JioSaavn matches before saving. Tap a row to search for a better match. The save button shows the number of missing tracks that would be skipped. |
| Locally imported playlist | Open Repair playlist to replace a track in place, add a missing song or remove an extra copy. Cancel discards the edits. This works for local YouTube imports too. |
| Playlist → Offline status | Check saved files and temporary cached tracks separately. A cache entry can be evicted. For a trip, check the saved files in airplane mode. |
| Now playing → More → Repeat A–B & bookmarks | Set A, let at least one second play, then set B. Clear stops the loop. The loop resets on track change. Bookmarks stay on this device. |
| Equalizer | Save the current settings for the active output. Switching back to a saved output reapplies its preset. Outputs reporting the same type and name share a preset. |

## Optional audio downloads

AutoMix uses 32,193,022 bytes for Beat This! and UMX-HQ. Karaoke uses 26,844,182 bytes for SCNet. Both switches default to off. The model files are excluded from the APK. The first download contacts GitHub's release hosting and runs through the existing size and SHA-256 checks. Processing runs on the device. Karaoke requires a supported 64-bit phone and a successful speed check.

See [model credits and licenses](../app/src/main/assets/audio-model-licenses.txt). No new backup service or cloud account is required. Local likes, restored lists, bookmarks and presets do not sync to other phones.

## Checks on a phone

1. Upgrade directly from build 54. Check that the library and settings remain intact.
2. Like a stream while signed out. Check the player, notification and Library. Restart and verify the heart again.
3. Import a short playlist, replace a mismatch, delete one duplicate, save, delete the playlist and restore it.
4. Interrupt an uncached stream until it stalls. Reconnect within two minutes and check the song and position. Repeat while pausing or skipping to ensure the old song stays stopped.
5. Check audio output changes, A–B repeat, bookmarks, and optional model downloads on the target device.
