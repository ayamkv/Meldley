<div align="center">
<img src="fastlane/metadata/android/en-US/images/icon.png" width="160" height="160" style="display: block; margin: 0 auto"/>
<h1>Meldley</h1>

[![Latest release](https://img.shields.io/github/v/release/ayamkv/Meldley?style=for-the-badge)](https://github.com/ayamkv/Meldley/releases/latest)
[![GitHub license](https://img.shields.io/github/license/ayamkv/Meldley?style=for-the-badge)](https://github.com/ayamkv/Meldley/blob/main/LICENSE)
[![Downloads](https://img.shields.io/github/downloads/ayamkv/Meldley/total?style=for-the-badge)](https://github.com/ayamkv/Meldley/releases)

</div>

## about

meldley is a fork of [Meld](https://github.com/FrancescoGrazioso/Meld) (based on [Metrolist](https://github.com/MetrolistGroup/Metrolist)).

it uses its own package id (`com.meldley.app`) so it can be installed alongside meld.

## planned & fork features

- **`spotify:local:` playlist support** — keep local entries in spotify playlists instead of dropping them
- **google drive audio source** — index selected drive folders with your own oauth client id and stream matched files directly
- **source priority & per-song overrides** — configure source order (local, google drive, qobuz, youtube) globally or per track, with manual file linking
- **metrolist fixes** — selective playback and android fixes cherry-picked from metrolist's `legacy` branch

## inherited features

- spotify home, search, playlists, liked songs, albums, and recommendation queues (free account, no premium required)
- optional qobuz lossless streaming with youtube music fallback
- local audio file playback, downloads, offline cache, live lyrics, discord rich presence, listen together, and android auto

## download

grab the latest apk from the [releases page](https://github.com/ayamkv/Meldley/releases) or build from source.

## building from source

requires jdk 21 and the android sdk:

```bash
./gradlew :app:assembleFossDebug
```

optional github actions secrets:
- `LASTFM_API_KEY` / `LASTFM_SECRET` — for last.fm scrobbling

## credits

- [**Meld**](https://github.com/FrancescoGrazioso/Meld) — [Francesco Grazioso](https://github.com/FrancescoGrazioso)
- [**Metrolist**](https://github.com/MetrolistGroup/Metrolist) — [Mo Agamy](https://github.com/mostafaalagamy) and contributors
- **InnerTune** — [Zion Huang](https://github.com/z-huang) · [Malopieds](https://github.com/Malopieds)
- **OuterTune** — [Davide Garberi](https://github.com/DD3Boh) · [Michael Zh](https://github.com/mikooomich)
- [**Kizzy**](https://github.com/dead8309/Kizzy) · [**Better Lyrics**](https://better-lyrics.boidu.dev) · [**SimpMusic Lyrics**](https://github.com/maxrave-dev/SimpMusic) · [**metroserver**](https://github.com/MetrolistGroup/metroserver) · [**MusicRecognizer**](https://github.com/aleksey-saenko/MusicRecognizer)

## disclaimer

this project is not affiliated with, funded, authorized, endorsed by, or associated with youtube, google llc, spotify ab, or any of their affiliates. licensed under gpl-3.0.
