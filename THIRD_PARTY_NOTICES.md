# Third-Party Notices

This project is an independent open-source fork based on PixelPlayerOSS, with lossless audio streaming derived from ArchiveTune and origins in PixelPlayer.

## PixelPlayerOSS (upstream base)

Project: PixelPlayerOSS  
Repository: https://github.com/PixelPlayerHQ/PixelPlayerOSS  
Original author / maintainers: Theo Vilardo and Duhan Yağmur Delikkulak (lostf1sh)  
License: GNU General Public License v3.0 (GPL-3.0)

PixelMusic is derived from and builds upon the open-source PixelPlayerOSS project under GPL-3.0.
In compliance with GPL-3.0, the source code and all modifications remain free and open source.

-------------------------------------------------------------------------------

## PixelPlayer (original core)

Project: PixelPlayer  
Repository: https://github.com/theovilardo/PixelPlayer  
Original author/maintainer: Theo Vilardo / theovilardo  
License: MIT License, for the portions used from the MIT-licensed version of PixelPlayer

The original MIT-licensed portions remain subject to the MIT License. The
original copyright notice and permission notice are retained below.

Important: Pixel Music should only include PixelPlayer code that was obtained
while that code/version was available under the MIT License. PixelPlayer code
released only under a later proprietary license should not be imported without
written permission from the applicable rights holder.

The MIT License text below is retained as it appeared in the upstream
MIT-licensed source snapshot used for this project.

-------------------------------------------------------------------------------

MIT License

Copyright (c) 2024 [Full Name]

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

-------------------------------------------------------------------------------

## ArchiveTune (lossless streaming / Source Pool integration)

Project: ArchiveTune  
Repository: https://github.com/4nx3b/ArchiveTune  
Original author/maintainer: Rukamori (github.com/rukamori) and contributors  
License: GNU General Public License v3.0 (GPL-3.0)

The lossless-source stack under `app/src/main/java/com/unshoo/pixelmusic/data/lossless/`
(Source Pool client + AES-256-GCM feed decryption, Tidal / Qobuz / Deezer / Apple Music
stream resolvers, Deezer Blowfish-CBC decrypting DataSource, Tidal progressive-DASH
DataSource, Apple Music HLS flattening + Widevine license callback, track-matching gate,
instance health/cooldown handling), the provider sign-in screens under
`presentation/screens/lossless/`, and the background `SourceRefreshWorker` are ported from
ArchiveTune (2026) with package renames and adaptations to PixelMusic's player pipeline.
Per GPL-3.0 §4/§5 the original copyright notices are retained in the file headers.
PixelMusic itself is distributed under the GNU GPL, so the combined work stays GPL-3.0.

-------------------------------------------------------------------------------

## artwork.boidu.dev (animated album artwork & Canvas lookup)

Service: https://artwork.boidu.dev  
Repository: https://github.com/boidushya/artwork.boidu.dev  
Author: Boidushya (github.com/boidushya)  
License: none specified in the repository

PixelMusic's optional "Canvas videos" setting (off by default) calls this service's public
HTTP endpoints (`/` for Apple Music animated album covers and `/canvas` for Spotify Canvas
videos) from `data/network/canvas/CanvasApiService.kt`. No code from the repository is
included in PixelMusic. The videos it points to are served by Apple and Spotify and remain
the property of the respective artists and labels; PixelMusic only displays them.

## Mochy Music

Monochrome verification, FLAC probing and the WebView prompt are adapted from [Mochy Music 10.2.2](https://github.com/realidkroo/Mochy-Music/tree/87696b28ebad5743a01f7d333387b81ed99a32bf), Monochrome module 2.2, WebCheckRunner and WebCheckCard. Copyright Mochy Music contributors. Distributed under the [GNU GPL version 3](https://github.com/realidkroo/Mochy-Music/blob/87696b28ebad5743a01f7d333387b81ed99a32bf/LICENSE).

Apple Music sign-in and the Apple Music and Monochrome settings layouts also adapt the browser, sign-in sheet and module screen from the same Mochy Music release.

The Conductor playback protocol and session handling are adapted from [Mochy Music Monochrome 3.0](https://github.com/realidkroo/Mochy-Music/tree/f7d75568d1576f533378f37f56ab43f754df9ad6/modules/monochrome) under GPL-3.0.

## InnerTubeX

Pixel Music uses [InnerTubeX v0.11.0](https://github.com/MetrolistGroup/innertubex/tree/v0.11.0)
by the MetrolistGroup contributors for YouTube audio resolution. It is distributed
under the [GNU General Public License v3.0](https://github.com/MetrolistGroup/innertubex/blob/v0.11.0/LICENSE).

## LastWave Native

The Vision profile selection order in `VisionClient.kt` is adapted from
[LastWave Native](https://github.com/Clash-Projects/LastWave-Native/tree/e226878/app/src/main/java/com/lastwave/app/data/music)
by Clash Projects and contributors (GPL-3.0), revision `e226878`.
Pixel Music uses the published InnerTubeX profiles and its own playback budget and fallback handling.

## Monochrome provider icon

The Stream info sheet uses the [Monochrome site icon](https://monochrome.tf/assets/96.png)
to identify Monochrome as the audio provider. The icon is bundled as `ic_monochrome_provider.png`.
