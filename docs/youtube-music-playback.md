# YouTube Music playback in PixelMusic

## What Premium can provide

[YouTube Music Help](https://support.google.com/youtubemusic/answer/9076559?hl=en) lists High for Premium members as up to 256 kbps in Opus or AAC. [YouTube Help](https://support.google.com/youtube/answer/6308116?hl=en) explains why the source upload and the connection can limit quality. The server decides which formats it offers for the selected account and track. Neither a successful login nor one track missing a format proves subscription status.

The numeric format IDs below are observed YouTube identifiers. They can change. The [Android listener report](https://www.reddit.com/r/YoutubeMusic/comments/1dyklr6/new_high_audio_quality_format_for_premium_users/) describes format 774 on songs, 141 on some other clients, and 251 on many videos. [SimpMusic's implementation notes](https://github.com/maxrave-dev/SimpMusic/blob/dev/CLAUDE.md#L792-L793) describe using the other high-quality codec when only one is served.

| Format ID (itag) | Expected audio | PixelMusic selection |
| --- | --- | --- |
| 774 | Opus, nominal 256 kbps, variable bitrate | First choice on High |
| 141 | AAC, nominal 256 kbps | Next choice on High |
| 251, 140 and other audio formats | Standard Opus, AAC or other supported audio | Use the best usable option the response supplies if neither high format resolves |

A VBR stream can report a peak above 256,000 bits per second. Filtering by that number can discard the desired track. PixelMusic prefers a measured player bitrate, then the matching response's average or reported bitrate. The nominal value only fills missing metadata. Both Premium formats are lossy.

## What other clients show

- [ArchiveTune](https://github.com/rukamori/ArchiveTune/blob/2973fbbeb805235d159dc7e2f54c04827f8eed49/app/src/main/kotlin/moe/rukamori/archivetune/utils/YTPlayerUtils.kt#L117-L121) identifies the signed-in Music web client, `WEB_REMIX`, as a source of Premium formats. [yt-dlp](https://github.com/yt-dlp/yt-dlp/blob/master/yt_dlp/extractor/youtube/_video.py#L3105-L3114) also includes its music web client for signed-in Music URLs.
- [InnerTune](https://github.com/z-huang/InnerTune/blob/bfba5ecb16795cfc93ecce73d94ca583bcec917c/app/src/main/java/com/zionhuang/music/playback/MusicService.kt#L660-L678) considers network metering, bitrate and codec. Ranking a guest response alone cannot recover formats absent from it.
- [Metrolist users](https://github.com/MetrolistGroup/Metrolist/issues/3808) have reported receiving a standard stream despite selecting the highest quality. [Music Assistant users](https://github.com/music-assistant/support/issues/6911) have reported valid Premium sessions missing 141. The format list for each request is the useful input for playback.

## How a play request travels

1. The app restores the saved YouTube session at process startup, including when a headset or widget launches playback. A change to the login cookie or channel refreshes future queue entries. Refreshing visitor data alone does not switch accounts.
2. `DualPlayerEngine` checks local audio. `YoutubeHelper.getSongPlayerUrl` shares work for the same video with `QueuePreloadManager`. Existing downloads, explicit source choices, lossless and JioSaavn priority still apply.
3. `resolveStreamQualityPlan` preserves the configured setting alongside the network-adjusted bitrate limit. Auto remains Low on metered or recently unstable connections and below 1,000 kbps, and Medium from 1,000 through 3,499 kbps. The separate force-high setting on mobile still applies.
4. On an uncapped signed-in High request, `YouTubePlaybackPolicy` gives Music 400 ms before starting a guest lookup. An early Music success avoids that second request. An early failure starts the fallback immediately. Music can win for up to 2 seconds from the start of the YouTube lookup. These limits are tuning choices. They do not bound earlier provider checks or the time it takes the fallback to finish.
5. On uncapped signed-in Auto, Music and the configured direct resolver start together. The first usable URL wins. The direct path keeps the selected InnerTubeX profile (Vision or automatic) and its existing Android VR fallback. InnerTubeX runs anonymously and is skipped with a custom proxy. Selecting the classic Music web client skips both InnerTubeX and the initial Android VR lookup. Guest, capped, download and emergency requests keep their existing client order.
6. Only the winner supplies the format, media headers and tracking data. The player opens one media URL. Media3 pins its URL for continuing reads and separates cached bytes by video and itag. A refused Music CDN link puts that client on hold for the track for 60 seconds. The player can retry with a direct stream.
7. On stable unmetered links estimated at 3,500 kbps or better, an active 774 or 141 stream can start at 1.25 seconds of buffered audio. Recovery after a stall keeps the longer Media3 threshold.

## Verification on a device

Use a debug build with an account already signed in through PixelMusic. Choose a song known to offer 774 in YouTube Music's Stats for nerds and a second track that offers only standard formats. Use a track without a local copy and select YouTube as the provider. Keep credentials, tracking URLs and signed media URLs out of reports.

| Check | What to observe |
| --- | --- |
| Premium, High | The `PixelMusicPrint` selection line reports itag 774 when offered and resolved in time. Stream details should show Opus. A 141-only track should show AAC. |
| Auto, fast Wi-Fi | Compare the winning itag and the `PlaybackTiming` resolve and ready events. Either client may win. |
| Slow or metered Auto | Check that the existing cap is applied and a previous High URL is not reused for a new selection. |
| Seek, pause and queue advance | The active stream stays in its format. The preloaded next item starts without mixing cached bytes across itags. |
| Log out or switch account | Future tracks resolve with the new session. Check both a previously played track and an already queued one. |
| Standard account or unsupported song | A standard stream should play without a Premium claim. |

For latency comparisons, separate cold starts, warm taps and queue advances. Measure tap to first audible playback on the same device, network and songs. Compare the median and slowest runs with the previous build and count rebuffers. Unit-test virtual time verifies request ordering and deadlines only.
