<div align="center">
  <img src="docs/header.png" alt="Concerto 协奏曲" width="100%">
  <h1>Concerto 协奏曲</h1>
  <p><b>Minecraft 游戏内音乐播放器，支持音乐室同步收听与全服点歌。</b></p>
  <p>
    <a href="https://modrinth.com/mod/A0VZd1kW"><img src="https://img.shields.io/modrinth/dt/A0VZd1kW?logo=modrinth&label=Modrinth" alt="Modrinth 下载量"></a>
    <a href="https://github.com/GregTaoo/Concerto/releases"><img src="https://img.shields.io/github/v/release/GregTaoo/Concerto?logo=github&label=Release" alt="GitHub Release"></a>
    <img src="https://img.shields.io/badge/Minecraft-1.20.1%20--%2026.3-62b47a?logo=minecraft" alt="Minecraft 1.20.1 - 26.3">
    <img src="https://img.shields.io/badge/平台-Fabric%20%7C%20NeoForge%20%7C%20Forge%20%7C%20Paper%20%7C%20Velocity-8a2be2" alt="Fabric | NeoForge | Forge | Paper | Velocity">
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-blue" alt="License"></a>
  </p>
  <p><a href="README_en.md">English</a> | 简体中文</p>
</div>

Concerto 可在 Minecraft 中播放网易云音乐、QQ 音乐、酷狗音乐、哔哩哔哩、本地音频文件及 HTTP 直链，并在 HUD 上显示同步歌词。服务器安装 Concerto 后，玩家可以在音乐室中同步收听、互相分享歌曲，或在全服点歌队列中轮流点歌。

## 目录

