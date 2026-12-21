# YouTube audio in Pixel Music

## Reference flow

The Android reference at revision `2f5b168` has a host and separately installed providers. The public tree exposes the contract. The provider implementation lives outside that tree. The pack SDK supplies module interfaces and packaging tools. The extractor itself is available from [InnerTubeX](https://github.com/MetrolistGroup/innertubex/tree/v0.11.0).

| Reference file | Responsibility | Pixel Music integration |
|---|---|---|
| `App.kt`, `PreferenceKeys.kt` | Choose modern extraction with classic fallback or classic only | Choose the playback route after existing source and quality preferences |
| `backend/CatalogBackend.kt`, `module/ByosInterfaces.kt` | Pass stream capabilities and quality to the selected provider | `data/remote/youtube/playback/InnerTubeXAudio.kt` requests direct audio that the current player can consume |
| `playback/MusicService.kt`, `Preloader.kt` | Choose the local file first, then resolve the current and next streams | `YoutubeHelper.kt` is the shared entry point for `DualPlayerEngine.kt` and `QueuePreloadManager.kt` |
| `playback/StreamCacheKeys.kt`, `ChunkedStreamDataSource.kt` | Keep incompatible formats separate and carry transport requirements | Keep the existing format-specific keys, use the headers for the exact URL, and reject unsupported transports |
| `playback/MusicService.kt` | Bound recovery and refresh failed links | `MusicService.kt` monitors progress and delegates source invalidation to the engine |
| `utils/ArtistGenres.kt`, `utils/ListeningGenres.kt`, `backend/ProviderBackends.kt` | Resolve and cache missing genres independently of audio | The sync worker uses a separate metadata path. Playback never awaits genre lookup. |

## Request path

1. Return readable local files first. Retain the configured lossless and alternate-provider order, the quality cache, and per-song serialization.
2. For ordinary YouTube playback, try visionOS 0.1, then 1.02, then automatic InnerTubeX selection within the same time limit. The Auto override skips the two forced attempts. Let the existing client resolve account-only media on fallback and handle all custom proxy requests. Do not send account cookies to the new client.
3. On an unavailable, incompatible or timed-out result, give the existing resolver the remaining time. Cancellation from a queue change cancels both. Downloads keep their own quality and transfer path.
4. Preload and playback share the selected stream. Pin its format for seeks. Never use a signed URL or request headers as a diagnostic message.
5. Treat an error from Media3 and a silent stall separately. Only recover the same active local player, track and position. Ignore Cast, local files, external providers, intentional pauses, audio focus suppression and crossfades. Stop retrying after one unsuccessful stall recovery.

## Timing and metadata

* InnerTubeX receives up to 2.4 seconds within the existing resolution budget. The emergency low-quality request runs at most once per engine lookup.
* The service samples playback every two seconds. A cold start allows 26 seconds without progress. A mid-track stall allows 12 seconds. A trickle of buffered bytes without any playhead movement has a 40-second ceiling per attempt. Thirty seconds of stable playback restores the retry allowance.
* Library sync checks cached song and artist tags before requesting missing metadata. It defers new network lookups while audio is playing or buffering and keeps the existing mobile data restriction. Genre sync never changes the selected stream.

## Playback client

Open **Settings → Developer Options → Lossless Streaming Sources → Modules → InnerTubeX** or **Settings → Playback → Streaming & Data Saving → Playback Client**. Both screens share the same saved choice. The module controls the existing YouTube source independently of the lossless switch. It does not add a second YouTube source to playback order.

* **InnerTubeX · Vision** is the default on a fresh install and whenever the module is turned on. It also handles earlier saved `INNERTUBE_X` and `VISIONOS` choices. It follows the direct profile order in [LastWave Native](https://github.com/Clash-Projects/LastWave-Native/tree/e226878/app/src/main/java/com/lastwave/app/data/music). Its `InnerTubeMusicModels.kt` and `YouTubePlaybackRequest.kt` define the profiles and order. `InnerTubeMusicApiStreamResolver.kt` falls back to automatic extraction. Pixel Music uses the matching InnerTubeX profiles `VISIONOS_0_1` and `VISIONOS` for versions 0.1 and 1.02. The first attempt allows 1.2 seconds for configuration and playback resolution. The second allows 600 ms. Both use the shared 2.4-second window. Automatic extraction excludes both attempted profiles. If that fails, the legacy resolver takes over.
* **InnerTubeX · Auto** lets the library choose profiles without forcing Vision first. It stays selected across restarts until the user changes modes or switches the module off and back on.
* **Android VR** and **Web Client** keep the classic route. The module switch is off for both. Turning it off restores the previous classic selection, or Android VR if none was saved. Changing clients invalidates future lookups without interrupting current playback.

## Device verification

On a fresh install confirm the module is on and both screens show InnerTubeX · Vision. Choose Auto and verify it survives a restart. Select Web Client in Playback and confirm the module turns off. Turn it on and check for Vision, then turn it off and check that Web Client returns. Repeat with Android VR and with lossless streaming disabled. Turn the module back on before testing playback.

Use a cold public track, a preloaded next track, a signed-in private track and a downloaded track in airplane mode. Check LOW, MEDIUM and HIGH. Compare tap-to-audio time and stalls on Wi-Fi and metered data. During buffering, seek, pause, skip, and switch to Cast. No obsolete attempt should resume audio or advance the new item. Interrupt connectivity mid-song and restore it. Check that a failed attempt preserves position, a second stall ends loading with a retryable state, and normal playback resets the retry budget. Run library sync at the same time and confirm genre requests never serialize audio resolution.
