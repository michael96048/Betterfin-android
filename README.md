# Betterfin

Betterfin is an independent Android app for phones and tablets. Point it at a Jellyfin server you host, browse movies and TV, and play them with Betterfin’s watch-state, search, playlist, and home-screen tools.

Current version: **v0.9.20**

The application id is `com.betterfin.android`, so Betterfin installs alongside other clients on the same device.

Betterfin requires Jellyfin server version 12.0 or higher. Betterfin itself does not contain any media.

## Features

- Native phone and tablet interface built on Findroid’s Kotlin, Compose, and Media3/ExoPlayer playback
- Server connection, authentication, library browsing, and offline downloads
- **Remove from Continue Watching / Next Up** without marking an item watched
- **Smart Continue Watching jump prompt** when starting an episode away from the current spot
- **Fast, forgiving Movies and TV search** with an on-device title cache, punctuation-tolerant matching, and voice search
- **Show-Shuffle playlists** with equal odds per show, Season 0 skipped, a 30-day local cooldown, and isolated watch state. A finished shuffled episode is marked played; an unfinished one keeps its previous watched state. Returning to the same shuffle can resume that unfinished episode from the shuffle’s own local position
- **Watch Later** using the existing server playlist, shown as Watch Later in the app
- **One-click series rewatch reset**
- **Session-only Auto Quality** that steps bitrate down after repeated stalls
- **Recommended For You** using stock Jellyfin APIs
- **Skip Intro / Skip Credits** from the Jellyfin Media Segments API
- **Who's watching?** profile switcher with optional 4-digit PINs
- **Customizable Home rows**
- **In-app feedback** with Problem and Feature reports
- **Download quality picker** with Original and transcoded 1080p/720p/480p tiers
- **Player audio language badge** and overflow playback options
- **7-day free trial** and Friends & Family unlock codes (`BF-XXXX-XXXX`)
- **Play Trailer**, Parents Guide, and Rotten Tomatoes scores on details screens
- **CAM / low-quality movie banner** with upgrade reminders
- **Separate Anime and Animation** genre filters
- **Unified Continue Watching** row that includes Next Up
- **Low Bandwidth Mode** and automatic sanitized error reports, on by default during beta

## Privacy and Terms

Betterfin ships with no personal server URL or credentials. Automatic error reports are on by default during the beta and can be turned off in Betterfin Settings, on the same page as Feedback & Crash Reports. Those reports are sanitized so they do not include server addresses, usernames, passwords or tokens, IP addresses, or watch history, and they are sent to the Betterfin API, a Cloudflare Worker. Betterfin otherwise talks only to your own Jellyfin server, except for optional feedback and anonymous trial or unlock checks. Details are in [PRIVACY.md](PRIVACY.md). Usage terms are in [TERMS.md](TERMS.md).

## Building

Install JDK 17 and the Android SDK, then:

```shell
./gradlew test assembleLibreRelease
```

Release APKs are written to `app/phone/build/outputs/apk/libre/release/`.

## License and attribution

Betterfin is a fork of [Findroid](https://github.com/jarnedemeulemeester/findroid) by [jarnedemeulemeester](https://github.com/jarnedemeulemeester) (GPL-3.0). The original Findroid copyright notices remain in the source files, and the GPL-3.0 license text is in [LICENSE](LICENSE).

Findroid is Copyright (C) Jarne Demeulemeester and Findroid contributors.

Betterfin is an independent, unofficial third-party app. It is not affiliated with, endorsed by, or sponsored by the Jellyfin project. Jellyfin is used only to describe server compatibility. Each user connects to a media server they configure at runtime. This repository does not ship a server URL, credentials, or personal library data.
