# SPlayer Android 头脑风暴与实现蓝图

> **文档性质**：本文是项目初期的规划与推演记录，保留当时的原始判断与方案选择。部分内容（如扫码登录、手机号登录）后续因网易云原生层风控已放弃实现，当前实际状态请以 [README.md](../README.md) 与 [REGRESSION.md](REGRESSION.md) 为准。

> 目标：基于 [SPlayer](https://github.com/SPlayer-Dev/SPlayer) 的功能设计，用 **纯 Android 原生技术栈** 重做一个功能覆盖完整的音乐播放器。
>
> 技术栈：Kotlin + Jetpack Compose + Media3/ExoPlayer + OkHttp + Coroutines。不使用 WebView、React Native、Flutter 或任何跨端容器。

---

## 1. 对 SPlayer 的功能拆解

SPlayer 是 Vue 3 + TypeScript + Electron 的跨平台音乐播放器，其核心能力可以拆成 8 个域：

| 域 | SPlayer 能力 | Android 原生对应方案 |
| --- | --- | --- |
| 账号 | 扫码登录、手机号/验证码登录、Cookie 导入、退出 | 二维码 Bitmap + 轮询；手机号/验证码/密码；持久化 CookieJar；Cookie 字符串导入 |
| 内容 | 推荐、每日推荐、排行榜、歌单、专辑、歌手、搜索、热搜、搜索建议、私人 FM、相似歌曲 | 同一套 NeteaseCloudMusicApi 接口 + Retrofit 风格 OkHttp 客户端与 Json 解析层 |
| 播放 | 队列、随机、循环、倍速、定时停止、AB 循环、切歌、切音质/源、淡入淡出 | Media3 `MediaSessionService` + `ExoPlayer` + 自定义 Controller 桥接层 |
| 歌词 | LRC / YRC 逐字歌词、翻译、滚动、偏移、桌面歌词、状态栏歌词 | 自研 LyricParser + LyricEngine；悬浮窗 Service；RemoteViews 歌词通知 |
| 本地 | 扫描、分类（歌曲/文件夹/专辑/歌手）、标签编辑、封面修改、歌单、收藏 | MediaStore 查询；自研 ID3v2 / FLAC 标签读写；JSON 持久化歌单 |
| 云盘 | 上传、播放、删除、纠正匹配 | 云盘 API + SAF 文件选择 + 缓存文件上传 |
| 流媒体 | Subsonic / Navidrome / Jellyfin 多服务器 | Subsonic REST API（token 鉴权），多服务器配置与浏览 |
| 扩展 | 评论区、Last.fm Scrobble、下载、频谱、MV、声调变化 | 评论 API；Last.fm 2.0 签名 API；前台下载器；`TeeAudioProcessor` + FFT 自绘律动；ExoPlayer 视频；ExoPlayer 原生 Sonic 变调（0.1 半音精度） |

SPlayer 中 **PWA、桌面任务栏歌词、Electron 窗口** 属于桌面/浏览器形态，Android 端对应为：
- 桌面歌词 → 系统悬浮窗（可拖动、可锁定、可关闭）；
- 任务栏歌词 → 状态栏/通知栏歌词；
- PWA → 不适用，原生 APK 即为安装形态。

---

## 2. 架构设计

```mermaid
flowchart TB
    UI[Jetpack Compose UI<br/>Home / Search / Player / Lyrics / Local / Cloud / Mine] -->|StateFlow| VM[AppContainer]
    VM --> API[NeteaseApi<br/>OkHttp + CookieJar]
    VM --> SUB[SubsonicApi]
    VM --> LFM[LastFmApi]
    VM --> STORE[SettingsStore<br/>PlaylistStore<br/>LocalMusicRepository<br/>TagEditor]
    VM --> PM[PlayerManager<br/>MediaController Bridge]
    PM --> SVC[MusicService<br/>MediaSessionService + ExoPlayer]
    SVC --> DS[PlayerDataSourceFactory<br/>splayer:// 懒解析]
    DS --> API
    SVC --> AUX[AudioRenderersFactory<br/>DefaultAudioSink + AudioProcessorChain]
    PM --> PP[PlaybackParameters<br/>原生 Sonic 变调 ±12 半音 / 0.1 精度]
    AUX --> TEE[TeeAudioProcessor<br/>旁路 PCM]
    TEE --> SPEC[SpectrumAnalyzer<br/>FFT → 48 段能量]
    SPEC --> UI
    VM --> LY[LyricEngine<br/>LRC / YRC]
    LY --> OV[FloatingLyricService]
    LY --> NT[LyricNotificationManager]
    VM --> DL[DownloadManager]
```

### 2.1 播放队列的懒解析

播放列表可能包含数百首在线歌曲，逐首请求播放地址会非常慢。Android 端用一个自定义 `ResolvingDataSource`：

- 队列中的在线歌曲 URI 为 `splayer://song/{id}?level={quality}`；
- ExoPlayer 真正加载某首歌时才调用 `/song/url/v1` 解析真实 CDN 地址；
- 解析失败时按音质降级顺序自动重试；
- 本地歌曲直接使用 `file://`，Subsonic 歌曲直接使用带 token 的 `http(s)://` 地址；
- 切音质时替换当前 MediaItem 并保持进度重载，实现“切源/切音质”。

### 2.2 歌词

- `LyricParser` 同时解析 LRC、翻译 LRC、YRC 逐字时间轴；
- 显示文本优先使用 LRC 原文，逐字高亮使用 YRC 词时间，避免 YRC 拼接丢空格；
- `LyricEngine` 监听播放器快照，二分查找当前行，输出 `StateFlow<LyricLine>`；
- 全屏歌词用 `Canvas + clipRect` 做逐字/逐行高亮；
- 悬浮歌词使用自绘 View + WindowManager；
- 状态栏歌词使用 RemoteViews 通知，独立于媒体通知。

### 2.3 数据持久化

- 设置：Preferences DataStore，单键 JSON，便于扩展字段；
- Cookie：SharedPreferences + OkHttp `CookieJar`，支持 `MUSIC_U` 登录态；
- 歌单/收藏/历史/下载：`filesDir/library.json` 原子写入；
- 本地音乐：不复制歌曲，只保存 MediaStore 查询结果，播放时使用 content URI。

### 2.4 音频增强：变调与律动

- **变调**：`PlayerManager.setPitchFine(semitones)` 通过 ExoPlayer 原生 `PlaybackParameters(speed, 2^(半音/12))` 实现，底层为 Media3 Sonic（纯 Java），支持 ±12 半音、0.1 半音（10 音分）精度，整数半音提供快捷按钮。早期使用 `SoundTouchAudioProcessor` JNI 常驻处理器，pitch=0 时内部 FIFO 输出不足，触发 `AudioTrack underrun` 与 `IndexOutOfBoundsException(size=0)`，播放器进入 ERROR（表现为没声音/播一下就停），已彻底弃用并移除全部 JNI 依赖。
- `AudioRenderersFactory` 仍覆盖 `buildAudioRenderers()`，为 `DefaultAudioSink` 注入 `ProAudioProcessor`（EQ → 响度 → 软限幅）与 `TeeAudioProcessor`；任何 `AudioProcessor` 必须保持输入/输出帧数完全一致。
- **律动**：`TeeAudioProcessor` 旁路 PCM 到 `AudioBufferSink`，不修改输出音频，也不需要 `RECORD_AUDIO` 权限；`SpectrumAnalyzer` 做 Hann 窗 + 1024 点 radix-2 FFT + 对数分频得到 48 段能量，节流后写入 `StateFlow`。
- `RhythmState` 在播放线程从 48 段能量派生低频/中频/高频与节拍包络（低频相对滑动均值的突增视为鼓点，150ms 去抖），并把 1024 点 PCM 压成 64 点峰值包络；`MusicianVisualizer.kt` 用 Compose `Canvas` 绘制四种播放页视觉样式（融合律动 / 声波示波 / 黑胶共振 / 录音棚），样式选择持久化在 `Settings.playerVisualStyle`。

### 2.5 线程与生命周期

- UI 全部 Compose，状态由 `StateFlow` 驱动；
- 网络/文件 IO 在 `Dispatchers.IO`；
- 播放由前台 `MediaSessionService` 承载，锁屏/通知栏可控；
- 悬浮歌词由独立 Service 承载，关闭时同步写回设置。

---

## 3. 功能覆盖矩阵

| # | SPlayer 功能 | Android 实现 | 状态 |
| --- | --- | --- | --- |
| 1 | 扫码登录 | QR key/create/check 轮询，二维码 Bitmap 展示 | ✅ |
| 2 | 手机号登录 | 验证码 / 密码两种方式，验证码倒计时 | ✅ |
| 3 | Cookie 导入 | CookieJar 字符串导入并刷新账号 | ✅ |
| 4 | 每日签到 | `/dailySignin` / `/daily_signin` / `/yunbei/sign` 兼容探测 | ✅ |
| 5 | 云贝签到 | `/yunbei/sign`、`/yunbei/tasks/receipt` 兼容探测 | ✅ 取决于 API 版本 |
| 6 | 桌面歌词 | 系统悬浮窗，可拖动、锁定、关闭、字号/翻译同步 | ✅ Android 等价 |
| 7 | 状态栏歌词 | RemoteViews 通知实时显示当前行/下一行 | ✅ Android 等价 |
| 8 | 本地播放器模式 | 设置开关，主页/音乐馆/歌词停止联网 | ✅ |
| 9 | 封面主题色 | Palette 提取封面主色，全屏渐变 | ✅ |
| 10 | Light/Dark/Auto | Material3 三模式 + 动态取色 | ✅ |
| 11 | 本地歌曲管理 | MediaStore 扫描，按歌曲/文件夹/专辑/歌手分类 | ✅ |
| 12 | 标签编辑与封面 | MP3 ID3v2.3/2.4 读写、FLAC Vorbis Comment + Picture | ✅ MP3/FLAC |
| 13 | 新建/重命名/删除歌单 | 本地歌单 JSON + 云端歌单 API | ✅ |
| 14 | 收藏歌曲/歌单/歌手 | 本地收藏 + 云端 like/subscribe + 歌手关注 | ✅ |
| 15 | 云盘上传 | SAF 选文件 → 缓存 → multipart 上传 | ✅ |
| 16 | 云盘播放/删除 | 云盘列表即队列，支持删除 | ✅ |
| 17 | 云盘纠正匹配 | 搜索候选歌曲后调用 `/cloud/match` | ✅ |
| 18 | Subsonic 多服务器 | 添加/删除服务器、专辑/歌手/歌单/搜索/播放/封面 | ✅ |
| 19 | 逐字歌词 | YRC 词时间轴，Canvas 局部高亮 | ✅ |
| 20 | 歌词翻译/滚动/偏移 | 翻译合并、自动滚动、±0.5s 偏移、字号调整 | ✅ |
| 21 | MV 播放 | 独立 ExoPlayer + PlayerView | ✅ |
| 22 | 音乐频谱 | `TeeAudioProcessor` 旁路 PCM + FFT，48 段能量，四种音乐人播放页样式，无需录音权限 | ✅ |
| 40 | 声调变化 | ExoPlayer 原生 Sonic 变调 ±12 半音 / 0.1 精度，0 为原调，设置持久化 | ✅ |
| 23 | 淡入淡出 | 播放/暂停音量渐变 | ✅ |
| 24 | 评论区 | 歌曲/歌单/专辑/MV 评论列表、发表、点赞 | ✅ |
| 25 | Last.fm Scrobble | 签名 API、Now Playing、Scrobble | ✅ 需自备 API Key |
| 26 | 每日推荐/推荐歌单 | 首页聚合接口，失败单源降级 | ✅ |
| 27 | 排行榜/新歌/轮播 | 首页聚合 + 音乐馆分类 | ✅ |
| 28 | 搜索/热搜/建议 | 六类搜索 Tab、防抖建议、历史记录 | ✅ |
| 29 | 歌单详情 | 播放全部、下载全部、收藏、编辑名称/简介、删除、评论 | ✅ |
| 30 | 专辑/歌手详情 | 专辑曲目、歌手歌曲/专辑、歌手关注 | ✅ |
| 31 | 私人 FM | 拉取推荐流、换一批、播放全部 | ✅ |
| 32 | 相似歌曲 | 当前歌曲相似推荐弹窗 | ✅ |
| 33 | 下载 | 单曲/歌单批量下载、质量选择、进度、取消、下载管理 | ✅ |
| 34 | 播放控制 | 队列、随机、单曲/列表循环、上一首/下一首、倍速、定时停止、AB 循环 | ✅ |
| 35 | 最近播放 | 本地历史记录，去重、上限 300 条 | ✅ |
| 36 | 账号中心 | 资料、关注/粉丝、每日签到、云贝、刷新、退出 | ✅ |
| 37 | i18n | 中英文资源骨架预留 | ⚠️ 界面中文，未逐条英译 |
| 38 | PWA | 不适用原生 APK | — |
| 39 | 电台/节目 | SPlayer README 未列为主功能 | — |

---

## 4. 里程碑与执行顺序

1. **脚手架**：Gradle 8.9 + AGP 8.7.3 + Kotlin 2.0.21 + Compose BOM 2024.12.01，跑通空 APK。
2. **数据层**：模型、Json 解析、SettingsStore、CookieJar、NeteaseApi、SubsonicApi、LastFmApi。
3. **本地层**：MediaStore 扫描、歌单持久化、MP3/FLAC 标签编辑器、下载器。
4. **播放层**：MusicService、PlayerManager、懒解析 DataSource、频谱、Scrobble、ExoPlayer 原生变调。
5. **歌词层**：解析、引擎、悬浮窗、通知栏歌词。
6. **UI 层**：主题、组件、首页、搜索、播放器、全屏歌词、本地、云盘、我的、设置、评论、MV、Subsonic、FM、下载。
7. **验证**：编译 → 单元测试 → 模拟器安装 → 本地音频播放 → 本地 HTTP Mock API 全链路验证（登录、首页、搜索、歌单、评论、歌词、下载、悬浮歌词、通知栏歌词）。
8. **交付**：APK、README、蓝图、截图。

---

## 5. 风险与处理

| 风险 | 处理 |
| --- | --- |
| 网易云第三方 API 不随项目分发 | 设置页可配置 API 地址；未配置时完整使用本地播放；README 给出部署方式 |
| 公共 API 不可信、可能泄露账号 | 默认直连网易云官方接口，登录仍取决于第三方服务条款；设置中可改自建 NeteaseCloudMusicApi |
| 在线歌曲无版权/需要登录 | 音质降级重试；错误 Toast；切源按钮 |
| 逐字歌词格式不完全统一 | 同时兼容 LRC/YRC，显示文本优先 LRC，高亮优先 YRC |
| Android 分区存储导致标签写入失败 | 捕获异常提示；下载目录位于应用专属外部目录可写 |
| `Visualizer` 需要录音权限且部分环境拿不到数据 | 改用 `TeeAudioProcessor` 直接从输出流旁路 PCM，不需要权限；仅无数据时回退到基于播放位置的动画 |
| Media3 1.4.1 无 `setAudioProcessorChain` | 自定义 `RenderersFactory` 注入 `DefaultAudioSink`，处理器常驻激活保证运行时变调生效 |
| 悬浮窗权限 | 设置中引导到系统授权页，返回后 onResume 自动启动 |
| 第三方 API 版本差异（签到/云贝/FM） | 多端点探测，失败给出明确提示 |

---

## 6. 验收口径

- 冷启动无崩溃，空 API 时可完整使用本地音乐；
- 配置 API 后可登录、浏览、搜索、播放、看评论、下载；
- 本地音频可播放、分类、收藏、加入歌单、编辑 MP3/FLAC 标签；
- 歌词逐字高亮、翻译、滚动、偏移、全屏/悬浮/通知栏三种形态；
- 四种音乐人播放页样式实时跟随 PCM，变调 ±12 半音（0.1 精度）生效且设置重启后保留；
- 播放服务在后台/锁屏持续，通知栏可控；
- `./gradlew :app:testDebugUnitTest` 与 `:app:assembleDebug` 均通过。
---

## 7. SPlayer-Next 全量同步后的架构补充

- **多平台音源层**：`PlatformApi` 与 `PlatformCrypto` 与网易云 `NeteaseApi` 并列，搜索页按平台分流；`Song` 用 `platformId` / `mediaId` / `platformAlbumId` 承载非网易云字符串 ID。播放 URI 内嵌歌曲 JSON，`PlayerDataSourceFactory` 按 `source` 解析直链并缓存预解析结果。
- **流媒体层**：`JellyfinApi` 统一 Jellyfin / Emby 同源协议，`StreamingServer` 与 `SubsonicServer` 一样存于 DataStore；`streamUrl` / `coverUrl` 由服务端配置即时拼装。
- **播放器增强**：队列状态同时保存在 `PlayerManager._queue`、Media3 播放列表与 DataStore；拖拽排序通过 `moveMediaItem` 同步；切歌前由 ticker 触发直链预解析、交叉淡入淡出与相似歌曲续播。
- **歌词统一入口**：`LyricParser.parseAny` 负责格式识别，覆盖本地同名歌词库；网络歌词按平台走 QRC / KRC / LRC 解密链路；繁简转换放在展示层，不污染缓存文档。
- **后台调度**：`CacheCleanupWorker` 由 WorkManager 每日触发，只清理过期超过 7 天的缓存，近期 stale 数据保留用于断网降级。


## 8. 桌面能力 Android 形态与专业音频架构

### 8.1 功能语义映射（不照搬 UI，保留功能价值）

| 桌面形态 | Android 原生形态 | 设计理由 |
| --- | --- | --- |
| Windows 任务栏歌词 | AppWidget + 锁屏媒体页 + 状态栏歌词 + 悬浮窗 | Android 桌面小组件是唯一常驻入口；锁屏通知是系统级媒体页，无需解锁 |
| Discord RPC | 正在播放分享卡片 + Last.fm / ListenBrainz + NOW_PLAYING 广播 | Android 无游戏状态面板，改为“对外分享 + 双端打点 + 本地广播” |
| 插件 / MCP / HTTP | LAN HTTP REST + MCP Streamable HTTP + 网页控制台 + Intent + Deep Link | 手机常在同 Wi-Fi，HTTP 最通用；MCP 让桌面 AI 直接控制手机播放 |
| 全局快捷键 | 媒体键 / 蓝牙 / 车机 + Quick Settings Tile + 悬浮球手势 | 系统按键覆盖耳机场景，Tile 覆盖全局一键，悬浮球覆盖触屏场景 |

### 8.2 音频处理链（关键约束：等帧数）

```
解码 PCM
  → ProAudioProcessor
      10 段 Biquad EQ（shelf/peaking，31Hz~16kHz）
      → 响度归一化（RMS 反馈，目标 LUFS）
      → 软限幅（tanh，阈值 0.89）
  → TeeAudioProcessor（旁路采样）
      → FFT / 48 段频谱 → 律动可视化
      → BPM 起始点检测 / chroma 调性 / 峰值与 RMS
  → AudioTrack
```

变调仍在链路之外，由 `PlaybackParameters(speed, 2^(semi/12))` 承担，精度 0.1 半音。
**任何 AudioProcessor 都必须保持输入/输出帧数完全一致**——这是 SoundTouch underrun 事故的根本教训，
`ProAudioTest.processorPreservesFrameCountFor16Bit` 用连续 5 块不同长度数据做回归保护。

### 8.3 遥控线程模型

RemoteControlService 在 IO 协程接受 TCP 连接；HTTP 路由里只有搜索走 IO；
所有 `MediaController` 调用由 `CommandDispatcher` 统一 `withContext(Dispatchers.Main.immediate)`，
避免 “MediaController method is called from a wrong thread”。

---

## 9. 音乐人视觉设计（2026-12-06）

### 9.1 设计目标

从「能播放音乐」升级为「对音乐人友好」：播放页与全局视觉都由真实音频信号驱动，而非装饰性假动画。

### 9.2 律动数据链

`TeeAudioProcessor` 旁路 PCM → `SpectrumAnalyzer`（Hann 窗 + 1024 点 FFT + 对数分频）48 段能量 → `RhythmState`（低频/中频/高频、beat 包络、64 点波形包络）→ `MusicianVisualizer` Canvas 自绘。低频相对滑动均值的突增视为鼓点，150ms 最小间隔去抖。

### 9.3 四种播放页视觉样式

| 样式 | 视觉语言 | 适用 |
| --- | --- | --- |
| 融合律动 FUSION | 唱针 + 呼吸光环 + 径向频谱 + BPM/KEY/电平带 | 默认，兼顾美感与信息 |
| 声波示波 WAVE | 示波器 PCM 波形 + 波形进度条（点击/拖动跳转） | 关注波形与瞬态 |
| 黑胶共振 VINYL | 唱片沟槽纹理 + 径向频谱 + 唱针落点 | 纯聆听氛围 |
| 录音棚 CONSOLE | BPM / KEY / PEAK + 频谱柱仪表盘 | 音乐人制作视角 |

样式选择持久化在 `Settings.playerVisualStyle`，播放页「更多」面板与设置页均可切换。早期 `spectrumStyle`（频谱柱/波形/圆环）与 `SpectrumBars.kt` 因无实际消费者已删除。

### 9.4 全局音乐化

- `Theme.kt`：铜管暖色作为 tertiary 第二强调色，暗场背景加深至 `#0A0A0E`，`MusicTypography` 收紧标题字距；
- `MusicDesign.kt`：`MusicBeat` 节拍化间距（SIXTEENTH 4dp / EIGHTH 8dp / QUARTER 16dp / HALF 32dp / BAR 64dp）、`MusicMood` 全局正在播放状态、`MusicAmbience` 氛围层、`PlayingBars` 微型均衡器；
- `Components.kt`：封面细描边封套质感、歌单封面播放量角标、章节标题铜管小节线、歌曲行正在播放高亮 + 均衡器、MiniPlayer 律动能量线与呼吸圈。

### 9.5 导航调整

云盘从底部导航移至「我的 → 云盘」，底部导航精简为发现 / 音乐馆 / 本地 / 我的四项。

内容由AI生成

---
AIGC:
  Label: "1"
  ContentProducer: 001191340100MA8QP9WJ5400000
  ProduceID: e9731a11-fb5c-427b-9bd7-a3355156ad21:9fe31ac2-a84e-4071-95f7-776b3ad838d0
  ReservedCode1: ""
  ContentPropagator: 001191340100MA8QP9WJ5400000
  PropagateID: e9731a11-fb5c-427b-9bd7-a3355156ad21:9fe31ac2-a84e-4071-95f7-776b3ad838d0
  ReservedCode2: ""
---
