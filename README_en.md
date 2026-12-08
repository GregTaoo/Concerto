<div align="center">
  <img src="docs/header.png" alt="Concerto" width="100%">
  <h1>Concerto</h1>
  <p><b>An in-game music player for Minecraft, with synchronized listening rooms and a server-wide request queue.</b></p>
  <p>
    <a href="https://modrinth.com/mod/A0VZd1kW"><img src="https://img.shields.io/modrinth/dt/A0VZd1kW?logo=modrinth&label=Modrinth" alt="Modrinth Downloads"></a>
    <a href="https://github.com/GregTaoo/Concerto/releases"><img src="https://img.shields.io/github/v/release/GregTaoo/Concerto?logo=github&label=Release" alt="GitHub Release"></a>
    <img src="https://img.shields.io/badge/Minecraft-1.20.1%20--%2026.3-62b47a?logo=minecraft" alt="Minecraft 1.20.1 - 26.3">
    <img src="https://img.shields.io/badge/Platforms-Fabric%20%7C%20NeoForge%20%7C%20Forge%20%7C%20Paper%20%7C%20Velocity-8a2be2" alt="Fabric | NeoForge | Forge | Paper | Velocity">
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-blue" alt="License"></a>
  </p>
  <p>English | <a href="README.md">简体中文</a></p>
</div>

Concerto plays music inside Minecraft from NetEase Cloud Music, QQ Music, KuGou Music, Bilibili, local audio files, and direct HTTP links, with synchronized lyrics on the HUD. With Concerto installed on the server, players can listen together in music rooms, share tracks with each other, or take turns requesting songs in a server-wide queue.

## Contents

