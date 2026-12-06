# SPlayer-Next 功能差异与同步记录

对比对象：`https://github.com/SPlayer-Dev/SPlayer-Next`（v1.2.1）与当前纯 Android 原生项目。

## 一、结论

SPlayer-Next 是 SPlayer 的桌面端后继项目。当前 Android App 已完成 SPlayer-Next 可落地能力的全量同步：在线网易云内容、扫码/手机号登录、云盘、下载、本地音乐与标签编辑、逐字歌词、律动频谱、变速变调、AB 循环、Subsonic/Navidrome、Last.fm、TV 兼容、全局异常捕获、DoH。

本轮优先同步两类差异：

1. **接口与网络架构**：SPlayer-Next 直连网易云官方 API（weapi/eapi），不走第三方中转；已在 `NeteaseOfficialApi.kt` 中移植，缓存策略对齐 2 分钟 / LRU 200 / 仅缓存 code=200。
2. **可在 Android 原生形态落地的用户功能**：补齐听歌统计、QRC 逐字歌词、API 缓存统计、首页「继续收听」、外部音频文件打开。
3. **第二批同步**：QQ 音乐 / 酷狗音源、Jellyfin / Emby、队列拖拽与断点恢复、下一首预加载与自动混音、多格式本地歌词库、歌词海报、简繁转换、中英文基础 i18n、跳过关键词 / 显式标记、缓存调度、封面过渡与沉浸模式。

桌面专属能力已按功能语义映射到 Android 原生形态并全部实现：
- Windows 任务栏歌词 → AppWidget 桌面歌词 + 锁屏媒体页歌词（公共可见通知）
- Discord RPC → “正在播放”分享卡片 + Last.fm / ListenBrainz 双端 scrobble + NOW_PLAYING 状态广播
- 插件 / MCP / HTTP 控制 → 局域网 HTTP REST + MCP Streamable HTTP + 网页控制台 + Tasker/ADB 广播 Intent + `splayer://` 深链
- 全局快捷键 → 媒体键 / 蓝牙耳机 / 车机按键 + Quick Settings 快捷磁贴 + 悬浮歌词球手势控制

## 二、功能对照表

| 功能 | SPlayer-Next | 当前 Android App | 处理 |
| --- | --- | --- | --- |
| 网易云官方 API 直连 | ✅ weapi/eapi/xeapi | ❌ 原走第三方公共节点 | ✅ 本轮已同步 |
| 2 分钟内存缓存 + LRU 200 | ✅ | ⚠️ 10 分钟 + 120 条 | ✅ 本轮已对齐 |
| 搜索 / 推荐 / 歌单 / 歌词 / URL | ✅ | ✅ | ✅ 已映射到官方接口 |
| QQ 音乐 / 酷狗搜索与播放 | ✅ | ✅ 平台切换搜索 + 直链解析 + 歌词 + 版权兜底 | ✅ 本轮已同步 |
| Jellyfin / Emby 流媒体 | ✅ | ✅ 服务器管理、登录、歌曲/专辑/歌手/歌单、播放 | ✅ 本轮已同步 |
| 听歌统计页 | ✅ Stats | ❌ | ✅ 本轮新增 |
| QRC 逐字歌词 | ✅ | ⚠️ 仅 LRC/YRC/TTML | ✅ 本轮新增解析 |
| 本地歌词库多格式 | ✅ ttml/lrc/lys/ass/srt | ✅ `LyricParser.parseAny` 自动识别 7 种格式 | ✅ 本轮已同步 |
| 播放队列拖拽排序 | ✅ | ✅ 长按拖动 + Media3 同步 | ✅ 本轮已同步 |
| 多音源恢复 / 下一首预加载 | ✅ | ✅ 队列断点恢复 + 直链预解析缓存 + 第三方版权兜底 | ✅ 本轮已同步 |
| Automix / 交叉淡入淡出 | ✅ | ✅ 相似歌曲续播 + 切歌淡入淡出 | ✅ 本轮已同步 |
| 音频识别（麦克风） | ✅ | ❌ | ⏸ 需外部服务，谨慎引入 |
| 缓存统计入口 | ✅ | ❌ | ✅ 本轮新增 |
| 首页继续收听 / 快捷操作 | ✅ | ⚠️ 有历史入口 | ✅ 本轮新增 |
| 外部音频文件打开 | ✅ | ❌ | ✅ 本轮新增 |
| 封面过渡 / 沉浸模式 | ✅ | ✅ 封面淡入淡出 + 播放页隐藏系统栏 | ✅ 本轮已同步 |
| 简繁歌词转换 / 歌词海报 | ✅ | ✅ ICU 转换 + 9:16 海报保存到相册 | ✅ 本轮已同步 |
| 跳过关键词 / 显式标记 | ✅ | ✅ 逗号分隔关键词 + 脏标自动跳过 | ✅ 本轮已同步 |
| i18n 中英文 | ✅ | ✅ 轻量词条框架 + 界面语言切换 | ✅ 本轮同步基础框架 |
| 桌面歌词 / 灵动岛 / 任务栏歌词 | ✅ | ✅ AppWidget 歌词 + 锁屏歌词 + 悬浮窗 + 状态栏歌词 | ✅ 本轮 Android 形态落地 |
| 系统媒体集成 / Discord RPC | ✅ | ✅ MediaSession + 分享卡片 + 双端 scrobble + 状态广播 | ✅ 本轮 Android 形态落地 |
| 插件 / MCP / HTTP / WebSocket | ✅ | ✅ LAN HTTP + MCP + 网页控制台 + Intent + Deep Link | ✅ 本轮 Android 形态落地 |
| 全局快捷键 | ✅ | ✅ 媒体键 + Quick Settings Tile + 悬浮球手势 + TV 遥控器 | ✅ 本轮 Android 形态落地 |

