<div align="center">

# NuvexTube

**YouTube on your own terms — and everything runs on your device.**

No account, no Google sign-in, no tracking. The app talks to YouTube directly, keeps your
subscriptions, history and playlists on the device, and works out recommendations there too.

Developed by **Jahseh** ([@jahseh_hc](https://instagram.com/jahseh_hc)) ·
Support on [WhatsApp](https://wa.me/51935040872) ·
Website and updates: **[www.codebuds.site](https://www.codebuds.site)**

</div>

## Disclaimer

> [!CAUTION]
> **NuvexTube is independent, free, open-source software. It is not affiliated with, endorsed by or sponsored by YouTube or Google.** "YouTube" is a trademark of Google LLC.
>
> - NuvexTube does not host, store or distribute any videos. They come straight from YouTube to your own device.
> - **Downloaded videos are for your own personal viewing.** Their copyright belongs to their owners. If you share, upload, sell or otherwise distribute them, that is entirely your own responsibility, and the authors are not liable for it.
> - It is provided "as is", without warranty of any kind, as the license says. The authors and contributors are not responsible for how it is used or for anything that results from using it.
> - You are responsible for using it in line with the laws where you live and the terms of the services you connect to.
> - The app talks only to YouTube (for videos) and, if you connect one, your own server. It also fetches one small public file with the list of YouTube clients it uses (switch it off in Settings → About → *Check for updates*).

## What it does

- **Offline downloads** — save a video in the quality you pick and watch it without internet
  (Library → Downloads). Nothing is converted: the app keeps YouTube's own files.
- **Android TV / Google TV** — the Android APK runs on TVs too: it shows on the TV's home screen
  and the remote moves a highlighted selection from card to card.
- **Home that learns on your device** — built from videos related to what you watched, new uploads
  from your subscriptions and the topics you like. Settings shows what it learned and lets you
  change or wipe it.
- **Subscriptions without an account** — from each channel's public feed. Import from YouTube
  (Google Takeout), NewPipe, FreeTube, Invidious or OPML.
- **A real player** — adaptive quality up to 4K/8K, captions, chapters, SponsorBlock, picture-in-picture,
  background playback and Android Auto.
- **Focus tools** — calm mode, hide Shorts, comments, related videos or thumbnails; AMOLED black theme.

One set of Kotlin sources (`common/src`) is compiled by the Android app with Jetpack Compose and by
the desktop app with Compose for Desktop. Only the player differs — ExoPlayer (Media3) on Android,
libmpv on Windows, macOS and Linux.

## Updates

New versions are announced at **[www.codebuds.site](https://www.codebuds.site)**
(Settings → About → *Check now* opens it). The app does not look for releases by itself.

## Build

JDK 17+ and the Android SDK (`ANDROID_HOME`, or `sdk.dir` in `local.properties`).

```sh
./gradlew assembleDebug                # android/build/outputs/apk/debug
./gradlew :android:assembleRelease     # android/build/outputs/apk/release
./gradlew :desktop:run                 # needs libmpv-2.dll in desktop/resources/windows
./gradlew :desktop:packageMsi          # needs a JDK with jpackage
```

Release signing reads `NUVEXTUBE_KEYSTORE`, `NUVEXTUBE_KEYSTORE_PASSWORD`, `NUVEXTUBE_KEY_ALIAS` and
`NUVEXTUBE_KEY_PASSWORD`; without them the APK is signed with the debug key.

## Contact

- Developer: Jahseh — [@jahseh_hc on Instagram](https://instagram.com/jahseh_hc)
- Support: WhatsApp [+51 935 040 872](https://wa.me/51935040872)
- Web: [www.codebuds.site](https://www.codebuds.site)

## License

GPL-3.0. NuvexTube is based on open-source software released under the GPL-3.0; if you distribute
it, you must keep it under the same license and make its source code available.

The Pretendard font the apps use (`common/fonts`) is copyright (c) 2021 Kil Hyung-jin
(https://github.com/orioncactus/pretendard), under the SIL Open Font License 1.1: see
`common/fonts/Pretendard-OFL.txt`, which also ships inside the apps next to the font.