- [Features](#features)
- [Compatibility](#compatibility)
- [Installation](#installation)
- [Getting Started](#getting-started)
- [User Interface](#user-interface)
- [Music Sources](#music-sources)
- [Multiplayer](#multiplayer)
  - [Music Rooms](#music-rooms)
  - [Server Queue](#server-queue)
  - [Track Sharing](#track-sharing)
  - [Server Accounts and Preset Playlists](#server-accounts-and-preset-playlists)
  - [Velocity Networks](#velocity-networks)
- [Commands](#commands)
- [Configuration](#configuration)
- [Data Directory](#data-directory)
- [FAQ](#faq)
- [Building from Source](#building-from-source)
- [License and Acknowledgements](#license-and-acknowledgements)

## Features

- **Unified playback queue.** Tracks from every supported source share one queue, with normal, shuffle, reverse, and repeat modes.
- **Lyrics and HUD.** Synchronized lyrics with translations, track details, progress, and cover art. The Modern HUD offers Compact and Fancy card styles and a drag-to-position layout editor.
- **Modern workspace.** A single tabbed interface for playback, queue, library, import, rooms, and settings. The Classic interface remains available.
- **Audio engine.** MP3, OGG Vorbis/Opus, FLAC, WAV, M4A/AAC, and AIFF; seeking in streamed audio; EBU R128 loudness normalization; JavaSound and OpenAL output backends with automatic fallback.
- **Music rooms.** Members hear the same track at the same position, including pauses and seeks. Rooms can be named, listed publicly, and joined from the room browser.
- **Server queue.** A KTV-style shared request queue with skip voting and preset playlists for idle periods.
- **Server deployment.** Fabric, NeoForge, and Forge dedicated servers, Paper plugin servers, and Velocity proxies.

## Compatibility

| Minecraft | Fabric | NeoForge | Forge | Paper | Java |
| --- | :---: | :---: | :---: | :---: | :---: |
| 1.20.1 | Yes | - | Yes | Yes | 17+ |
| 1.20.6 | Yes | Yes | - | Yes | 21+ |
| 1.21.1 | Yes | Yes | - | Yes | 21+ |
| 1.21.6 | Yes | Yes | - | Yes | 21+ |
| 1.21.11 | Yes | Yes | - | Yes | 21+ |
| 26.1.2 / 26.2 / 26.3 | Yes | Yes | - | Yes | 25+ |

A single Velocity plugin build covers every Minecraft version listed above.

## Installation

Download builds from [Modrinth](https://modrinth.com/mod/A0VZd1kW), CurseForge, or [GitHub Releases](https://github.com/GregTaoo/Concerto/releases).

| Target | Artifact | Location |
| --- | --- | --- |
| Fabric client or server | `Concerto-mc<version>-fabric-<mod version>.jar` and [Fabric API](https://modrinth.com/mod/fabric-api) | `mods/` |
| NeoForge client or server | `Concerto-mc<version>-neoforge-<mod version>.jar` | `mods/` |
| Forge client or server (1.20.1 only) | `Concerto-mc<version>-forge-<mod version>.jar` | `mods/` |
| Paper server | `Concerto-mc<version>-paper-<mod version>.jar` | `plugins/` |
| Velocity proxy | `Concerto-velocity-<mod version>.jar` | `plugins/` on the proxy |

Concerto is required on the client. Server installation is optional and determines which features are available:

| Feature | Client only | Client and server |
| --- | :---: | :---: |
| Local playback, music services, lyrics, HUD, downloads | Yes | Yes |
| Music rooms, track sharing, server queue | - | Yes |
| Server-provided accounts and preset playlists | - | Yes |

## Getting Started

1. Press `I` to open Concerto. If the Modern UI is not enabled, Concerto offers to switch to it; you can change interfaces at any time from the top bar or the settings.
2. Add music from the **Library** tab (music services and local playlists) or the **Import** tab (files, folders, and links). Audio files and folders can also be dragged from the system file manager into the game window.
3. Sign in to a music service under **Settings > Platforms** if you need your own playlists or member-only tracks.
4. Adjust the HUD under **Settings > HUD**. **Edit Layout** opens the drag-to-position editor.

| Default key | Action |
| :---: | --- |
| `I` | Open the queue (Modern UI) or the index screen (Classic UI) |
| `U` | Open the player |
| `N` | Next track |
| `P` | Pause / resume |

Keys can be rebound under **Options > Controls > Key Binds > Concerto**.

## User Interface

### Modern UI

| Tab | Purpose |
| --- | --- |
| Playing | Cover, scrolling lyrics, spectrum, seek bar, playback mode, share, and volume |
| Queue | Current playlist: reorder by dragging, edit titles, delete, search |
| Library | Local playlists and NetEase / QQ / KuGou search, user playlists, and recommendations |
| Import | Local files and folders, direct links, and tracks by platform ID |
| Rooms | Room browser, room creation, and management of the current room |
| Settings | Audio, HUD, platform accounts, and general options |

### Modern HUD

The Modern HUD displays a music card and a lyrics bar.

- **Card style.** Compact is a small card with title, artist, and a progress line. Fancy is a larger card that adds a rotating cover, timestamps, and a live equalizer.
- **Layout editor.** Drag the card or lyrics bar to any position. Positions snap to a nine-point anchor grid; arrow keys nudge by one pixel, and holding Shift disables snapping.
- **Appearance.** Background, accent, and lyric colors are configurable, as is an optional translucent background for the lyrics bar.

When the Modern HUD is disabled, the Classic HUD is used. Its elements are configured individually; see [Configuration](#configuration).

### Classic UI

The Classic UI consists of separate screens: the index (`I`), the player, the playlist, and per-platform search and user screens. In the playlist, double-click an entry to play it.

## Music Sources

| Source | Sign-in | Import by | Notes |
| --- | --- | --- | --- |
| NetEase Cloud Music | QR code, phone code, email and password, cookie | Song or playlist ID | Quality selectable from Standard to Hi-Res. An [api-enhanced](https://github.com/neteasecloudmusicapienhanced/api-enhanced) server can be configured as the backend |
| QQ Music | WeChat or QQ QR code, cookie | Song MID | Cookies expire after a few days |
| KuGou Music | QR code, phone code, password | EMixSongID | Optional Lite (Concept) endpoints and automatic daily VIP claim |
| Bilibili | Not required | BVID and optional part number | Audio track of the video |
| Local files | - | File, folder, or drag and drop | Title, artist, and embedded cover are read from tags |
| Direct links | - | HTTP(S) URL | Any URL serving a supported audio format |

Without sign-in, member-only tracks on the music services are typically limited to a trial clip or unavailable.

## Multiplayer

All features in this section require Concerto on the server or proxy.

### Music Rooms

Rooms synchronize the current track, playback position, pause state, and seeks for all members.

1. Create a room from the **Rooms** tab or with `/musicroom create [name]`. The room UUID is copied to the clipboard.
2. Others join through the room browser (when the room is visible and joinable) or with `/musicroom join <uuid>`.
3. The owner grants playback control to members with `/musicroom op <player>`. Other members listen only.

Creating rooms requires the permission level set by `musicRoomCommandPermission` (default `2`, operators). Set it to `0` to allow all players.

### Server Queue

The server queue, or KTV mode, is one shared playlist for everyone who has joined it.

- Join with `/musicroom agent join`, or accept the invitation shown on login.
- Request a song by selecting it and choosing **Request in server**, or run `/musicroom agent add` to queue the current track. Each player is limited to one request per `musicAgentAddTimeLimit` seconds.
- Start a skip vote with `/musicroom agent vote`; others respond with `/musicroom agent vote true` or `false`.
- When the queue is empty, the server plays from `preset_radios/music_agent.json`, if present.

When `musicAgentUseShared` is enabled, the server resolves queued tracks using its own accounts, so every listener receives the same quality regardless of personal membership.

### Track Sharing

`/sharemusic to <player>` sends the current track to another player, who can accept or reject it. `/sharemusic to @a` broadcasts to everyone; when `auditionRequired` is enabled, an operator must first approve the broadcast with `/concerto-server audit`. Local files cannot be shared.

### Server Accounts and Preset Playlists

**Accounts.** Sign in on a client, then copy the relevant `.cookie` files from the client's `Concerto/cache/` to the server's `Concerto/cache/` and run `/concerto-server reload-cookie`. Cookie files grant full access to the account; protect them accordingly.

**Preset playlists.** Export a playlist with `/concerto export-as-playlist`, then place the JSON file in the server's `Concerto/preset_radios/`. Clients receive the playlists on join or with `/concerto-server fetch-radios`. A file named `music_agent.json` is used as the idle playlist for the server queue.

### Velocity Networks

Install the Velocity plugin on the proxy. The proxy handles all Concerto traffic, so rooms and the server queue span every backend server and remain intact when players switch servers. The backend servers do not need Concerto. Configuration and `/concerto-server` work the same as on a standalone server, using the `Concerto/` directory in the proxy's working directory.

## Commands

### `/concerto` (alias `/music`): client player

| Command | Description |
| --- | --- |
| `pause` / `start` / `stop` | Toggle pause, start the player, stop playback |
| `clear` | Stop playback and clear the playlist |
| `restart` | Restart the player core without changing the playlist |
| `reload` | Reload configuration and local playlists, then restart the player |
| `save` | Cache the current track |
| `like` / `dislike` | Add or remove the current track from NetEase liked songs |
| `download-current` / `download-all` | Download the current track or the whole playlist, with lyrics, to `Concerto/Downloads/` |
| `export-as-playlist` | Export the current playlist to `Concerto/local_playlists/` |
| `clean-cache` | Delete the client cache, including sign-in cookies |

The `/music` alias can be disabled with `registerMusicCommand`.

### `/musicroom`: rooms and server queue

| Command | Description |
| --- | --- |
| `create [name]` | Create and join a room |
| `join <uuid>` | Join a room |
| `quit` | Leave the current room or the server queue |
| `remove` | Dissolve your room |
| `rename <name>` | Rename the current room (owner or members with playback control) |
| `members` | List the owner and members |
| `op <player>` | Toggle a member's playback control (owner only) |
| `agent join` / `agent quit` | Join or leave the server queue |
| `agent add` | Queue the current track |
| `agent vote [true\|false]` | Start a skip vote, or vote in the running one |

### `/sharemusic`: track sharing

| Command | Description |
| --- | --- |
| `to <player\|@a>` | Share the current track with a player or with everyone |
| `accept <uuid>` / `reject <uuid>` | Respond to an invitation |
| `reject all` | Reject all pending invitations |
| `list <page>` | List pending invitations |

### `/concerto-server`: administration

All subcommands require operator permission (level 2), except `fetch-radios`.

| Command | Description |
| --- | --- |
| `audit <uuid>` / `audit reject <uuid>` | Approve or reject a pending broadcast |
| `audit reject all` | Reject all pending broadcasts |
| `audit list <page>` | List pending broadcasts |
| `reload` | Reload server configuration, preset playlists, and cookies |
| `reload-cookie` | Reload cookies only |
| `clean-cache` | Delete the server cache |
| `fetch-radios` | Send the server's preset playlists to yourself |
| `agent reset` / `agent cut` | Reset the server queue, or skip the current track |
| `agent stop` / `agent start` | Stop or start the server queue |

## Configuration

Most options are available in-game under **Settings**. The files below are in `Concerto/` and should be edited only while the game or server is stopped.

### `client_config.json`

**Playback**

| Key | Default | Description |
| --- | --- | --- |
| `playerVolume` | `1.0` | Volume, `0.0` to `1.0` |
| `playerVolumeFollowsMaster` | `true` | Scale by Minecraft's master volume |
| `loudnessNormalization` | `true` | Normalize tracks to a common loudness |
| `loudnessTargetLufs` | `-14.0` | Target integrated loudness in LUFS (`-23.0` to `-11.0`) |
| `loudnessMaxGainDb` | `15.0` | Maximum gain applied to quiet tracks, in dB (`0.0` to `20.0`) |
| `playbackBackend` | `JAVASOUND` | `JAVASOUND` or `OPENAL`; applies from the next track |
| `playbackHistorySize` | `25` | Number of entries kept in playback history |
| `maxCacheSize` | `100000000` | Cache limit in bytes, applied separately to audio and images |

**Platforms**

| Key | Default | Description |
| --- | --- | --- |
| `neteaseMusicQuality` | `HIRES` | `STANDARD`, `HIGHER`, `EXHIGH`, `LOSSLESS`, or `HIRES` |
| `neteaseApiServer` | `""` | Base URL of an api-enhanced server; empty uses the official API |
| `kuGouMusicLite` | `false` | Use KuGou Lite (Concept) endpoints |
| `autoGetKuGouDailyVIP` | `false` | Claim KuGou daily VIP automatically |
| `printRequestResults` | `false` | Log API responses for debugging |

**Interface and multiplayer**

| Key | Default | Description |
| --- | --- | --- |
| `modernUi` | `false` | Use the Modern UI workspace |
| `modernHud` | `false` | Use the Modern HUD instead of the Classic HUD |
| `modernHudStyle` | `COMPACT` | `COMPACT` or `FANCY` |
| `modernHudCardPosition` / `modernHudLyricsPosition` | `1.0-6,0.0+6` / `0.5,1.0-48` | Modern HUD positions |
| `modernHudLyricsBackground` | `false` | Translucent background behind the lyrics bar |
| `modernHudBgColor` / `modernHudAccentColor` | `#48000000` / `#ccffffff` | Card background and progress colors |
| `modernLyricsColor` / `modernSubLyricsColor` | `#fff5f5f5` / `#bbcccccc` | Lyric and translation colors |
| `displayPlayerScreenCoverAndSpectrum` | `true` | Show cover and spectrum on the player screen |
| `hideWhenChat` | `true` | Hide the HUD while chat is open |
| `textShadow` | `true` | Draw HUD text with a shadow |
| `scrollingTextSpeed` | `1.0` | Speed of scrolling titles |
| `confirmAfterReceived` | `true` | Ask before accepting a shared track |
| `joinAgentWhenInvited` | `false` | Join the server queue automatically when invited |
| `handshakeRequired` | `true` | Use server features only after a successful Concerto handshake |
| `registerMusicCommand` | `true` | Register the `/music` alias |

**Classic HUD.** Each element has a visibility switch, a position, an alignment (`LEFT`, `CENTER`, `RIGHT`), and colors.

| Element | Keys |
| --- | --- |
| Lyrics | `displayLyrics`, `lyricsPosition`, `lyricsAlignment`, `lyricsColor` |
| Translated lyrics | `displaySubLyrics`, `subLyricsPosition`, `subLyricsAlignment`, `subLyricsColor` |
| Track details | `displayMusicDetails`, `musicDetailsPosition`, `musicDetailsAlignment`, `musicDetailsColor` |
| Progress | `displayTimeProgress`, `timeProgressPosition`, `timeProgressAlignment`, `timeProgressTextColor`, `timeProgressColor`, `timeProgressBgColor` |
| Cover | `displayCoverImg`, `coverImgPosition`, `coverImgSize`, `coverImgInCircle`, `coverImgRotate` |

Positions use the format `<x fraction>±<pixels>,<y fraction>±<pixels>`, measured from the top-left corner of the screen. For example, `0.5,1-70` is horizontally centered and 70 pixels above the bottom edge. Colors use `#AARRGGBB`.

### `server_config.json`

| Key | Default | Description |
| --- | --- | --- |
| `auditionRequired` | `true` | Require operator approval for `@a` broadcasts |
| `serverMusicAgent` | `true` | Enable the server queue |
| `agentInviteWhenJoin` | `true` | Invite players to the server queue on join |
| `freeTimePlaylistRandom` | `true` | Shuffle the idle playlist |
| `musicRoomCommandPermission` | `2` | Permission level required to create rooms |
| `musicAgentAddTimeLimit` | `60` | Minimum seconds between requests from the same player |
| `musicAgentUseShared` | `true` | Resolve queued tracks with the server's accounts |
| `kuGouMusicLite` | `false` | Use KuGou Lite endpoints; also applied to clients |
| `neteaseApiServer` | `""` | api-enhanced server URL; also applied to clients |

## Data Directory

Concerto stores its data in `Concerto/` under the game directory (client) or the server's working directory (server and proxy).

| Path | Contents |
| --- | --- |
| `client_config.json`, `server_config.json` | Configuration |
| `musics.json` | Current playlist and playback state |
| `local_playlists/` | Saved local playlists (JSON) |
| `preset_radios/` | Server preset playlists (JSON) |
| `Downloads/` | Downloaded tracks and lyrics |
| `cache/` | Audio and image cache, and sign-in cookies (`*.cookie`) |
| `player.log` | Player log |

## FAQ

**Why do room or sharing commands report "Concerto is not available on this server"?**
The client did not complete a handshake with a server-side Concerto. Check that the server has a matching Concerto build installed. On a Velocity network, install the plugin on the proxy: Concerto on a backend server alone is not reachable through the proxy. Local playback is unaffected.

**Why do I get only a 30-second clip?**
The track requires a paid membership and the account in use does not have one, or no account is signed in. In the server queue, the server's account is used when `musicAgentUseShared` is enabled, so a server account with membership resolves full tracks for all listeners.

**Why was I signed out after running `/concerto clean-cache`?**
Sign-in cookies are stored as `*.cookie` files in `Concerto/cache/`, and this command deletes everything in that directory. To clear only cached audio, delete `Concerto/cache/musics/` while the game is closed.

**Why does NetEase sign-in fail, or work and then fail shortly after?**
NetEase applies risk control to sign-ins from unfamiliar environments. Use cookie sign-in with the cookie from an existing browser session. If the problem persists, set `neteaseApiServer` to a self-hosted [api-enhanced](https://github.com/neteasecloudmusicapienhanced/api-enhanced) instance. Setting it on the server also applies it to clients.

**Why does QQ Music stop working on the server after a few days?**
QQ Music cookies have a short lifetime. Copy a fresh `qq_music.cookie` to the server and run `/concerto-server reload-cookie`.

**Why is there no sound, or why is the wrong output device used?**
Switch `playbackBackend` to `OPENAL`. JavaSound follows the operating system default device and may fail on some systems; Concerto falls back to OpenAL automatically when JavaSound cannot open an output. On Android launchers such as FCL, use OpenAL.

**Why is Concerto louder or quieter than the in-game music volume suggests?**
Concerto has its own volume. With `playerVolumeFollowsMaster` enabled, the effective volume is `playerVolume` multiplied by the master volume; the Music slider has no effect. Loudness normalization also adjusts each track; disable `loudnessNormalization` to play files at their original level.

**Why is seeking slow on some tracks?**
Seeking within audio that has already been buffered is immediate. Seeking further into a streamed track requires the data up to that position; for sources that cannot be read from an arbitrary offset, Concerto has to read through it first.

**Which side should I install on a Paper server with modded clients?**
Install the Paper plugin on the server and the Fabric, NeoForge, or Forge mod on clients. The plugin provides rooms, sharing, the server queue, and administration commands.

**How do I recover from a stuck player?**
Run `/concerto restart`. If that does not help, close the game and delete `Concerto/musics.json`, which clears only the saved playlist.

## Building from Source

The repository is organized as a Gradle multi-module project with one branch per Minecraft version. `dev` targets 1.21.6; other versions are on `mc-<version>` branches.

| Module | Contents |
| --- | --- |
| `core` | Platform-independent playback engine, music source clients, rooms, and server queue |
| `common` | Shared Minecraft client code: screens, HUD, commands, networking |
| `fabric`, `neoforge`, `forge` | Loader entry points (`forge` is 1.20.1 only) |
| `paper`, `velocity` | Server and proxy plugins |

```shell
./gradlew build
```

Artifacts are written to `build/libs/`.

## License and Acknowledgements

Concerto is licensed under the [GNU General Public License v3.0](LICENSE). Redistribution on paid or commercial platforms is not authorized. Concerto is intended for personal use; users are responsible for complying with the terms of service of each music platform.

KuGou Music support was contributed by [ming-sc](https://github.com/ming-sc). Thanks to all [supporters](supporters.md) and contributors.

Concerto builds on [soundlibs (mp3spi / tritonus)](https://github.com/pdudits/soundlibs), [JustFLAC](https://github.com/drogatkin/JustFLAC), [java-vorbis-support](https://github.com/Trilarion/java-vorbis-support), [jaudiotagger](https://github.com/marcoc1712/jaudiotagger), [QR Code generator (Project Nayuki)](https://www.nayuki.io/page/qr-code-generator-library), [Gson](https://github.com/google/gson), and [Fabric API](https://github.com/FabricMC/fabric).