## 三、官方 API 映射要点

| 原接口 | SPlayer-Next 官方接口 | 加密 |
| --- | --- | --- |
| `/search` | `/api/cloudsearch/pc` | eapi |
| `/song/url/v1` | `/api/song/enhance/player/url/v1` | eapi |
| `/lyric/new` | `/api/song/lyric/v1` | eapi |
| `/recommend/songs` | `/api/v3/discovery/recommend/songs` | eapi |
| `/playlist/detail` | `/api/v6/playlist/detail` | eapi |
| `/login/status` | `/api/w/nuser/account/get` | weapi |
| `/login/cellphone` | `/api/w/login/cellphone` | weapi |
| `/comment/music` | `/api/v1/resource/comments/R_SO_4_{id}` | eapi |
| `/comment/new` | `/api/v1/resource/comments/{R_SO_4_\|R_MV_\|R_AL_\|A_PL_0_}{id}`（按 `type` 映射，`pageNo/pageSize` 换算为 `offset/limit`） | eapi |

域名：`https://music.163.com`（weapi）、`https://interfacepc.music.163.com`（eapi）、`https://interface.music.163.com`（api）。

## 四、同步完成状态

- QQ 音乐：`musics.fcg` + `zzc` 签名搜索，`music.vkey.GetVkey` 播放链接；匿名态部分歌曲因版权 / VIP 返回空 `purl`，已自动按歌名匹配网易云音源兜底。
- 酷狗：`mobilecdn.kugou.com` 搜索（HTTPS 证书 altname 不匹配，按上游实现走 HTTP），`gateway.kugou.com/v5/url` 签名播放链接；设备 MID 采用 `MD5("splayer-next-kugou-device-mid")` 十进制值，已实测返回可播放直链。
- Jellyfin / Emby：统一 `JellyfinApi` 适配同源协议，支持 `X-Emby-Authorization` / `Authorization`、AuthenticateByName、Items 分页、Playlists、FavoriteItems、Audio stream 与 Images/Primary。
- 播放增强：队列长按拖拽、断点恢复（DataStore）、下一首直链预解析缓存、自动混音续播与交叉淡入淡出。
- 歌词与本地化：`parseAny` 统一 LRC/QRC/YRC/TTML/LYS/ASS/SRT；简繁转换使用 Android ICU；歌词海报合成 1080×1920 PNG 写入相册；中英文词条框架。
- 辅助：跳过关键词、显式标记过滤、WorkManager 每日缓存清理、封面淡入淡出、播放页沉浸模式。

## 五、桌面能力 Android 形态与专业音频链（本轮新增）

| 桌面能力 | Android 实现 | 关键文件 |
| --- | --- | --- |
| 任务栏歌词 | AppWidget 常驻封面/歌名/歌词/控制，锁屏公共歌词通知 | `widget/LyricWidgetProvider.kt`、`widget/LyricWidgetUpdater.kt`、`notification_lyric_lock.xml` |
| Discord RPC | 正在播放分享卡片、Last.fm + ListenBrainz 双端 scrobble、NOW_PLAYING 广播 | `share/NowPlayingShare.kt`、`data/listenbrainz/ListenBrainzApi.kt` |
| 插件 / MCP / HTTP | LAN HTTP REST + MCP 工具接口 + 网页控制台 + Tasker 广播 + Deep Link | `remote/RemoteControlService.kt`、`McpBridge.kt`、`CommandDispatcher.kt`、`RemoteCommandReceiver.kt` |
| 全局快捷键 | 媒体键 / 车机按键、Quick Settings Tile、悬浮球点按与滑动切歌 | `remote/PlaybackTileService.kt`、`lyric/FloatingLyricView.kt` |

专业音频链（纯 Kotlin DSP，无第三方 JNI）：
- `dsp/Biquad.kt`：RBJ 十段参量 EQ（31Hz~16kHz，shelf + peaking）
- `dsp/Equalizer.kt`：9 组预设、0.1dB 精度、实时切换
- `dsp/LoudnessNormalizer.kt` 逻辑位于 `Dynamics.kt`：RMS 反馈式响度归一化，目标 -23~-9 LUFS
- `dsp/SoftLimiter.kt`：阈值以上 tanh 软限幅，防削波
- `dsp/AudioFeatures.kt`：BPM 起始点检测、12 音级调性识别、峰值 / RMS
- `dsp/ProAudioProcessor.kt`：Media3 AudioProcessor 接入，**严格等帧数**，不支持编码旁路
- `PlayerManager.setPitchFine`：0.1 半音（10 音分）精度变调，沿用原生 Sonic，无 underrun 风险
