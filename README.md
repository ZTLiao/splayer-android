# SPlayer for Android

一个基于 [SPlayer](https://github.com/SPlayer-Dev/SPlayer) 与 [SPlayer-Next](https://github.com/SPlayer-Dev/SPlayer-Next) 功能设计、用 **纯 Android 原生技术** 重写的音乐播放器。

Kotlin · Jetpack Compose · Media3 ExoPlayer · OkHttp · Coroutines  
没有 WebView、没有 React Native、没有 Flutter。

应用图标参考 [SPlayer](https://github.com/SPlayer-Dev/SPlayer) 的造型，配色改为本项目主题紫 `#7C4DFF`。

> 截图中的封面/歌手/歌词来自本地 Mock API，用于验证完整链路，不代表真实曲库。

| 首页 | 播放页 | 逐字歌词 |
| --- | --- | --- |
| ![首页](docs/screenshots/home.jpg) | ![播放页](docs/screenshots/player.jpg) | ![歌词](docs/screenshots/lyrics.jpg) |

| 我的 | 搜索 | 歌单 |
| --- | --- | --- |
| ![我的](docs/screenshots/mine.jpg) | ![搜索](docs/screenshots/search.jpg) | ![歌单](docs/screenshots/playlist.jpg) |

| 浅色主题 | 推荐歌单 | 下载管理 |
| --- | --- | --- |
| ![浅色](docs/screenshots/light_home.jpg) | ![推荐](docs/screenshots/home_scroll.jpg) | ![下载](docs/screenshots/downloads.jpg) |

---

## 功能

### 账号与内容
- Cookie 导入登录（唯一在线登录方式）、退出登录；扫码与手机号登录因网易云原生层风控限制已移除
- 每日签到、云贝签到（按 API 版本兼容探测）
- 每日推荐、推荐歌单、热门歌单、排行榜、新歌速递、轮播 Banner
- 搜索（综合/歌曲/专辑/歌手/歌单/MV）、热搜、搜索建议、最近搜索
- 歌单详情、专辑详情、歌手详情、相似歌曲、私人 FM
- 歌单收藏/订阅、歌曲收藏、歌手关注、歌单编辑（名称/简介）、删除
- 评论列表、发表评论、点赞

### 本地音乐
- MediaStore 扫描，按歌曲、文件夹、专辑、歌手分类与筛选
- 本地 MP3 ID3v2.3/2.4 标签读取与写入、FLAC Vorbis Comment 与封面写入
- 本地歌单新建、重命名、删除、添加/移除歌曲
- 收藏歌曲、最近播放历史（去重，最多 300 条）

### 播放
- Media3 `MediaSessionService` 前台播放，锁屏/通知栏/耳机控制
- 队列、随机播放、单曲循环/列表循环、上一首/下一首、进度拖动
- 倍速 0.5x–2x、定时停止、AB 循环
- 音质选择与在线歌曲懒解析、失败自动降级、切音质/重试
- 淡入淡出、播放错误提示
- **音乐人播放器 · 全局音乐化视觉**：播放页重做为「唱针 + 光环 + 仪表」的音乐人视觉系统，四种可切换样式（融合律动 / 声波示波 / 黑胶共振 / 录音棚）；全 App 共享铜管暖色第二强调、节拍化间距、封面派生氛围光晕，列表与迷你播放条同步显示正在播放的均衡器呼吸
- **云盘入口**：从底部导航移至「我的 → 云盘」
- **本地音乐库入口**：从底部导航移至「我的 → 本地音乐」，底部导航精简为发现 / 音乐馆 / 我的三项
- **VIP 歌曲标记**：对齐 SPlayer-Next 的 `fee` 语义，会员曲（fee=1）与数字专辑曲（fee=4）在歌曲列表与播放页显示铜管色烫金小徽标 VIP / EP
- **低调账号入口**：登录不在「我的」页资料卡显眼位置，收敛为「更多」分组末尾的灰色小字「账号」，仅需要同步在线歌单的用户才会进入；未登录时资料卡显示中性的「本地音乐库」
- **真实律动可视化**：`TeeAudioProcessor` 旁路 PCM + 自研 FFT 派生低频/中频/高频与节拍包络，驱动播放页四种视觉样式与全局氛围，**无需录音权限**
- **声调变化**：`-12 ~ +12` 半音、**0.1 半音（10 音分）精度**，`0` 为原调，设置自动持久化（ExoPlayer 原生 pitch / Sonic，稳定无 JNI 风险）
- **专业音频工作台**：10 段参量 EQ（9 组预设）、响度归一化（EBU R128 目标 -23~-9 LUFS）、软限幅、实时电平表 / BPM / 调性识别
- 网络类播放错误自动重试一次，减少真机网络抖动导致的中断

### 歌词
- LRC 与 YRC 逐字歌词、翻译、罗马音解析
- 全屏歌词滚动、逐字/逐行高亮、点击跳转、±0.5s 偏移、字号调节
- 桌面歌词悬浮窗：可拖动、可锁定、可关闭、跟随播放
- 状态栏歌词：通知栏显示当前行与下一行
- **桌面歌词小组件**：添加 AppWidget 后常驻显示封面、歌名、当前歌词与播放控制（对应 Windows 任务栏歌词）
- **锁屏歌词**：锁屏媒体页以公共可见的大字布局显示逐行歌词
- **正在播放分享**：生成 1080×1080 分享卡片，一键分享到任意 App

### SPlayer-Next 功能同步
- **官方 API 直连**：搜索、推荐、歌单、歌词、歌曲 URL 等全部走 `music.163.com` / `interfacepc.music.163.com` 官方协议（eapi / weapi），不再依赖第三方中转节点
- **缓存策略对齐**：内存缓存 2 分钟、LRU 200 条、只缓存 `code=200`，磁盘缓存作为冷启动与断网兜底
- **QRC 逐字歌词**：支持 QQ 音乐 QRC 词级时间轴，与 LRC / YRC / TTML 统一解析；Netease、TTML、QQ 歌词链路依次兜底
- **听歌统计**：播放次数、常听歌手/歌曲、最近 7 天活动、API 缓存占用与清理
- **继续收听**：首页按播放历史快速续播，不依赖网络
- **外部音频打开**：支持从文件管理器或其他 App 以 `audio/*` 分享音频进来直接播放
- **QQ 音乐 / 酷狗音源**：搜索页平台切换，`zzc` 签名 / 酷狗网关签名直连，QRC 与 KRC 逐字歌词；匿名态受版权限制时自动匹配网易云音源兜底
- **Jellyfin / Emby**：服务器添加、登录、最近歌曲 / 专辑 / 歌手 / 歌单浏览、播放与收藏（同源协议适配）
- **播放增强**：队列长按拖拽排序、队列断点恢复、下一首直链预解析缓存、自动混音与切歌交叉淡入淡出
- **歌词与本地化**：LRC / QRC / YRC / TTML / LYS / ASS / SRT 本地歌词库、繁体转换、9:16 歌词海报保存相册、中英文基础词条框架
- **辅助能力**：跳过关键词 / 显式标记、WorkManager 每日缓存清理、封面淡入淡出、播放页沉浸模式

### 网络与 DNS
- 内置 **DoH（DNS over HTTPS）** 解析：阿里 `dns.alidns.com` 优先、腾讯 `doh.pub` / Cloudflare 兜底，保证官方 API 与封面域名在真机移动数据下也能解析
- DoH 结果缓存 5 分钟；DoH 不可用时自动回退系统 DNS；IP 字面量与 localhost 直接走系统解析
- API 请求、歌曲下载、封面图片加载均走 DoH；网络失败时给出明确提示
- 说明：早期真机问题是 DNS 解析失败而非证书；默认已改为官方 API 直连，仅当你自建 NeteaseCloudMusicApi 时才需要填写自定义地址

### 电视 TV 与稳定性
- Android TV 兼容：声明 `LEANBACK_LAUNCHER` 入口，触摸/相机/GPS 非必需，支持遥控器方向键与确定键导航
- 遥控器焦点：关键控件聚焦时显示主题紫色描边；TV 大屏下卡片按观看距离放大
- 全局异常捕获：所有线程未捕获异常写入本地并展示在首页「异常日志」入口（带数量角标）
- 主线程异常自动记录并重启回首页，不弹系统「应用已停止」，子线程异常只记录不退出进程
- 异常详情包含时间、线程、类名、消息与完整堆栈，可一键清空

### 云盘 / 流媒体 / 扩展
- 云盘列表、播放、上传、删除、纠正匹配
- Subsonic / Navidrome 多服务器：添加/删除、专辑/歌手/歌单、搜索、播放、封面、Scrobble
- 单曲下载、歌单批量下载、下载质量选择、进度/取消/下载管理
- Last.fm：Now Playing、Scrobble、Love/Unlove API
- 本地播放器模式：关闭在线内容与歌词联网
- 封面主色自适应、Material You 动态取色、Light/Dark/Auto

完整的“功能 → 实现 → 状态”对照见 [docs/BRAINSTORM.md](docs/BRAINSTORM.md)；所有文档的导航入口见 [docs/README.md](docs/README.md)。

---

## 快速开始

### 环境
- JDK 17
- Android SDK Platform 35 / Build-Tools 35
- Android Studio Ladybug 或命令行 Gradle

### 构建

Debug 包：

```bash
./gradlew :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

Release 包（需先配置签名，见下）：

```bash
./gradlew :app:assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

签名配置：复制 `keystore.properties.example` 为 `keystore.properties`，填入你自己的 keystore 路径与密码；密钥文件放在 `keystore/` 下。两者均已被 `.gitignore` 排除，**不会提交到仓库，请务必自行备份**，否则无法用同一签名更新已安装用户。未配置时仍可构建出未签名的 release 包。

> v1.0.0 正式包已在 [GitHub Releases](https://github.com/ZTLiao/splayer-android/releases) 发布，APK 本身不入库。校验：MD5 `7c6bf7829d81e8d78a77616418a14017`，SHA-256 `f138fb4ee188335f72eddcb4c91fdfc2328454b6b43b675b4051439bfe6a8a22`，签名证书 SHA-256 `fe3baf7523dad43434c83f6080982436d89e265096c68d79d81606b1253580e8`。

验证签名：

```bash
$ANDROID_HOME/build-tools/35.0.0/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

安装：

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

### 配置音乐 API

App 默认直连网易云官方 API（对齐 SPlayer-Next），**开箱即可使用浏览/搜索/播放/歌词等在线功能**，无需配置，也不再依赖第三方中转节点。

如果你有自己的 [NeteaseCloudMusicApi](https://www.npmjs.com/package/NeteaseCloudMusicApi) 服务，也可以手动切换：

```bash
npx NeteaseCloudMusicApi
# 默认 http://localhost:3000
```

然后在 App 中进入 **我的 → 设置 → 自定义 API 地址**，填入自建服务器地址并保存（设置页提供"保存并测试"验证连通性）。

- 真机：填写电脑局域网地址，例如 `http://192.168.1.10:3000`
- 模拟器：使用宿主机映射地址 `http://10.0.2.2:3000`
- 开发快捷方式：

```bash
adb shell am start -n com.splayer.android/.MainActivity \
  --es api_base "http://10.0.2.2:3000"
```

> 不配置网络也能完整使用：本地扫描、播放、歌单、收藏、标签编辑、歌词（同名 `.lrc` 文件）、下载管理。

### 本地歌词
在音频文件旁放置同名 `.lrc`，例如：

```text
/sdcard/Music/晴天.mp3
/sdcard/Music/晴天.lrc
```

本地播放时会自动读取，无需网络。

---

## 项目结构

```text
app/src/main/java/com/splayer/android/
├── MainActivity.kt              # 入口，支持 api_base 调试参数
├── SPlayerApplication.kt        # 最早期安装全局异常捕获
├── util/
│   ├── CrashReporter.kt         # 全局异常捕获、持久化、自动恢复
│   ├── DohDns.kt                # DoH DNS 解析（修复真机 DNS 失败）
│   └── TvUtil.kt                # TV 检测与遥控器焦点修饰
├── di/AppContainer.kt           # 轻量依赖容器
├── data/
│   ├── api/NeteaseApi.kt        # 网易云 API 客户端与解析
│   ├── model/                   # Song/Playlist/Album/Lyric...
│   ├── local/                   # MediaStore、歌单持久化、MP3/FLAC 标签编辑
│   ├── subsonic/SubsonicApi.kt
│   ├── lastfm/LastFmApi.kt
│   ├── prefs/                   # Settings DataStore、CookieJar
│   └── AccountRepository.kt
├── playback/
│   ├── MusicService.kt          # MediaSessionService + ExoPlayer
│   ├── PlayerManager.kt         # 队列、AB、睡眠、淡入淡出、Scrobble
│   ├── PlayerDataSourceFactory.kt # splayer:// 懒解析 + 音质降级
│   ├── DownloadManager.kt
│   ├── AudioSpectrum.kt          # TeeAudioProcessor sink + 律动状态源
│   ├── SpectrumAnalyzer.kt       # Hann 窗 + radix-2 FFT + 对数分频
│   └── AudioRenderersFactory.kt  # 注入自定义 AudioProcessorChain
├── lyric/
│   ├── LyricParser.kt           # LRC/YRC/翻译
│   ├── LyricEngine.kt
│   ├── FloatingLyricService.kt  # 桌面歌词
│   ├── FloatingLyricView.kt
│   └── LyricNotificationManager.kt
└── ui/
    ├── SPlayerApp.kt            # 导航与主框架
    ├── theme/Theme.kt
    ├── components/
    └── screens/                 # 首页/搜索/播放/歌词/本地/云盘/我的/设置...
```

### 技术要点

- **播放队列懒解析**：在线歌曲在 ExoPlayer 真正加载时才解析 CDN 地址，支持音质降级。
- **MediaController 桥接**：UI 不直接持有 ExoPlayer，全部命令通过 Media3 Session，后台播放与锁屏控制天然可用。
- **逐字歌词**：YRC 词时间轴 + Canvas 裁剪高亮；显示文本优先 LRC 原文，避免空格丢失。
- **标签编辑**：自研 ID3v2.3/2.4 与 FLAC 元数据块读写，不依赖 JAudioTagger。
- **持久化**：设置用 DataStore；歌单/历史/下载用原子 JSON 文件；Cookie 用持久化 CookieJar。
- **变调稳定性**：变调与倍速统一通过 ExoPlayer 原生 `PlaybackParameters(speed, 2^(半音/12))` 实现（底层 Sonic，支持小数半音）。音频链为 `ProAudioProcessor`（EQ → 响度 → 软限幅）→ `TeeAudioProcessor`（律动/分析）。早先用 SoundTouch JNI 处理器常驻激活，pitch=0 时内部 FIFO 导致输出不足，触发 `AudioTrack underrun` 与 `IndexOutOfBoundsException(size=0)`，播放器进入 ERROR（表现为没声音/播一下就停），已弃用。
- **律动可视化**：`TeeAudioProcessor` 复制输出 PCM 而非用 `Visualizer`，因此无需 `RECORD_AUDIO` 权限；Hann 窗 + 1024 点 FFT + 对数分频得到 48 段能量，Compose `Canvas` 自绘四种播放页视觉样式。
- **音乐人视觉**：`RhythmState` 在播放线程从 48 段能量派生低频/中频/高频能量与节拍包络（低频相对滑动均值的突增视为鼓点，150ms 最小间隔去抖），并把 1024 点 PCM 压成 64 点峰值包络供示波器使用；`MusicianVisualizer.kt` 提供 `PulseBackdrop`（呼吸光晕）、`VinylResonance`（唱片沟槽 + 径向频谱 + 唱针）、`OscilloscopeWave`、`WaveformSeekBar`（每首歌确定性波形 + 播放部分高亮 + 点击/拖动跳转）、`ProInfoStrip` / `ProConsole`，样式选择持久化在 `Settings.playerVisualStyle`。

---

## 测试与验证

单元测试：

```bash
./gradlew :app:testDebugUnitTest
```

已覆盖歌词解析/逐字时间/偏移/当前行定位（含 QRC）、JSON 解析层的类型容错、FFT 频谱分析、DoH IP 直连回退，以及 DSP 滤波器增益、EQ 帧长保持、软限幅、精细变调倍率、Media3 处理器等帧数一致性，共 31 个用例（外网 DoH 用例在无外网环境自动跳过）。

模拟器全功能回归测试（24 个模块，含播放/歌词/评论/登录/下载/本地歌单等）、音乐人播放器改版回归与音频增强回归见 [docs/REGRESSION.md](docs/REGRESSION.md)。

构建验证：

```bash
./gradlew :app:assembleDebug
```

本次开发还在 Android 36 模拟器上完成了真机链路验证：
- 本地 WAV 扫描、播放、同名 LRC 歌词；
- 本地 HTTP Mock API：首页、搜索、歌单、评论、Cookie 导入登录、云盘列表、逐字歌词；
- 播放通知、状态栏歌词通知、桌面歌词悬浮窗；
- 在线/本地下载落盘与下载管理。

---

## 已知限制

- **官方 API 依赖网易云服务可用性**。默认已直连官方接口；如需完全自主可控，可切换到自建 NeteaseCloudMusicApi。
- **SPlayer-Next 桌面专属能力未移植**：插件/MCP/HTTP 控制、Discord RPC、全局快捷键、Windows 任务栏歌词等，详见 [docs/SPLAYER_NEXT_GAP.md](docs/SPLAYER_NEXT_GAP.md)。
- **i18n**：已提供中英文基础词条框架与设置切换，业务页面文案仍在逐步接入。
- 标签编辑目前支持 **MP3 / FLAC**；M4A、OGG 等格式会提示不支持。
- 云贝签到、私人 FM 等接口在不同 NeteaseCloudMusicApi 版本中路径可能不同，已做兼容探测但取决于服务器版本。
- 变调基于 ExoPlayer 原生 `PlaybackParameters`（Sonic），支持 `-12 ~ +12` 半音、0.1 半音（10 音分）精度，UI 提供整数半音快捷按钮与精细滑块，设置自动持久化。
- 全局异常捕获（零崩溃护栏）：协程（网络、轮询等）里未捕获的异常只记录、不退出进程，避免一次网络抖动就闪崩；主线程原生异常仍会记录后自动重启到首页。播放队列已持久化，重启后可恢复；异常详情可在首页查看。
- 在线登录仅支持 Cookie 导入：`我的 → 账号 → 导入网易云 Cookie`。扫码与手机号登录因网易云原生层风控（验证页要求官方 App 的 MNB 桥接）无法在第三方客户端完成，已移除。登录页内置「如何获取 Cookie？」分步说明。
- Android TV 兼容：声明 `LEANBACK_LAUNCHER` 与非必需触摸/摄像头/GPS 特性；通用组件层统一适配遥控器——`musicPress`、`MusicIconButton`、`IconButton`、`clickable`、`BackButton` 在 TV 上自动可聚焦并显示紫色焦点框，卡片按 1.35× 放大，首页进入即把焦点交给搜索按钮。手机端行为完全不变。Debug 构建可用 `adb shell setprop debug.splayer.force_tv 1` 在手机上回归 TV 分支。
- 桌面歌词/状态栏歌词是 Android 形态的等价实现，不是 Windows 任务栏歌词。

---

## 免责声明

本项目仅用于个人学习与研究，参考 [SPlayer](https://github.com/SPlayer-Dev/SPlayer) 的功能设计重新实现，不含 SPlayer 源码。
在线音乐内容来自第三方 API 与网易云音乐服务，请遵守相关服务条款与版权法律，不要用于商业或非法用途。
本项目不内置任何账号、Cookie 或 API 密钥；默认直连网易云官方 API，可在设置中替换为自建服务。

## License

AGPL-3.0-or-later，与 SPlayer 项目保持一致的开源精神。

第三方组件许可：

| 组件 | 用途 | 许可 |
| --- | --- | --- |
| Media3 / ExoPlayer | 播放、变调（Sonic）、`TeeAudioProcessor` 律动 | Apache-2.0 |

早期版本曾集成 SoundTouch JNI 做变调，因稳定性问题已移除，改由 ExoPlayer 原生 pitch 参数实现。

## 致谢

- [SPlayer](https://github.com/SPlayer-Dev/SPlayer) / [SPlayer-Next](https://github.com/SPlayer-Dev/SPlayer-Next)：功能设计参考与灵感来源，本项目不含其源码。
- [AndroidX Media3](https://developer.android.com/media/media3)、[Jetpack Compose](https://developer.android.com/jetpack/compose)、[OkHttp](https://square.github.io/okhttp/)、[Coil](https://coil-kt.github.io/coil/)：核心依赖。

本项目由 AI 辅助生成，已通过单元测试与模拟器回归验证。
