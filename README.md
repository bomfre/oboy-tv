<div align="center">
  <img src="assets/brand/icon_1024.png" alt="Oboy TV" width="160" />

  <h1>Oboy TV</h1>

  <p>A media centre for your phone: your own IPTV playlists (Xtream, Stalker portals and M3U), Live TV with a guide and catch-up, films and series from your sources and addons, sports scores, and a library that remembers where you stopped.</p>
</div>

## What it does

- **Sources:** Xtream Codes, Stalker (MAC) portals and M3U playlists, combined into one Live TV list. Addons, plugins, collections and media servers are supported too.
- **Live TV:** genres, favourites, your own channel folders, now and next, a day's guide and catch-up.
- **Films and series:** details, artwork, trailers, Watch later and My list.
- **Player:** ExoPlayer or mpv, stream info, subtitles (OpenSubtitles search, AI translation with your own key), live rewind and recording, cast and screen mirroring, downloads to the folder you choose.
- **Sports:** scores from many competitions, the teams you follow on Home, kick-off and goal alerts, and the channels of your playlists that show a game.
- **Music:** charts, search and your own playlists. Full songs come from music addons you add; without one, songs play as 30-second samples.
- **Account (optional):** sign in with an email address and your sources, settings, lists and watch progress follow you to every device. Playlist logins are part of what is synced, and whoever runs the account server can read them. Without an account everything stays on the device.
- **Windows and Mac:** the same app on the desktop (it plays video through [VLC](https://www.videolan.org/vlc/), which needs to be installed).
- Oboy TV ships with no streams. You add your own sources.

## Download

Get the latest Android APK (pick arm64-v8a for most phones), Windows installer or Mac app from [Releases](../../releases/latest). The app checks this page for updates by itself.

## Build

```bash
./gradlew :androidApp:assembleFullDebug -Poboy.android.distribution=full   # Android
./gradlew :composeApp:packageMsi -Poboy.android.distribution=full          # Windows (run on Windows)
./gradlew :composeApp:packageDmg -Poboy.android.distribution=full          # macOS (run on a Mac)
```

Settings such as a TMDB key are entered in the app.

## Credits and licence

Oboy TV is built on parts of [Nuvio](https://github.com/NuvioMedia/NuvioMobile), an open-source media app by NuvioMedia, used under the GNU General Public License v3.0. The bundled streaming engines are NuvioMedia's [nuvio-engine](https://github.com/NuvioMedia/nuvio-engine) (torrents), [nuvio-usenet-engine](https://github.com/NuvioMedia/nuvio-usenet-engine) and [nuvio-libass](https://github.com/NuvioMedia/nuvio-libass), also GPL-3.0; their source code is at those links. Oboy TV is released under the same licence; see [LICENSE](LICENSE). Third-party libraries keep their own licences.