- [功能概览](#功能概览)
- [版本支持](#版本支持)
- [安装](#安装)
- [快速上手](#快速上手)
- [用户界面](#用户界面)
- [音乐来源](#音乐来源)
- [多人功能](#多人功能)
  - [音乐室](#音乐室)
  - [服务器点歌](#服务器点歌)
  - [歌曲分享](#歌曲分享)
  - [服务器账号与预设歌单](#服务器账号与预设歌单)
  - [Velocity 群组服](#velocity-群组服)
- [命令](#命令)
- [配置](#配置)
- [数据目录](#数据目录)
- [常见问题](#常见问题)
- [从源码构建](#从源码构建)
- [许可与致谢](#许可与致谢)

## 功能概览

- **统一播放队列**：各来源的歌曲共用同一个播放队列，支持顺序、随机、倒序和循环播放。
- **歌词与 HUD**：同步歌词及翻译、歌曲信息、播放进度和封面。现代 HUD 提供简洁版与精致版两种卡片样式，并支持拖拽调整布局。
- **现代界面**：以标签页整合播放、队列、音乐库、导入、联机房间与设置；经典界面仍可继续使用。
- **音频引擎**：支持 MP3、OGG Vorbis/Opus、FLAC、WAV、M4A/AAC 和 AIFF；流媒体可拖动定位；支持 EBU R128 响度均衡；提供 JavaSound 与 OpenAL 两种输出后端，并可自动回退。
- **音乐室**：房间成员同步收听同一首歌的同一进度，暂停与跳转同样同步。房间可命名、公开展示，并可从房间列表直接加入。
- **服务器点歌**：KTV 式的全服共享点歌队列，支持投票切歌，空闲时播放预设歌单。
- **服务端部署**：支持 Fabric / NeoForge / Forge 专用服务器、Paper 插件服及 Velocity 代理。

## 版本支持

| Minecraft | Fabric | NeoForge | Forge | Paper | Java |
| --- | :---: | :---: | :---: | :---: | :---: |
| 1.20.1 | 支持 | - | 支持 | 支持 | 17+ |
| 1.20.6 | 支持 | 支持 | - | 支持 | 21+ |
| 1.21.1 | 支持 | 支持 | - | 支持 | 21+ |
| 1.21.6 | 支持 | 支持 | - | 支持 | 21+ |
| 1.21.11 | 支持 | 支持 | - | 支持 | 21+ |
| 26.1.2 / 26.2 / 26.3 | 支持 | 支持 | - | 支持 | 25+ |

Velocity 插件为单一构建，适用于上表中的全部 Minecraft 版本。

## 安装

可从 [Modrinth](https://modrinth.com/mod/A0VZd1kW)、CurseForge 或 [GitHub Releases](https://github.com/GregTaoo/Concerto/releases) 下载。

| 安装目标 | 文件 | 放置位置 |
| --- | --- | --- |
| Fabric 客户端或服务端 | `Concerto-mc<版本>-fabric-<模组版本>.jar` 及 [Fabric API](https://modrinth.com/mod/fabric-api) | `mods/` |
| NeoForge 客户端或服务端 | `Concerto-mc<版本>-neoforge-<模组版本>.jar` | `mods/` |
| Forge 客户端或服务端（仅 1.20.1） | `Concerto-mc<版本>-forge-<模组版本>.jar` | `mods/` |
| Paper 服务端 | `Concerto-mc<版本>-paper-<模组版本>.jar` | `plugins/` |
| Velocity 代理 | `Concerto-velocity-<模组版本>.jar` | 代理端的 `plugins/` |

客户端必须安装 Concerto。服务端是否安装决定了可用的功能范围：

| 功能 | 仅客户端 | 客户端与服务端 |
| --- | :---: | :---: |
| 本地播放、音乐平台、歌词、HUD、下载 | 可用 | 可用 |
| 音乐室、歌曲分享、服务器点歌 | - | 可用 |
| 服务器提供的账号与预设歌单 | - | 可用 |

## 快速上手

1. 按 `I` 打开 Concerto。若尚未启用现代界面，Concerto 会询问是否切换；之后可随时在顶部栏或设置中切换界面。
2. 在 **音乐库** 标签页（音乐平台与本地歌单）或 **导入添加** 标签页（文件、文件夹与链接）中添加歌曲。也可以直接把音频文件或文件夹从系统文件管理器拖入游戏窗口。
3. 如需使用个人歌单或会员歌曲，请在 **设置 > 平台与 API** 中登录对应音乐平台。
4. 在 **设置 > HUD 显示** 中调整 HUD；点击 **编辑布局** 可拖拽调整各元素位置。

| 默认按键 | 功能 |
| :---: | --- |
| `I` | 打开播放队列（现代界面）或主页（经典界面） |
| `U` | 打开播放器 |
| `N` | 下一首 |
| `P` | 暂停 / 继续 |

按键可在 **选项 > 控制 > 按键绑定 > Concerto** 中修改。

## 用户界面

### 现代界面

| 标签页 | 用途 |
| --- | --- |
| 正在播放 | 封面、滚动歌词、频谱、进度条、播放顺序、分享与音量 |
| 播放队列 | 当前歌单：拖拽排序、编辑标题、删除、搜索 |
| 音乐库 | 本地歌单，以及网易云 / QQ / 酷狗的搜索、个人歌单与推荐 |
| 导入添加 | 本地文件与文件夹、直链，以及按平台 ID 添加歌曲 |
| 联机房间 | 房间列表、创建房间、管理当前房间 |
| 设置 | 音频播放、HUD 显示、平台与 API、常规与界面 |

### 现代 HUD

现代 HUD 由音乐卡片和歌词栏组成。

- **卡片样式**：简洁版为包含标题、歌手与进度线的小卡片；精致版为更大的卡片，额外显示旋转封面、时间与实时频谱。
- **布局编辑**：音乐卡片和歌词栏均可拖动到任意位置，位置自动吸附到九宫格锚点；方向键可逐像素微调，按住 Shift 可取消吸附。
- **外观**：卡片背景色、进度强调色、歌词颜色均可自定义，歌词栏可选半透明背景。

关闭现代 HUD 后使用经典 HUD，其各元素需单独配置，详见[配置](#配置)。

### 经典界面

经典界面由多个独立页面组成：主页（`I`）、播放器、歌单，以及各平台的搜索与个人页面。在歌单中双击条目即可播放。

## 音乐来源

| 来源 | 登录方式 | 添加方式 | 说明 |
| --- | --- | --- | --- |
| 网易云音乐 | 扫码、手机验证码、邮箱密码、Cookie | 歌曲或歌单 ID | 音质可选标准至 Hi-Res；可配置 [api-enhanced](https://github.com/neteasecloudmusicapienhanced/api-enhanced) 服务器作为后端 |
| QQ 音乐 | 微信或 QQ 扫码、Cookie | 歌曲 MID | Cookie 有效期仅数天 |
| 酷狗音乐 | 扫码、手机验证码、密码 | EMixSongID | 可选概念版接口及自动领取每日 VIP |
| 哔哩哔哩 | 无需登录 | BV 号及可选分 P | 播放视频的音轨 |
| 本地文件 | - | 文件、文件夹或拖放 | 从标签读取标题、歌手和内嵌封面 |
| 网络直链 | - | HTTP(S) 地址 | 任何提供受支持音频格式的地址 |

未登录时，音乐平台上的会员歌曲通常只能播放试听片段或无法播放。

## 多人功能

本节所有功能都需要服务端或代理端安装 Concerto。

### 音乐室

音乐室会为所有成员同步当前歌曲、播放进度、暂停状态和跳转操作。

1. 在 **联机房间** 标签页或使用 `/musicroom create [名称]` 创建房间，房间 UUID 会自动复制到剪贴板。
2. 其他玩家可通过房间列表加入（房间需设为可见且可加入），或使用 `/musicroom join <uuid>`。
3. 房主可使用 `/musicroom op <玩家>` 授予成员播放控制权限，其他成员仅能收听。

创建房间所需的权限等级由 `musicRoomCommandPermission` 决定（默认 `2`，即管理员）。设为 `0` 即允许所有玩家创建。

### 服务器点歌

服务器点歌（KTV 模式）是所有加入者共享的一个播放队列。

- 使用 `/musicroom agent join` 加入，或在进服时接受邀请。
- 选中歌曲后点击 **服务器点歌** 即可点歌，也可用 `/musicroom agent add` 将当前歌曲加入队列。每位玩家每 `musicAgentAddTimeLimit` 秒只能点一首。
- 使用 `/musicroom agent vote` 发起切歌投票，其他人用 `/musicroom agent vote true` 或 `false` 投票。
- 队列为空时，服务器会播放 `preset_radios/music_agent.json` 中的歌曲（如存在）。

启用 `musicAgentUseShared` 时，服务器使用自身账号解析点播歌曲，所有听众获得的音质一致，与个人是否为会员无关。

### 歌曲分享

`/sharemusic to <玩家>` 可将当前歌曲分享给指定玩家，对方可选择接受或拒绝。`/sharemusic to @a` 会向所有人广播；启用 `auditionRequired` 时，广播需先由管理员通过 `/concerto-server audit` 审核。本地文件无法分享。

### 服务器账号与预设歌单

**账号**：先在客户端登录，再将客户端 `Concerto/cache/` 中对应的 `.cookie` 文件复制到服务端的 `Concerto/cache/`，然后执行 `/concerto-server reload-cookie`。Cookie 文件等同于账号的完整访问权限，请妥善保管。

**预设歌单**：使用 `/concerto export-as-playlist` 导出歌单，将生成的 JSON 文件放入服务端的 `Concerto/preset_radios/`。玩家进服时自动获取，也可通过 `/concerto-server fetch-radios` 手动获取。文件名为 `music_agent.json` 的歌单将作为服务器点歌的空闲歌单。

### Velocity 群组服

将 Velocity 插件安装在代理端即可。所有 Concerto 通信均由代理处理，因此音乐室和服务器点歌覆盖全部子服，玩家切换子服时不会中断。子服无需安装 Concerto。配置文件与 `/concerto-server` 命令的用法与单服相同，数据位于代理工作目录下的 `Concerto/`。

## 命令

### `/concerto`（别名 `/music`）：客户端播放器

| 命令 | 说明 |
| --- | --- |
| `pause` / `start` / `stop` | 切换暂停、启动播放器、停止播放 |
| `clear` | 停止播放并清空歌单 |
| `restart` | 重启播放器核心，不改变歌单 |
| `reload` | 重新加载配置与本地歌单，并重启播放器 |
| `save` | 缓存当前歌曲 |
| `like` / `dislike` | 将当前歌曲加入或移出网易云“我喜欢” |
| `download-current` / `download-all` | 将当前歌曲或整个歌单连同歌词下载到 `Concerto/Downloads/` |
| `export-as-playlist` | 将当前歌单导出到 `Concerto/local_playlists/` |
| `clean-cache` | 删除客户端缓存，包括登录 Cookie |

可通过 `registerMusicCommand` 关闭 `/music` 别名。

### `/musicroom`：音乐室与服务器点歌

| 命令 | 说明 |
| --- | --- |
| `create [名称]` | 创建并加入房间 |
| `join <uuid>` | 加入房间 |
| `quit` | 退出当前房间或服务器点歌 |
| `remove` | 解散自己的房间 |
| `rename <名称>` | 重命名当前房间（房主或有播放控制权限的成员） |
| `members` | 查看房主与成员列表 |
| `op <玩家>` | 切换成员的播放控制权限（仅房主） |
| `agent join` / `agent quit` | 加入或退出服务器点歌 |
| `agent add` | 将当前歌曲加入点歌队列 |
| `agent vote [true\|false]` | 发起切歌投票，或在进行中的投票中表决 |

### `/sharemusic`：歌曲分享

| 命令 | 说明 |
| --- | --- |
| `to <玩家\|@a>` | 将当前歌曲分享给指定玩家或所有人 |
| `accept <uuid>` / `reject <uuid>` | 接受或拒绝分享邀请 |
| `reject all` | 拒绝所有待处理邀请 |
| `list <页码>` | 列出待处理邀请 |

### `/concerto-server`：服务端管理

除 `fetch-radios` 外，所有子命令均需管理员权限（等级 2）。

| 命令 | 说明 |
| --- | --- |
| `audit <uuid>` / `audit reject <uuid>` | 通过或拒绝待审核的广播 |
| `audit reject all` | 拒绝所有待审核广播 |
| `audit list <页码>` | 列出待审核广播 |
| `reload` | 重新加载服务端配置、预设歌单与 Cookie |
| `reload-cookie` | 仅重新加载 Cookie |
| `clean-cache` | 删除服务端缓存 |
| `fetch-radios` | 获取服务器预设歌单 |
| `agent reset` / `agent cut` | 重置点歌队列，或跳过当前歌曲 |
| `agent stop` / `agent start` | 停止或启动服务器点歌 |

## 配置

大多数选项可在游戏内 **设置** 中修改。以下文件位于 `Concerto/`，请在游戏或服务器关闭时编辑。

### `client_config.json`

**播放**

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `playerVolume` | `1.0` | 音量，`0.0` 至 `1.0` |
| `playerVolumeFollowsMaster` | `true` | 是否乘以 Minecraft 主音量 |
| `loudnessNormalization` | `true` | 将各歌曲调整到统一响度 |
| `loudnessTargetLufs` | `-14.0` | 目标综合响度，单位 LUFS（`-23.0` 至 `-11.0`） |
| `loudnessMaxGainDb` | `15.0` | 对较安静歌曲的最大增益，单位 dB（`0.0` 至 `20.0`） |
| `playbackBackend` | `JAVASOUND` | `JAVASOUND` 或 `OPENAL`，从下一首歌起生效 |
| `playbackHistorySize` | `25` | 播放历史保留条数 |
| `maxCacheSize` | `100000000` | 缓存上限（字节），音频与图片分别计算 |

**平台**

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `neteaseMusicQuality` | `HIRES` | `STANDARD`、`HIGHER`、`EXHIGH`、`LOSSLESS` 或 `HIRES` |
| `neteaseApiServer` | `""` | api-enhanced 服务器地址；留空则直连官方接口 |
| `kuGouMusicLite` | `false` | 使用酷狗概念版接口 |
| `autoGetKuGouDailyVIP` | `false` | 自动领取酷狗每日 VIP |
| `printRequestResults` | `false` | 在日志中输出接口响应，用于调试 |

**界面与多人**

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `modernUi` | `false` | 使用现代界面 |
| `modernHud` | `false` | 使用现代 HUD 代替经典 HUD |
| `modernHudStyle` | `COMPACT` | `COMPACT`（简洁版）或 `FANCY`（精致版） |
| `modernHudCardPosition` / `modernHudLyricsPosition` | `1.0-6,0.0+6` / `0.5,1.0-48` | 现代 HUD 元素位置 |
| `modernHudLyricsBackground` | `false` | 歌词栏半透明背景 |
| `modernHudBgColor` / `modernHudAccentColor` | `#48000000` / `#ccffffff` | 卡片背景色与进度强调色 |
| `modernLyricsColor` / `modernSubLyricsColor` | `#fff5f5f5` / `#bbcccccc` | 主歌词与翻译歌词颜色 |
| `displayPlayerScreenCoverAndSpectrum` | `true` | 在播放器页面显示封面与频谱 |
| `hideWhenChat` | `true` | 打开聊天栏时隐藏 HUD |
| `textShadow` | `true` | HUD 文字阴影 |
| `scrollingTextSpeed` | `1.0` | 滚动标题速度 |
| `confirmAfterReceived` | `true` | 收到分享时先询问 |
| `joinAgentWhenInvited` | `false` | 收到邀请时自动加入服务器点歌 |
| `handshakeRequired` | `true` | 仅在握手成功后使用服务端功能 |
| `registerMusicCommand` | `true` | 注册 `/music` 别名 |

**经典 HUD**：每个元素都有显示开关、位置、对齐方式（`LEFT`、`CENTER`、`RIGHT`）与颜色。

| 元素 | 配置项 |
| --- | --- |
| 歌词 | `displayLyrics`、`lyricsPosition`、`lyricsAlignment`、`lyricsColor` |
| 翻译歌词 | `displaySubLyrics`、`subLyricsPosition`、`subLyricsAlignment`、`subLyricsColor` |
| 歌曲信息 | `displayMusicDetails`、`musicDetailsPosition`、`musicDetailsAlignment`、`musicDetailsColor` |
| 进度 | `displayTimeProgress`、`timeProgressPosition`、`timeProgressAlignment`、`timeProgressTextColor`、`timeProgressColor`、`timeProgressBgColor` |
| 封面 | `displayCoverImg`、`coverImgPosition`、`coverImgSize`、`coverImgInCircle`、`coverImgRotate` |

位置格式为 `<横向比例>±<像素>,<纵向比例>±<像素>`，以屏幕左上角为原点。例如 `0.5,1-70` 表示水平居中、距底边 70 像素。颜色格式为 `#AARRGGBB`。

### `server_config.json`

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `auditionRequired` | `true` | `@a` 广播需管理员审核 |
| `serverMusicAgent` | `true` | 启用服务器点歌 |
| `agentInviteWhenJoin` | `true` | 玩家进服时邀请加入服务器点歌 |
| `freeTimePlaylistRandom` | `true` | 空闲歌单随机播放 |
| `musicRoomCommandPermission` | `2` | 创建房间所需权限等级 |
| `musicAgentAddTimeLimit` | `60` | 同一玩家两次点歌的最短间隔（秒） |
| `musicAgentUseShared` | `true` | 使用服务器账号解析点播歌曲 |
| `kuGouMusicLite` | `false` | 使用酷狗概念版接口，同时下发给客户端 |
| `neteaseApiServer` | `""` | api-enhanced 服务器地址，同时下发给客户端 |

## 数据目录

Concerto 的数据保存在游戏目录（客户端）或服务器工作目录（服务端与代理端）下的 `Concerto/` 中。

| 路径 | 内容 |
| --- | --- |
| `client_config.json`、`server_config.json` | 配置文件 |
| `musics.json` | 当前歌单与播放状态 |
| `local_playlists/` | 本地歌单（JSON） |
| `preset_radios/` | 服务器预设歌单（JSON） |
| `Downloads/` | 下载的歌曲与歌词 |
| `cache/` | 音频与图片缓存，以及登录 Cookie（`*.cookie`） |
| `player.log` | 播放器日志 |

## 常见问题

**执行音乐室或分享命令时提示“Concerto 在该服务器不可用”？**
客户端未能与服务端的 Concerto 完成握手。请确认服务器安装了版本匹配的 Concerto。在 Velocity 群组服中，插件需安装在代理端：仅安装在子服上的 Concerto 无法通过代理访问。本地播放不受影响。

**为什么只能播放 30 秒左右的片段？**
该歌曲需要会员，而当前账号不是会员或未登录。在服务器点歌中，启用 `musicAgentUseShared` 时使用服务器的账号，因此只要服务器账号为会员，所有听众都能听到完整歌曲。

**执行 `/concerto clean-cache` 后为什么需要重新登录？**
登录 Cookie 以 `*.cookie` 文件形式保存在 `Concerto/cache/` 中，而该命令会清空整个目录。如只想清理音频缓存，请在游戏关闭时删除 `Concerto/cache/musics/`。

**网易云登录失败，或登录后不久就失效？**
网易云会对陌生环境的登录进行风控。建议使用 Cookie 登录，填入已登录浏览器中的 Cookie。若问题依旧，可将 `neteaseApiServer` 设置为自建的 [api-enhanced](https://github.com/neteasecloudmusicapienhanced/api-enhanced) 服务；在服务端设置后会同时下发给客户端。

**服务器上的 QQ 音乐过几天就无法播放？**
QQ 音乐 Cookie 有效期较短。请将新的 `qq_music.cookie` 复制到服务端，并执行 `/concerto-server reload-cookie`。

**没有声音，或声音从错误的设备输出？**
将 `playbackBackend` 切换为 `OPENAL`。JavaSound 跟随系统默认设备，在部分系统上可能无法工作；JavaSound 无法打开输出时，Concerto 会自动回退到 OpenAL。在 FCL 等 Android 启动器上请使用 OpenAL。

**为什么调节游戏内“音乐”音量对 Concerto 无效？**
Concerto 使用独立音量。启用 `playerVolumeFollowsMaster` 时，实际音量为 `playerVolume` 乘以主音量，与“音乐”滑块无关。此外，响度均衡会调整每首歌的音量；如需按原始音量播放，请关闭 `loudnessNormalization`。

**为什么部分歌曲拖动进度较慢？**
在已缓冲范围内跳转是即时的。跳转到流媒体中更靠后的位置需要先获取该位置之前的数据；对于无法从任意位置读取的来源，Concerto 需要先顺序读取到目标位置。

**Paper 服务器配合模组客户端时应如何安装？**
服务端安装 Paper 插件，客户端安装 Fabric、NeoForge 或 Forge 模组。插件提供音乐室、歌曲分享、服务器点歌及管理命令。

**播放器卡住无法恢复怎么办？**
执行 `/concerto restart`。若仍无效，请关闭游戏后删除 `Concerto/musics.json`，该操作只会清空已保存的歌单。

## 从源码构建

本仓库为 Gradle 多模块项目，每个 Minecraft 版本对应一个分支：`dev` 对应 1.21.6，其他版本位于 `mc-<版本>` 分支。

| 模块 | 内容 |
| --- | --- |
| `core` | 与平台无关的播放引擎、音乐平台客户端、音乐室与服务器点歌 |
| `common` | 共享的 Minecraft 客户端代码：界面、HUD、命令、网络 |
| `fabric`、`neoforge`、`forge` | 加载器入口（`forge` 仅 1.20.1） |
| `paper`、`velocity` | 服务端与代理端插件 |

```shell
./gradlew build
```

构建产物位于 `build/libs/`。

## 许可与致谢

Concerto 基于 [GNU 通用公共许可证 v3.0](LICENSE) 发布。未经授权，不得在付费或商业平台上转载发布。本项目仅供个人使用，使用者需自行遵守各音乐平台的服务条款。

酷狗音乐支持由 [ming-sc](https://github.com/ming-sc) 贡献。感谢所有[赞助者](supporters.md)与贡献者。

Concerto 使用了以下项目：[soundlibs (mp3spi / tritonus)](https://github.com/pdudits/soundlibs)、[JustFLAC](https://github.com/drogatkin/JustFLAC)、[java-vorbis-support](https://github.com/Trilarion/java-vorbis-support)、[jaudiotagger](https://github.com/marcoc1712/jaudiotagger)、[QR Code generator (Project Nayuki)](https://www.nayuki.io/page/qr-code-generator-library)、[Gson](https://github.com/google/gson)、[Fabric API](https://github.com/FabricMC/fabric)。
