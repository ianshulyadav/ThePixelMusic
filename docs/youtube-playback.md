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
2. For ordinary YouTube playback, try a bounded InnerTubeX direct audio request. Let the existing client resolve account-only media on fallback and handle all custom proxy requests. Do not send account cookies to the new client.
3. On an unavailable, incompatible or timed-out result, give the existing resolver the remaining time. Cancellation from a queue change cancels both. Downloads keep their own quality and transfer path.
4. Preload and playback share the selected stream. Pin its format for seeks. Never use a signed URL or request headers as a diagnostic message.
5. Treat an error from Media3 and a silent stall separately. Only recover the same active local player, track and position. Ignore Cast, local files, external providers, intentional pauses, audio focus suppression and crossfades. Stop retrying after one unsuccessful stall recovery.

## Timing and metadata

* InnerTubeX receives up to 2.4 seconds within the existing resolution budget. The emergency low-quality request runs at most once per engine lookup.
* The service samples playback every two seconds. A cold start allows 26 seconds without progress. A mid-track stall allows 12 seconds. A trickle of buffered bytes without any playhead movement has a 40-second ceiling per attempt. Thirty seconds of stable playback restores the retry allowance.
* Library sync checks cached song and artist tags before requesting missing metadata. It defers new network lookups while audio is playing or buffering and keeps the existing mobile data restriction. Genre sync never changes the selected stream.

## Playback client

Open **Settings → Playback → Streaming & Data Saving → Playback Client**. InnerTubeX is the default when no preference was saved. Choosing Android VR or Web Client keeps the classic flow. An existing explicit choice is retained. Changing clients invalidates future lookups without interrupting audio already playing.

## Device verification

Use a cold public track, a preloaded next track, a signed-in private track and a downloaded track in airplane mode. Check LOW, MEDIUM and HIGH. Compare tap-to-audio time and stalls on Wi-Fi and metered data. During buffering, seek, pause, skip, and switch to Cast. No obsolete attempt should resume audio or advance the new item. Interrupt connectivity mid-song and restore it. Check that a failed attempt preserves position, a second stall ends loading with a retryable state, and normal playback resets the retry budget. Run library sync at the same time and confirm genre requests never serialize audio resolution.
