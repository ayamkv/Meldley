<div align="center">
<img src="fastlane/metadata/android/en-US/images/icon.png" width="160" height="160" style="display: block; margin: 0 auto"/>
<h1>Meldley</h1>

[![Latest release](https://img.shields.io/github/v/release/freq-lab/Meldley?style=for-the-badge)](https://github.com/freq-lab/Meldley/releases/latest)
[![GitHub license](https://img.shields.io/github/license/freq-lab/Meldley?style=for-the-badge)](https://github.com/freq-lab/Meldley/blob/main/LICENSE)
[![Downloads](https://img.shields.io/github/downloads/freq-lab/Meldley/total?style=for-the-badge)](https://github.com/freq-lab/Meldley/releases)

</div>

## about

meldley is a fork of [Meld](https://github.com/FrancescoGrazioso/Meld) 1.0 (based on [Metrolist](https://github.com/MetrolistGroup/Metrolist) KMP) for android and desktop.

it uses its own package id (`com.meldley.app`) so it can be installed alongside meld.

## fork features

- **`spotify:local:` playlist support** — keep local entries in spotify playlists and match them against on-device files instead of dropping them
- **google drive audio source** *(planned)* — index selected drive folders with your own oauth client id and stream matched files directly
- **source priority & per-song overrides** *(planned)* — configure source order globally or per track, with manual file linking

## inherited features

- spotify home, search, playlists, liked songs, albums, and recommendation queues (free account, no premium required)
- local audio file scanning and playback on android and desktop
- downloads, offline cache, live lyrics, discord rich presence, listen together, and android auto

## download

grab the latest apk from the [releases page](https://github.com/freq-lab/Meldley/releases) or build from source.

## building from source

requires jdk 21 and the android sdk:

```bash
./gradlew :androidApp:assembleDebug
```

## credits

- [**Meld**](https://github.com/FrancescoGrazioso/Meld) — [Francesco Grazioso](https://github.com/FrancescoGrazioso)
- [**Metrolist**](https://github.com/MetrolistGroup/Metrolist) — [Mo Agamy](https://github.com/mostafaalagamy) and contributors
- **InnerTune** — [Zion Huang](https://github.com/z-huang) · [Malopieds](https://github.com/Malopieds)
- **OuterTune** — [Davide Garberi](https://github.com/DD3Boh) · [Michael Zh](https://github.com/mikooomich)

## disclaimer

this project is not affiliated with, funded, authorized, endorsed by, or associated with youtube, google llc, spotify ab, or any of their affiliates. licensed under gpl-3.0.
