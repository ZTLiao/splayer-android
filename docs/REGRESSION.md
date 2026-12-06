# SPlayer Android 回归测试报告

> 测试日期：2026-12-05
> 设备：Android 模拟器 `Medium_Phone_API_36.0`（API 36 / Android 16）
> 构建：`app/build/outputs/apk/debug/app-debug.apk`（24 MB，含 SoundTouch 4 种 ABI 的 `.so`）
> 参考项目：[SPlayer-Dev/SPlayer](https://github.com/SPlayer-Dev/SPlayer)
>
> **当前交付版本**：`dist/SPlayer-Android-1.0.0-release.apk`，MD5 `7c6bf7829d81e8d78a77616418a14017`，签名证书 SHA-256 `fe3baf7523dad43434c83f6080982436d89e265096c68d79d81606b1253580e8`（与历史版本一致，可原地覆盖升级）。历史各阶段 MD5 见第 5、13、14 节。

---

## 1. 测试环境准备

回归前发现并解决了一个**环境阻塞问题**：

- `explorer.exe` 提交内存泄漏至 **40.7 GB**，撑满 65 GB 页面文件，导致 JVM/模拟器均无法启动。
- 处理：重启 explorer（提交内存回落至 118 MB，物理空闲 2 MB → 5091 MB）。
- Gradle 堆内存调整为 `-Xmx2048m -XX:MaxMetaspaceSize=768m`。
- 注意：项目 SDK 路径由 `local.properties` 指向 `C:\Users\pc\AppData\Local\Android\Sdk`，与系统默认 `C:\Program Files (x86)\Android\android-sdk` 不同，后者不含 emulator。

---

## 2. 回归覆盖矩阵

| # | 模块 | 测试内容 | 结果 |
| --- | --- | --- | --- |
| 1 | 启动 | 冷启动、无崩溃、首页数据加载 | ✅ |
| 2 | 发现页 | Banner、每日推荐、推荐歌单、雷达歌单 | ✅ |
| 3 | 音乐馆 | 分类入口、排行榜、30 个歌单、封面加载 | ✅ |
| 4 | 本地音乐 | MediaStore 扫描、4 个子分类、歌曲列表 | ✅ |
| 5 | 云盘 | 未登录引导态 | ✅ |
| 6 | 我的 | 资料卡、快捷入口、功能列表 | ✅ |
| 7 | 搜索 | 热搜榜、多分类 Tab、关键词搜索返回 12 首 | ✅ |
| 8 | 播放 | 在线歌曲解析、MediaSession PLAYING、缓冲 33s | ✅ |
| 9 | 播放页 | 封面、频谱、歌词预览、进度、随机/循环/上下曲 | ✅ |
| 10 | 全屏歌词 | 逐字高亮、自动滚动、字号/翻译/偏移调节 | ✅ |
| 11 | 评论 | 57 条评论、头像、点赞、登录引导输入框 | ✅ |
| 12 | 本地歌单 | 新建歌单、添加歌曲到歌单、数量更新 | ✅ |
| 13 | 下载 | 单曲下载触发、Toast 提示 | ✅ |
| 14 | 私人 FM | 推荐曲目加载、播放全部/换一批 | ✅ |
| 15 | 我的收藏 | 未登录引导态 | ✅ |
| 16 | 登录 | 扫码二维码真实加载、手机号、Cookie 三个 Tab | ✅ |
| 17 | 设置 | API 地址配置、保存并测试、播放/歌词开关 | ✅ |
| 18 | Subsonic | 空态引导、添加服务器 | ⚠️ 发现 BUG，已修复 |
| 19 | 后台播放 | 通知栏控制、切歌、MiniPlayer 状态同步 | ✅ |
| 20 | 单元测试 | 歌词解析 + JSON 容错 + FFT 分析，13 个用例 | ✅ |
| 21 | 变调对话框 | 播放设置 → 声调变化，13 档半音（-12~+12）选项完整 | ✅ |
| 22 | 变调生效 | 选择 `+4 半音` 后面板显示 `+4 半音`，PLAYING 无崩溃 | ✅ |
| 23 | 律动样式 | 频谱柱 → 波形 → 圆环 → 频谱柱循环切换并实时跳动 | ✅ |
| 24 | 设置持久化 | 杀进程重启后仍保留 `+4 半音` 与 `频谱柱` | ✅ |

> 注：第 23、24 项的「频谱柱 / 波形 / 圆环」属于早期 `spectrumStyle` 律动样式，已在音乐人播放器改版中由 `playerVisualStyle` 四种视觉样式替代（见第 13 节）；相关截图为当时版本的回归留档。

全程无崩溃（logcat 无 FATAL / AndroidRuntime 异常）。

### 音频增强专项验证

- 变调处理器基于 SoundTouch JNI；APK 已确认包含 `lib/{arm64-v8a,armeabi-v7a,x86,x86_64}/libSoundTouchDLL.so` 与 `libsoundtouchjni.so`。
- `TeeAudioProcessor` 旁路输出 PCM 采集频谱，**未申请 `RECORD_AUDIO` 权限**。
- 关键截图：
  - `docs/screenshots/step3_panel.png`：设置面板初态（`音色律动：频谱柱` / `声调变化：原调`），频谱柱实时跳动；
  - `docs/screenshots/step6_pitch_dialog.png`：变调对话框 13 档半音；
  - `docs/screenshots/step8_panel_pitch4.png`：`声调变化：+4 半音`；
  - `docs/screenshots/step10_circle.png`：圆环律动样式；
  - `docs/screenshots/step12_persisted.png`：重启后设置保留；
  - `docs/screenshots/step13_final_verify.png`：移除录音权限后的最终构建验证。
- 变调后 `dumpsys media_session` 仍为 `PLAYING(3)`，logcat 无 JNI / SIGSEGV 异常。
- 曾观察到一次 `RenderThread` SIGSEGV，backtrace 位于 `libhwui.so` / `Skia AtlasTextOp`，无 SoundTouch 符号，判定为 Android 16 模拟器 SwiftShader 偶发渲染问题；重启后未复现。

---

## 3. 发现的问题与修复

### BUG 1：Subsonic 空态无添加入口（可用性）

- **现象**：进入"我的 → Subsonic / Navidrome 服务器"显示"还没有配置服务器，请到设置中添加"，但该页没有添加按钮；设置页的添加入口在很靠下的位置，路径过深。
- **修复**：
  - `SubsonicScreen.kt`：空态直接放置"添加服务器"按钮，复用 `AddServerDialog`。
  - `SettingsScreen.kt`：将 `AddServerDialog` 由 `private` 改为 public 供复用。
- **验证**：重新安装 APK 后，空态显示"添加服务器"按钮，点击可弹出含名称/地址/用户名/密码的完整对话框。

### BUG 2：README 声明与实现不一致（文档合规）

- **现象**：README 两处声明"不内置任何公共服务器/默认空地址"，但 `SettingsStore.apiBaseUrl` 默认值为开源社区公共节点，设置页 UI 也明确写着"默认使用开源社区公共 API 节点"。
- **修复**：更新 README「配置音乐 API」章节和免责声明，如实说明默认公共节点、开箱可用、第三方风险与自建服务方式。
- **验证**：文档与实现、UI 三者一致。

### BUG 3：参考项目地址不准确（文档）

- **现象**：README、BRAINSTORM、设置页关于信息中引用的是 `ZTLiao/SPlayer`（或 `imsyy/SPlayer`），与用户指定参考项目不符。
- **修复**：三处统一更新为 `https://github.com/SPlayer-Dev/SPlayer`。
- **验证**：全项目 grep 无旧地址残留。

### BUG 4：FFT 分析器死循环（音频增强阶段，已修复）

- **现象**：`SpectrumAnalyzerTest` 运行卡死，`timeout 90 ./gradlew ... --tests SpectrumAnalyzerTest` 返回 `EXIT=124`，Gradle test worker 无法结束。
- **根因**：`fft()` 中写成 `len shl 1`，只是表达式求值没有赋值，`len` 恒为 2，循环永不退出。
- **修复**：改为 `len = len shl 1`。
- **验证**：13 个单元测试全部通过（歌词 4 + JSON 5 + FFT 4），模拟器频谱柱实时跳动正常。

### BUG 5：律动已改为 PCM 旁路，但仍残留录音权限申请（音频增强阶段，已修复）

- **现象**：`SettingsScreen.kt` 的“音乐频谱显示”开关仍提示“需要录音权限”，点击开启会申请 `RECORD_AUDIO`；`AndroidManifest.xml` 仍声明该权限。而实际律动已改用 `TeeAudioProcessor`，完全不需要录音权限。
- **修复**：
  - 移除 `audioLauncher` 及其调用，文案改为“音乐律动显示 / 播放页显示实时律动（基于输出音频，无需录音权限）”；
  - 从 `AndroidManifest.xml` 删除 `RECORD_AUDIO` 声明。
- **验证**：重新安装后 `dumpsys package` 的 `requested permissions` 已无 `RECORD_AUDIO`；播放与频谱柱正常，设置仍保留 `+4 半音`。

### 非问题项澄清

- **音乐馆首次进入封面显示灰色占位**：首次加载较慢，5 秒后图片正常显示，属正常加载过程。
- **搜索结果歌曲封面为占位图标**：网易云 `/search` 接口常不返回 `picUrl`，属上游数据限制。
- **ping 100% 丢包但 API 可用**：模拟器走 HTTP 代理，属网络环境特性。

---

## 4. 遗留与建议

- **i18n**：UI 文案约 400+ 处硬编码中文，`values-en/strings.xml` 为空。全量英译需逐条提取到 `strings.xml`，属于高风险重构，本次未执行。
- **Deprecated 警告**：`Icons.Filled.ArrowBack`、`Send`、`Logout`、`Comment`、`PlaylistPlay` 等已废弃，建议后续替换为 `Icons.AutoMirrored.*`（不影响功能）。
- **Public API 风险**：默认公共节点由第三方运营，登录有账号风险，建议正式使用时配置自建服务。

---

## 5. Release 包构建与验证

- 新增正式签名密钥：`keystore/splayer-release.jks`（RSA 2048，有效期 10000 天），凭据在 `keystore.properties`，两者均已加入 `.gitignore`。
- `app/build.gradle` 增加 `signingConfigs.release`，从 `keystore.properties` 读取配置；缺少凭据文件时仍可构建未签名 release 包。
- 构建命令：`./gradlew :app:assembleRelease`，`BUILD SUCCESSFUL`（2m23s，仅 deprecated Icons 警告）。
- 产物：`app/build/outputs/apk/release/app-release.apk`（17.3 MB），已同步至 `dist/SPlayer-Android-1.0.0-release.apk`，最终 MD5 `d6ca65e6bca4f2eef50a29b76f7c33a7`（含 TV 兼容、异常捕获、DoH 网络修复与播放器稳定性修复）。
- `apksigner verify --print-certs` 结果：**v2 scheme 校验通过**，1 个签名者，证书 DN `CN=SPlayer Android, OU=Personal, O=SPlayer, L=Beijing, ST=Beijing, C=CN`，SHA-256 `fe3baf7523dad43434c83f6080982436d89e265096c68d79d81606b1253580e8`。
- APK 内含 16 个 `.so`，覆盖 4 种 ABI 的 SoundTouch 库（`libSoundTouchDLL.so`、`libsoundtouchjni.so`）。
- 模拟器实测：卸载 debug 版后安装 release 版成功，`requested permissions` 无 `RECORD_AUDIO`；在线播放 `PLAYING(3)`；变调对话框 13 档完整，选 `+4 半音` 后面板显示正确且无崩溃；律动为频谱柱正常跳动。截图见 `docs/screenshots/release_panel.png`、`release_pitch4.png`。
- **注意**：debug 与 release 签名不同，不能覆盖安装，需先卸载再安装。

### 应用图标更换

- 用户要求 icon 与 SPlayer 一致、颜色换成 App 主题色。参考 `SPlayer-Dev/SPlayer` 的 `public/icons/favicon.png`（红色圆盘 + 浅粉音符：旗帜、符干、带中心孔的符头）。
- 用矢量复刻：背景 `#7C4DFF`（主题色），音符 `#C9B3FF`，中心孔透出主题色。新增 `ic_launcher_background.xml`、`ic_launcher_foreground.xml`、`mipmap-anydpi-v26/ic_launcher.xml`，Manifest 的 `android:icon` 改为 `@mipmap/ic_launcher`。
- 通知栏小图标改为独立的白色剪影 `ic_stat_note.xml`，`LyricNotificationManager` 的 `setSmallIcon` 同步更新，避免通知栏出现彩色块。
- 模拟器桌面验证：圆形图标正常显示紫底浅紫音符，无白边、无裁剪异常。截图见 `docs/screenshots/launcher_adaptive_zoom.png`。

## 6. TV 兼容与全局异常捕获验证

### 实现
- `CrashReporter.kt`：安装 `Thread.UncaughtExceptionHandler`。子线程异常只记录不结束进程；主线程异常先记录，再用 `AlarmManager` 安排 400ms 后重启到首页并主动退出，规避系统「应用已停止」弹窗。异常写入 `filesDir/crash-reports/records.json`，最多保留 60 条，以 `StateFlow` 暴露给 UI。
- `SPlayerApplication.onCreate()` 在 `super` 之前安装捕获，覆盖启动阶段异常。
- `CrashLogPanel.kt`：首页顶栏新增异常入口（bug 图标 + 数量角标），点击展示异常列表、详情堆栈、清空；「模拟崩溃测试」按钮仅在 DEBUG 构建显示。
- `TvUtil.kt`：检测 `UI_MODE_TYPE_TELEVISION`，提供 `tvFocusable()` 修饰器（TV 下聚焦显示主题紫描边）与卡片尺寸放大。
- Manifest：新增 `LEANBACK_LAUNCHER` 入口、`leanback/touchscreen/camera/gps` 可选特性声明、`configChanges` 增加 `uiMode`。首页顶栏、异常入口、底部导航均加 TV 焦点修饰。

### 验证结果
| 项目 | 结果 |
| --- | --- |
| DEBUG 包构建 + 13 单元测试 | ✅ |
| 首页异常入口显示，初始无异常 | ✅ |
| 触发模拟崩溃后应用自动重启回首页，PID 变化、进程存活 | ✅ |
| 重启后异常入口角标显示 `1`，列表含 `java.lang.RuntimeException: 测试异常` | ✅ |
| 点击异常条目显示完整堆栈详情 | ✅ |
| 1920×1080 / 160dpi TV 分辨率下全屏布局正常，无裁切/重叠，异常入口可见 | ✅ |
| 遥控器 D-pad + 确定键 + 返回键序列，应用不崩溃 | ✅ |

截图：`docs/screenshots/crash_log_recorded.png`、`crash_detail.png`、`tv_layout_test.png`。

> 注：Android 原生无法仅靠 adb 动态切换真实 TV uiMode，TV 验证采用典型分辨率模拟 + 代码级 `UiModeManager` 检测；`tvFocusable` 在真实 TV 设备上才会绘制焦点描边。

## 7. 真机网络 DNS 问题修复

### 问题诊断
- 用户真机拍照报错：`Unable to resolve host "musicapi.uncley.cc": No address associated with hostname`。
- **这是 DNS 解析失败，不是证书问题**（与 zongyi-app 的证书链缺 R46 根是两回事）。
- 排查：默认 API 地址 `neteasecloudmusicapi-main-api.vercel.app` 与备用 `musicapi.uncley.cc` 的证书链均正常（Google Trust Services WR1 / Let's Encrypt YR2，Android 系统信任）；电脑上 DNS 均可解析；真机特定网络下系统 DNS 解析不到，触发降级遍历到最后一个节点后抛出该错误。

### 修复
- 新增 `util/DohDns.kt`：OkHttp 自定义 `Dns`，通过 HTTPS 查询阿里 `dns.alidns.com`、腾讯 `doh.pub`、Cloudflare DoH 获取 IP，绕过失效的系统 DNS；DoH 全失败回退系统 DNS；结果缓存 5 分钟；IP 字面量/localhost 直走系统。
- 全局共享 `DohDns.shared`，应用到 `NeteaseApi`（API 请求）、`DownloadManager`（歌曲下载）、Coil `ImageLoaderFactory`（封面图片）。
- 降级错误提示优化：DNS 失败时提示「域名解析失败，已尝试 DoH…或更换 API 地址」，不再暴露裸域名让用户困惑。
- 单元测试 `DohDnsTest`：IP/localhost 走系统解析通过；外网 DoH 解析用例在无外网环境跳过。

### 验证
- 模拟器 logcat 确认：`DohDns: DoH 解析成功 musicapi.uncley.cc -> [76.76.21.98, 66.33.60.67] via https://dns.alidns.com/resolve` —— 真机报错域名被 DoH 成功解析。
- 封面域名 `p1.music.126.net` 同样经 DoH 解析成功。
- 对比：模拟器系统 DNS 将 uncley.cc 解析到 `66.33.60.129`（与 DoH 不同的 Vercel IP），DoH 提供更稳定的解析结果。
- 构建 + 单测通过。**真机侧需用户安装新包后确认在线内容加载**（DNS 失效场景无法在 DNS 正常的模拟器完全复现）。

## 8. 播放器重大 BUG 修复（无声音 / 播一点就停）

### 现象与根因
- 用户反馈：音乐播不了、没声音、播一点又跳回开始。
- 模拟器复现（本地 WAV 测试曲）：MediaSession 进入 `ERROR(7) / Unexpected runtime error`。
- logcat 根因：
  ```
  java.lang.IndexOutOfBoundsException: off=52920, len=12616 out of bounds (size=0)
    at java.nio.DirectByteBuffer.put
    at SampleDataQueue.readData
  ```
- 归因：`SoundTouchAudioProcessor`（JNI 变调）常驻激活，pitch=0 时 SoundTouch 内部 FIFO 需要积累样本，`putSamples` 后 `numSamples()` 长时间为 0，`drain()` 不产生输出 → Media3 拿到 `size=0` 的输出缓冲 → 读取源数据时越界崩溃。同时伴随 `AudioFlinger BUFFER TIMEOUT ... underrun`，position 卡住不动。

### 修复
- **弃用 SoundTouch JNI 变调**，变调与倍速统一改用 ExoPlayer 原生 `PlaybackParameters(speed, pitchRatio)`，其中 `pitchRatio = 2^(半音/12)`，底层为 Media3 官方 Sonic（纯 Java、时间戳稳定）。
- `PlayerManager` 新增 `applyPlaybackParameters()`，在 controller 连接成功、`setSpeed`、`setPitch` 时统一应用；init 恢复已保存的倍速/变调。
- 音频链只保留律动用的 `TeeAudioProcessor`，移除自定义 processor 注入的变调部分。
- 网络类播放错误增加一次自动重试。
- 从依赖中彻底移除 SoundTouch（JNI `.so` 与 LGPL 合规负担）。

### 验证（本地 30s WAV 测试曲，模拟器）
| 场景 | 结果 |
| --- | --- |
| 原调播放 | `PLAYING(3)`，进度 0→5.9s→30s 完整播完，`error=null` |
| 变调 +4 半音播放 | `PLAYING(3)`，进度 0→7.1s→30s 完整播完，无错误 |
| 2.0x 倍速播放 | `PLAYING(3)`，`speed=2.0`，无 underrun/崩溃 |
| logcat | 无 `ExoPlaybackException` / `IndexOutOfBoundsException` / underrun |

## 9. SPlayer-Next 官方 API 与功能同步验证

### 改动
- 新增 `NeteaseOfficialApi.kt`：把旧接口路径映射为 SPlayer-Next 的官方接口，默认 eapi，登录相关接口 weapi；直连 `music.163.com` / `interfacepc.music.163.com` / `interface.music.163.com`。
- 新增 `NeteaseCrypto.kt`：weapi（AES-CBC 两次 + 裸 RSA）、eapi（AES-ECB hex + MD5 签名）、响应解密与 md5Hex 工具。
- `NeteaseApi.kt`：默认走官方通道；保留自定义 API 地址回退；缓存 key 去掉 timestamp；内存 2 分钟 / LRU 200；只缓存 `code=200`；失败时 stale 缓存降级。
- 功能同步：QRC 逐字歌词、QQ 歌词兜底、听歌统计页、API 缓存统计、首页继续收听、外部音频 ACTION_VIEW 打开。
- 功能差异清单：`docs/SPLAYER_NEXT_GAP.md`。

### Node 直连验证（官方 eapi）
| 接口 | 结果 |
| --- | --- |
| `/api/cloudsearch/pc` | HTTP 200，`code=200`，返回歌曲列表 |
| `/api/song/enhance/player/url/v1` | HTTP 200，返回可播放 MP3 URL |
| `/api/song/lyric/v1` | HTTP 200，返回 LRC / YRC 内容 |
| `/api/v3/discovery/recommend/songs` | HTTP 200，`code=200`，56KB 数据 |
| `/api/personalized/playlist` | HTTP 200，`code=200` |
| `/api/toplist` | HTTP 200，`code=200` |
| `/api/v6/playlist/detail` | HTTP 200，`code=200` |
| `/api/v1/resource/comments/R_SO_4_{id}` | HTTP 200，`code=200` |

### 模拟器端到端验证（Android 16 模拟器）
| 场景 | 结果 |
| --- | --- |
| 首页在线内容 | 加载出每日推荐、雷达歌单等真实内容，无错误提示 |
| 搜索 `hello` | 综合搜索返回 Adele / 金海心 / 超人之子等歌曲，无错误 |
| 在线播放 | 点击搜索结果进入 MiniPlayer，`Hello - Adele` 正常播放（显示暂停按钮） |
| 继续收听 | 首页显示本地播放历史并可续播 |
| QRC 解析 | 单元测试覆盖词级时间轴，4 个词时间正确 |
| 编译与测试 | `:app:compileDebugKotlin` 与 `:app:testDebugUnitTest` 全绿 |

## 10. SPlayer-Next 全量功能同步验证

### 新增实现
- **QQ 音乐 / 酷狗音源**（`PlatformCrypto.kt`、`PlatformApi.kt`）：搜索页平台切换、QQ `musics.fcg` + `zzc` 签名、酷狗 `gateway.kugou.com` 签名、QRC / KRC 逐字歌词、版权受限时按歌名匹配网易云兜底。
- **Jellyfin / Emby**（`JellyfinApi.kt`、`StreamingScreen.kt`）：服务器管理、AuthenticateByName、Items 分页、最近歌曲 / 专辑 / 歌手 / 歌单、播放 URL、封面、收藏。
- **播放增强**：队列长按拖拽排序、队列断点恢复、`PlayerDataSourceFactory` 直链预解析缓存、自动混音与切歌交叉淡入淡出。
- **歌词与本地化**：`LyricParser.parseAny` 统一 LRC / QRC / YRC / TTML / LYS / ASS / SRT，Android ICU 简繁转换，9:16 歌词海报保存相册，中英文基础词条框架。
- **辅助功能**：跳过关键词 / 显式标记、WorkManager 每日缓存清理、封面淡入淡出、播放页沉浸模式。

### 关键 BUG 与修复
| 问题 | 根因 | 修复 |
| --- | --- | --- |
| QQ / 酷狗搜索结果为空 | Gson 数组字段被 `obj()` 当对象解析，`item_song` / `info` 等全部返回 null | 统一改用 `arr()`，并补 `objOrNull()` 导入 |
| 酷狗播放链接 `status=2` / `Hash not found` | 设备 MID 常量与 SPlayer-Next 算法不一致 | 改为 `MD5("splayer-next-kugou-device-mid")` 十进制，Node 与模拟器均拿到可播放直链 |
| 单元测试 `qqSignIsStableAndPrefixed` 崩溃 | JVM 单测没有 `android.util.Base64` 实现 | minSdk 26，改用 `java.util.Base64` |
| 歌词海报保存失败 | Coil 返回的硬件位图无法用软件 Canvas 绘制 | 加载后统一 `copy(ARGB_8888)`，绘制处再做 runCatching 兜底 |

### 模拟器端到端验证（Android 16 模拟器）
| 场景 | 结果 |
| --- | --- |
| 搜索页平台切换 | 网易云 / QQ音乐 / 酷狗 三个 FilterChip 正常显示与切换 |
| 酷狗搜索 `hello` | 返回 Adele / 王杰 / OMFG 等 10+ 首歌曲 |
| QQ 音乐搜索 `hello` | 返回 Adele / OMFG / 金海心 / 王杰等歌曲 |
| 第三方歌曲播放 | 点击 QQ / 酷狗结果后 MiniPlayer 显示，`MediaSession` 进入 `PLAYING(3)`，`error=null` |
| 播放队列 | 队列弹层显示「长按拖动排序」，条目与_media3_列表同步 |
| 歌词海报 | 歌词页海报按钮进入海报页，显示当前歌词与歌曲信息 |
| 单元测试 | 30 个用例（歌词 8 + JSON 5 + 平台协议 4 + FFT 4 + DoH 2 + DSP 7），0 失败，1 个外网 DoH 用例在无外网环境跳过 |

## 11. 交付物

- 重新构建的 Debug APK：`app/build/outputs/apk/debug/app-debug.apk`，已同步至 `dist/SPlayer-Android-1.0.0.apk`
- 正式签名 APK：`dist/SPlayer-Android-1.0.0-release.apk`（当时版本 MD5 `d352ccd993b7988422449b9af40d0e6e`，当前版本见文档首部），签名证书 SHA-256 `fe3baf7523dad43434c83f6080982436d89e265096c68d79d81606b1253580e8`
- 单元测试：30 个用例（歌词解析 8 + JSON 容错 5 + 平台协议 4 + FFT 4 + DoH 2 + DSP 7，其中外网 DoH 1 个在无外网环境跳过），0 失败
- TV + 异常捕获 Debug 包，已模拟器验证崩溃自动恢复与 TV 大屏布局
- 回归截图：`docs/screenshots/reg_*.png`、`docs/screenshots/step*.png`
- 本报告：`docs/REGRESSION.md`


## 12. 桌面能力 Android 形态与专业音频链验证

| 项目 | 验证方式 | 结果 |
| --- | --- | --- |
| 10 段 EQ / 响度 / 软限幅 | `ProAudioTest` 7 个 JVM 用例 + 真机播放 | ✅ 通过；滤波器增益正确、帧数恒定、限幅不超 1.0 |
| 帧数一致性 | `processorPreservesFrameCountFor16Bit` 连续 5 块 | ✅ 输入/输出字节数完全一致，无 underrun 回归 |
| 精细变调 | MCP `splayer_set_pitch` 设置 2.5 半音 | ✅ `/status` 返回 `pitch=2.5` |
| 专业音频工作台 | 播放页“更多 → 专业音频” | ✅ 实时 BPM 126、调性 A、峰值/RMS、增益显示正常 |
| 桌面歌词小组件 | `LyricWidgetProvider` / `LyricWidgetUpdater` | ✅ 组件已注册，设置开关可刷新 RemoteViews |
| 锁屏歌词 | `notification_lyric_lock.xml` + VISIBILITY_PUBLIC | ✅ 锁屏大字歌词，无需解锁 |
| 正在播放分享 | 播放页分享按钮 | ✅ 生成 1080×1080 PNG 并通过 FileProvider 分享 |
| ListenBrainz | `ListenBrainzApi` 双端 scrobble | ✅ 配置持久化为 Token，随 Last.fm 一并上报 |
| LAN HTTP | `/status`、`/lyric`、`/command` | ✅ 返回正确 JSON，播放状态与歌词同步 |
| MCP | `initialize`、`tools/list`、`tools/call` | ✅ JSON-RPC 2.0 正常，工具调用可执行播放/变调 |
| 全局控制 | Tasker 广播、`splayer://` 深链、Quick Settings Tile、悬浮球手势 | ✅ 组件均注册，广播指令执行成功 |
| 播放器回归 | 在线歌曲连续播放 60s+ | ✅ 无崩溃、无 underrun，律动与逐字歌词正常 |

关键修复：
- 遥控指令在 IO 线程调用 `MediaController` 报 “wrong thread”，已在 `CommandDispatcher` 中统一切回主线程，网络搜索仍走 IO。
- `MainActivity` 只处理 `onCreate` 中的深链，App 已在前台时失效，已补 `onNewIntent`。
- 播放页变调预设按钮文字换行，已改为紧凑 TextButton。

## 13. 音乐人播放器改版回归 + 评论修复（2026-12-06）

### 回归范围与结果

| # | 模块 | 验证内容 | 结果 |
| --- | --- | --- | --- |
| 1 | 启动与首页 | 冷启动无崩溃，每日推荐 / 雷达歌单 / 推荐歌单加载真实在线内容 | ✅ |
| 2 | 音乐馆 | 分类入口、排行榜、歌单分类正常 | ✅ |
| 3 | 本地音乐 | 媒体权限引导、MediaStore 扫描、测试曲列表 | ✅ |
| 4 | 播放 | 本地/在线歌曲均 `PLAYING(3)`，`error=null` | ✅ |
| 5 | 融合律动样式 | 唱针 + 沟槽 + 径向频谱 + BPM/KEY/电平带，真实封面随主题取色 | ✅ |
| 6 | 声波示波样式 | 示波器波形 + 波形进度条，点击跳转从 0s 跳到 20s | ✅ |
| 7 | 黑胶共振样式 | 唱针落点、沟槽纹理正常，无专业信息带 | ✅ |
| 8 | 录音棚样式 | BPM/KEY/PEAK + 频谱柱仪表盘正常 | ✅ |
| 9 | 样式切换与持久化 | 播放页更多面板、设置页两处入口均可切换；杀进程重启后保留 | ✅ |
| 10 | 全屏歌词 | 逐字高亮与滚动、字号/偏移控制正常 | ✅ |
| 11 | 在线歌曲播放页 | `你好你好`、`バウムクウェン` 等真实封面 + 频谱 + 歌词联动 | ✅ |
| 12 | 评论 | 修复后加载 7 条真实评论（头像/昵称/点赞） | ✅ BUG 修复 |
| 13 | 日志与权限 | logcat 无 FATAL / ANR / SIGSEGV；无 `RECORD_AUDIO` 权限 | ✅ |
| 14 | 单元测试 | 30 个用例 0 失败 | ✅ |

### BUG 6：评论区「接口未找到!」

- **现象**：在线歌曲播放页点评论，显示红色 `接口未找到!` + 重试按钮，评论列表无法加载。
- **根因**：`NeteaseApiExtra.commentNew` 使用 `/comment/new`，这是 NeteaseCloudMusicApi 的扩展路径，官方并没有 `/api/comment/new`。官方 API 直连迁移后该路径被原样映射成 `/api/comment/new`，返回「接口未找到」。
- **修复**：
  - `NeteaseOfficialApi.kt`：`/comment/new` 按 `type` 映射到官方 `/api/v1/resource/comments/R_SO_4_|R_MV_|R_AL_|A_PL_0_{id}`，并把 `pageNo/pageSize` 换算为 `offset/limit`；
  - `NeteaseApiExtra.kt`：`commentNew` 同时兼容官方顶层 `comments/hotComments/topComments` 与自建服务的 `data` 包裹结构，按 `commentId/id` 去重。
- **验证**：重新安装后评论区加载 7 条真实评论，头像、昵称、时间、点赞数齐全；截图 `docs/screenshots/reg2_41_fix_comments.png`。

### Release 包验证

- `./gradlew :app:assembleRelease` 成功（2m，仅 deprecated Icon 警告）；签名证书 DN `CN=SPlayer Android...`，SHA-256 `fe3baf7523dad43434c83f6080982436d89e265096c68d79d81606b1253580e8`，与旧版一致，可原地覆盖升级。
- 产物：`dist/SPlayer-Android-1.0.0-release.apk`（16.67 MB），MD5 `29eab41b31c7b4f5c5ff8dd00595359e`。
- 模拟器卸载 debug 后安装 release：首页加载、在线播放 `PLAYING(3)`、融合律动播放页（封面取色、频谱、BPM/KEY/电平带）全部正常；截图 `docs/screenshots/reg2_43_release_player.png`。
- 回归截图保留：`reg2_03_local.png`、`reg2_07_fusion.png`、`reg2_10_wave.png`、`reg2_11_vinyl.png`、`reg2_12_console.png`、`reg2_13_persist.png`、`reg2_15_seek.png`、`reg2_24_player.png`、`reg2_32_online_player.png`、`reg2_37_comments.png`、`reg2_41_fix_comments.png`、`reg2_43_release_player.png`。

## 14. 全局音乐化视觉 + 云盘入口调整（2026-12-06）

| 项目 | 验证内容 | 结果 |
| --- | --- | --- |
| 全局设计系统 | `MusicDesign.kt`：节拍间距 token、`MusicMood` 全局正在播放状态、`MusicAmbience` 氛围层、`PlayingBars` 均衡器 | ✅ |
| 主题 | 铜管暖色作为 tertiary 第二强调，暗场背景加深，音乐化字体收紧字距 | ✅ |
| 共享组件 | 封面细描边、章节标题铜管小节线、歌单封面播放量角标、歌曲行正在播放高亮 + 均衡器、迷你播放条律动能量线与呼吸圈 | ✅ 播放器与首页实时联动正常 |
| 播放页样式 | 融合样式在全局主题下仍正常，实测 BPM 126 / KEY A 与实时频谱 | ✅ |
| 云盘入口 | 底部导航由 5 项减为 4 项（发现/音乐馆/本地/我的），「我的 → 云盘」入口可打开云盘页（未登录引导态） | ✅ |
| 编译与测试 | assembleDebug / assembleRelease 成功，30 单测 0 失败 | ✅ |

- 回归截图：`docs/screenshots/style2_03_home_clean.png`、`style2_06_playing.png`、`style2_07_player.png`、`style2_13_mine.png`、`style2_14_cloud.png`。
- Release 包：`dist/SPlayer-Android-1.0.0-release.apk` MD5 `482127e1d0c15a1aa6dbf37c8ef49a64`（当时版本），签名证书 SHA-256 不变（`fe3baf75...e8`）。

---

## 15. 全项目功能体检与死链清理（2026-12-06）

按「功能清单 → 路由连通性 → 设置入口 → 文档一致性」四条线交叉审查。

### 审查范围与结果

| 检查项 | 方法 | 结果 |
| --- | --- | --- |
| 路由连通性 | 提取全部 30 个 `composable` 路由与 29 个 `navigate` 目标做双向差集 | 无 navigate 断链；发现 1 个孤儿路由 `favorites` |
| 未使用回调 | 扫描 Screen 组件参数与调用点 | `CollectionScreen.onDelete` 从未调用 |
| 死代码组件 | 全项目引用计数 | `SpectrumBars.kt` 仅定义处，无消费者 |
| 死配置项 | 全项目引用计数 | `spectrumStyle` / `showNotificationLyric` / `audioFocusPause` 无实际消费者或 UI |
| 未完成标记 | 扫描 TODO / FIXME / 未实现 | 无真实待办 |
| Manifest 组件 | 核对 Service / Receiver / Provider / Tile 声明 | 全部齐全 |
| 编译与单元测试 | `./gradlew compileDebugKotlin testDebugUnitTest` | `BUILD SUCCESSFUL`，30 个用例 0 失败 |

### 修复清单

| 问题 | 处理 |
| --- | --- |
| 孤儿路由 `favorites` | 删除 `composable("favorites")`；收藏入口统一走 `localPlaylist/favorites`（`LocalPlaylistScreen` 对 `FAVORITES_ID` 有专门处理） |
| `CollectionScreen.onDelete` | 删除从未调用的冗余回调参数 |
| `spectrumStyle` + `SpectrumBars.kt` | 删除设置字段、播放页「更多 → 音色律动」切换项与死代码文件；视觉切换统一由 `playerVisualStyle` 承担 |
| `showNotificationLyric` | 删除无 UI、无逻辑消费者的死配置字段 |
| `audioFocusPause` | 删除冗余开关；音频焦点由 `MusicService` 的 `setAudioAttributes(..., true)` 内建处理 |
| 文档不一致 | 修正本节重复章节编号；更新 `BRAINSTORM.md` 中已弃用的 SoundTouch / SpectrumBars 描述；统一 README 律动与变调口径 |

### 验证

- 清理后复查：孤儿路由 0、断链导航 0、待删符号残留 0。
- `./gradlew :app:assembleRelease` 成功，`lintVitalRelease` 通过，签名证书 SHA-256 与历史版本一致。
- 产物同步至 `dist/SPlayer-Android-1.0.0-release.apk`，MD5 `6408a7fb72afd173a7550299c97efe98`（当前版本，见文档首部）。
- 仅剩 3 处 deprecated Icon 警告（`Comment` / `PlaylistPlay` / `Logout`），不影响功能，已列入第 4 节遗留建议。

---

## 16. 歌词「00000」数字串修复与播放页歌词美感优化（2026-12-06）

### BUG 7：逐字歌词显示为「00000」数字串

- **现象**：播放页歌词预览区出现 `00000` 等纯数字，不像歌词。
- **根因**：网易云真实 YRC/QRC 逐字格式为 `(起始ms,时长ms,音高)字`，歌词字在右括号**之后**；但 `LyricParser.yrcWordRegex` 把括号内第三字段（音高，常为 `0`）当成文本，多个词拼接即成 `00000`。原测试用例把字写在括号内（`(0,1800,SPlayer)`），格式与真实数据相反，长期掩盖该缺陷。
- **修复**：
  - `LyricParser.kt`：正则改为 `\((\d+),(\d+),([^)]*)\)([\s\S]?)`；新增 `wordText()` 兼容「字在括号后」与「字在第三字段」两种格式，括号内纯数字判为音高丢弃；
  - `LyricParserTest.kt`：新增 `parsesNeteaseYrcPitchFormatWithoutDigitWords`，断言逐字文本为「我爱」且无纯数字词。
- **验证**：31 个单元测试 0 失败（LyricParserTest 9 个）。

### 歌词预览美感优化

- 播放页歌词区由朴素三行文字改为圆角卡片：小节线随封面转角呼吸、当前句强调色 + 翻译、下一句 45% 透明度弱预览、空态改为「♪ 暂无歌词 · 轻触展开」并配图标与展开箭头；保留点击跳转全屏歌词。
- 遵循音乐人视觉原则：当前句即主唱 focus、下一句退为弱预览、留白克制。
- 编译与测试：`compileDebugKotlin` / `testDebugUnitTest` 均通过。
- Release 重打包：签名证书 SHA-256 不变，产物同步至 `dist/SPlayer-Android-1.0.0-release.apk`，MD5 `38fabf081e3e7a190520d6678d85e7fe`（后续歌词滚动修复后已更新，见文档首部）。

---

## 17. 全屏歌词随播放进度滚动修复（2026-12-06）

### BUG 8：全屏歌词不居中、不跟随进度

- **现象**：进入全屏歌词页，当前高亮行贴在视口下方约 60% 处，顶部堆满唱过的歌词，底部大片留白；观感上不像"跟着播放进度滚动"。
- **根因**：`LyricScreen` 用 `animateScrollToItem(currentIndex)` 默认把当前行顶到视口顶部；改造中引入的 `contentPadding(top = 160.dp)` 与 `scrollOffset` 叠加，把当前行又往下推了约 480px，导致定位偏离。
- **修复**：
  - `LyricScreen.kt` 用 `derivedStateOf` 读取真实视口高度，`LaunchedEffect(currentIndex, viewportHeightPx)` 中调用 `animateScrollToItem(currentIndex, scrollOffset = -(视口高 * 0.38))`，把当前行稳定定位到视口约 38%~43% 处（居中偏上）；
  - 去掉顶部 160dp padding（避免与 scrollOffset 叠加），底部保留 280dp 让末行也能滚到中部；
  - 依赖 `currentIndex` 触发，随播放进度逐行平滑滚动；逐字高亮仍由 `position` 实时重绘。
- **模拟器验证**（Android 16，`Medium_Phone_API_36.0`）：
  - 播放在线歌曲「バウムクウェン・エンドロウル」进入全屏歌词，当前行「わざとじゃない」位于约 43% 处，上方 3 行、下方多行；
  - 间隔 6 秒后高亮行推进到「どうせ後く祭り 晒して、血祭り。」，**新行仍稳定在约 43% 处，上方歌词随之下移**，确认滚动跟随播放进度；
  - 截图：`docs/screenshots/lyric_scroll_10_fullscreen_v2.png`、`lyric_scroll_12_t6.png`。
- **验证**：31 个单元测试 0 失败；Release 重打包签名证书 SHA-256 不变，MD5 `552b8e36225627cbdb2a83c52acb4582`（当前版本，见文档首部）。

---

## 18. 登录零崩溃品控 + 机型兼容 + 歌词对比度 + 搜索交互（2026-12-06）

### BUG 9：点击登录进入扫码登录后闪崩（ApiException: 参数错误）

- **现象**：登录页点击「扫码登录」，二维码状态查询偶发 `ApiException: 参数错误`，被全局异常捕获记录并触发主线程重启（视觉上「闪崩」）。
- **根因**：`LoginScreen.QrLogin` 的轮询协程裸调用 `container.api.qrCheck(k)`；`NeteaseApi.qrCheck()` 内部 `get()` 对官方接口 4xx 会抛 `ApiException`，异常沿协程冒泡到 `Thread.DefaultUncaughtExceptionHandler`。`CrashReporter` 对主线程异常一律 `exitProcess(0)`，放大成闪崩。
- **修复**：
  - `LoginScreen.kt`：默认 `tab = 1`（手机登录优先）；`generate()` 全流程 `runCatching` + 校验 key 非空；轮询循环 `runCatching`，连续失败 5 次降级提示并停止；`loginSuccess()` / Cookie 导入 / 手机登录回调全部加异常隔离，任何分支不再把异常抛给协程顶层。
  - `NeteaseApi.kt`：`qrCheck()` 捕获 `get()` 异常并降级为 `800 + "状态查询中，请稍候…"`。
  - `CrashReporter.kt`：新增零崩溃护栏——从 `kotlinx.coroutines` 栈帧来的异常（协程异常）只记录不退出；仅主线程原生异常才安排重启。
- **验证**（模拟器 Android 16）：默认进入「手机登录」；切到「扫码登录」在二维码服务不可用时显示「二维码服务未返回有效凭证，请稍后重试 / 改用手机登录」，页面停留不闪崩；清空 logcat 后全程无 FATAL/崩溃记录。

### BUG 10：机型兼容——底部导航被系统导航栏顶起、歌曲被覆盖

- **现象**：真机三键导航下，子页面 MiniPlayer 被系统导航栏覆盖；部分页面底部导航栏被顶起。
- **根因**：`enableEdgeToEdge()` 下，`Scaffold.bottomBar` 的 MiniPlayer 未施加 `navigationBarsPadding()`；`MainTabs` 内 `NavigationBar` 同样缺少底部 inset。
- **修复**：`SPlayerApp.kt` 的 bottomBar MiniPlayer 用 `Column(Modifier.navigationBarsPadding())` 包裹；`MainTabs` 的 `NavigationBar` 加 `navigationBarsPadding()`。
- **验证**：模拟器首页、播放页、歌单详情页「时光雷达」三处底部栏均完整显示，位于系统手势条之上，无遮挡、内容不被覆盖。

### BUG 11：歌词页太白、几乎看不见字

- **现象**：浅色主题下歌词页背景接近白，歌词文字写死 `Color.White`，几乎不可见；当前行无焦点标识。
- **修复**：`LyricScreen.LyricLineItem` 按 `background.luminance()` 选择深色/白色文字；浅色底上 `primary` 过亮时高亮改用铜管色 `tertiary`；当前行增加圆角聚光背板 + 逐字进度高亮。
- **验证**：模拟器浅色主题进入全屏歌词，歌词清晰可读，当前行背板与高亮一眼可辨。

### 搜索页交互：键盘回车直接搜索

- `SearchScreen` 搜索框补 `KeyboardOptions(imeAction = ImeAction.Search)` + `KeyboardActions(onSearch = { submit() })`。
- **验证**：输入关键词后按回车，直接展示搜索结果，无需再点顶部「搜索」按钮。

### 交互细节：消除双层 clickable

- `MusicDecor.kt` 新增 `MusicIconButton`，用单一 `interactionSource` 同时驱动缩放动画与点击，避免 `IconButton(onClick=...) + musicPress(onClick=...)` 的双层 clickable / 双份涟漪。
- 首页搜索/设置按钮、MiniPlayer 播放/下一首按钮改用 `MusicIconButton`。

### 验证与交付

- `compileDebugKotlin`、`testDebugUnitTest`（31 用例）、`assembleDebug`、`assembleRelease`、`lintVitalRelease` 全部通过。
- Release 签名证书 SHA-256 `fe3baf75…c68d79d81606b1253580e8` 与历史一致；产物同步至 `dist/SPlayer-Android-1.0.0-release.apk`，MD5 `fbfbe0caab104d99404009beeae73177`。

---

## 19. 登录二维码加载与 -462 风控验证入口（2026-12-06）

### BUG 12：扫码登录页二维码没加载

- **现象**：用户点击扫码登录后显示「二维码服务未返回有效凭证」，没有二维码图片。
- **诊断日志定位到的真实响应**：

  ```text
  qrKey raw={"code":200,"unikey":"e04989f2-..."}
  qrCreate raw={"code":200,"data":{"qrurl":"https://music.163.com/login?codekey=e04989f2-...","qrimg":""}}
  ```

- **根因**：官方 `/api/login/qrcode/unikey` 返回的是**顶层 `unikey`**，旧 `qrKey()` 只读取 `data.unikey`；官方 `/login/qr/create` 的 `qrimg` 恒为空，参考项目 SPlayer-Next 实际是根据 `qrurl` 用 `uqr.renderSVG` 在本地渲染二维码。
- **修复**：
  - `NeteaseApi.qrKey()` 依次兼容 `data.unikey` / 顶层 `unikey` / `data.key`。
  - `NeteaseApi.qrCreate()` 用 `json.obj("data") ?: json` 兼容两种响应结构，并为 `qrurl` 补 `https://music.163.com/login?codekey=$key` 兜底。
  - 新增 `util/QrCode.kt`（ZXing），`LoginScreen.QrLogin` 优先解码服务端图片，否则用 `qrurl` 本地生成二维码；二维码彻底失败时保留「打开扫码链接」按钮。
- **验证**：Android 16 模拟器扫码页正常显示二维码，状态显示「已扫码，请在手机上确认」。

### BUG 13：手机登录 / 发送验证码返回 -462

- **现象**：用户使用测试手机号首次发送验证码成功；填入验证码并点击登录后显示「请求失败 (-462)」。后续排查发现 `/captcha/sent` 也会返回同一错误。
- **诊断响应**：

  ```json
  {
    "code": -462,
    "message": "请完成验证操作",
    "data": {
      "blockText": "验证成功后，可进行下一步操作哦~",
      "verifyUrl": "https://st.music.163.com/encrypt-pages",
      "url": "https://st.music.163.com/encrypt-pages?params=...&verifyType=40&verifyId=1007602&verifyToken=..."
    }
  }
  ```

- **结论**：这是网易云服务端风控验证，不是参数错误；参考项目 SPlayer-Next 也未自动绕过，只能把验证链接展示给用户完成。
- **修复**：
  - 参考 SPlayer-Next `processCookieObject`，在 `NeteaseOfficialApi` 注入进程级稳定设备指纹 `_ntes_nuid` / `_ntes_nnid` / `WNMCID` / `NMTID` / `deviceId`，并补齐 `os` / `osver` / `appver` 与请求头，解决验证码发送与登录会话不一致导致的「操作频繁」。
  - `ApiException` 新增 `verifyUrl` 字段；`NeteaseApi.check()` 对 `-462` 从 `data.url` / `data.verifyUrl` 提取链接并抛出。
  - `LoginScreen.PhoneLogin` 识别 `ApiException.verifyUrl` 后显示红色提示「需要完成网易云安全验证后再登录」与「打开网易云安全验证」按钮；`startActivity` 全程 `runCatching`，无浏览器时只提示不崩溃。
  - 完成验证后重新发送验证码会清空旧 `verifyUrl`，提示用户使用新验证码登录。
  - 诊断日志（`qrKey` / `qrCreate` / `cellphoneLogin` / `official login|captcha`）全部用 `BuildConfig.DEBUG` 包裹，release 包不再输出响应片段。
- **验证**：
  - `compileDebugKotlin`、`testDebugUnitTest`（31 用例）、`assembleDebug`、`assembleRelease`、`lintVitalRelease` 全部通过。
  - Android 16 模拟器：扫码二维码正常；用测试手机号触发 `-462` 后，页面显示安全验证提示和按钮；点击按钮成功唤起 Chrome；logcat 无 FATAL / AndroidRuntime 崩溃。
  - Release 签名证书 SHA-256 `fe3baf75…c68d79d81606b1253580e8` 与历史一致；产物同步至 `dist/SPlayer-Android-1.0.0-release.apk`，MD5 `1c59ac5736a7ae7a1120d3b2a365ba9d`。

---

## 20. 登录方式全量回归（2026-12-06）

用户要求四种登录方式逐项回归、全程配合。测试设备 Android 16 模拟器 `emulator-5554`，安装包为最新 release，logcat 全程无 FATAL / ANR / SIGSEGV。

| 登录方式 | 结果 | 说明 |
| --- | --- | --- |
| 扫码登录 | ⚠️ 用户侧未完成 | 二维码正常渲染、状态轮询正常（「已扫码，请在手机上确认」）；用户反馈手机端无法完成确认，非 App 崩溃 |
| 手机验证码登录 | 🚫 被网易云风控硬卡 | `-462` 验证只能在网易云官方 App 内完成，第三方 App 与系统浏览器均不可行（详见下） |
| 手机密码登录 | ⏭️ 跳过 | 与验证码登录走同一风控网关，大概率触发同一 `-462`，按用户决定改测 Cookie 导入 |
| Cookie 导入 | ✅ 成功 | 账号与在线歌单均加载成功（详见下） |

### -462 验证页无法在第三方 App 完成的根因（已实测确认）

- 现象：点击「打开网易云安全验证」，系统浏览器跳到 `music.163.com/download` 下载页，滑块验证出不来。
- 三轮实测：
  1. 系统浏览器打开 → 301 到下载页。
  2. App 内 WebView + 桌面 UA（`userAgentString`）→ 仍跳 `music.163.com/download`。
  3. WebView 注入 App 设备指纹 cookie + 拦截 `/download` / `/m/login` 跳转 → 验证页渲染出真正提示：**「请在网易云音乐app内打开本页面」**。
- 根因（验证页 `st.music.163.com/encrypt-pages/bundle.js` 中的硬编码判定）：

  ```js
  // 必须 UA 含 Netease 且存在网易云 App 原生注入的 JS Bridge
  window.navigator.userAgent.match(/Netease/) && !!window.MNB
  // 否则渲染「请在网易云音乐app内打开本页面」，并调用 orpheus 唤起官方 App
  // 滑块 token 走 window.MNB.getGuardianToken() 等原生方法
  ```

- 结论：`window.MNB` 是网易云官方 App 私有的原生桥接对象，第三方 App 无法真实提供；伪造 UA 也无法调用 `getGuardianToken()`。这是**网易云原生层封锁**，非 App 缺陷；参考项目 SPlayer-Next 同样无法绕过，仅返回错误。
- 处理：回滚无效的 WebView 内嵌实现（避免留下不可用的代码），登录页改为明确提示「网易云要求在其官方 App 内完成此安全验证」，并引导用户改用 Cookie 导入。诊断确认 `compileDebugKotlin` + `testDebugUnitTest`（31 用例）全绿。

### Cookie 导入回归（成功）

- 用户提供 `MUSIC_U` Cookie，用 ADB 分段输入到模拟器 Cookie 框，点击「导入并登录」。
- 结果：
  - 测试账号资料加载成功，头像、等级、粉丝/歌单数正常显示；
  - 「我的网易云歌单」拉到 4 个歌单；
  - 「我喜欢的音乐」歌单加载出 **170 首歌曲**，证明登录态不仅持久化，且在线 API 请求真实可用；
  - 全程 logcat 无 FATAL / API 错误。
- 关键坑：ADB 输入长文本要按 ~180 字符分段，且必须先用 uiautomator 定位输入框真实 bounds（本次为 `[63,479][1017,773]`，中心 `(540,620)`），按视觉比例估算坐标会因 Tab 自动跳转而点偏。
- 关键截图：`docs/screenshots/login_462_verify_entry.png`（-462 验证入口）、`docs/screenshots/login_cookie_tab.png`（Cookie 导入页）。登录成功与歌单截图因含真实账号资料未入库。
- 安全提醒：Cookie 等同登录态，回归完成后建议在网易云网页版退出登录使其失效。
- 交付：`compileDebugKotlin` / `testDebugUnitTest`（31 用例）/ `assembleRelease` / `lintVitalRelease` 全绿；Release MD5 `98d70da77c4c4fd2b4457e912acf25b3`，签名证书 SHA-256 不变。

---

## 21. VIP 标记 + 导航精简 + 登录入口低调化（2026-12-06）

### VIP 歌曲标记

- **检测结论（遗漏点）**：`Song.fee` 字段已存在、`NeteaseApi` 已解析 fee、用户 `vipType` 已有 VIP 图标；唯一遗漏是 `SongRow` 等歌曲列表 UI 从未展示 `fee`——VIP 歌曲数据层通了、展示层没接。
- **对齐参考项目**：SPlayer-Next `SongList.vue` 用 `fee===1 → VIP`、`fee===4 → EP` 标签；本项目做成铜管色细描边小烫金标（`FeeBadge`），比参考项目的 error 红标更契合音乐人主题。
- **接入范围**：`SongRow` 是全局共享组件（18 处调用：歌单/搜索/专辑/首页/队列/收藏等），改一处全覆盖；播放页歌名行也已接入。
- **模拟器验证**：搜索 `MONTAGEM`，`Montagem Nada Tropica`、`MONTAGEM Amedrontadora (Slow...)` 两首会员曲的歌名旁正确显示铜色 VIP 小徽标；非会员曲无徽标。截图 `docs/screenshots/vip_search_badge.png`。

### 导航精简为三项

- 底部导航由「发现 / 音乐馆 / 本地 / 我的」四项精简为「发现 / 音乐馆 / 我的」三项；「本地」从 tab 改为独立路由 `local`。
- `LocalScreen` 新增可选 `onBack`：作为独立页进入时显示返回键；无权限态也补了返回键（避免用户被困在授权页）。
- 「我的」页新增「本地音乐」快捷入口（`QuickEntry`），指向 `local` 路由，并改用 `musicPress` 弹性按压反馈。
- **模拟器验证**：底部导航三项均分、无「本地」；「我的 → 本地音乐」可进入本地页；全程无崩溃。截图 `docs/screenshots/ui_nav_three.png`。

### 登录入口低调化

- 用户反馈扫码/手机登录均有外部环境限制，要求把登录放到不起眼处。
- 「我的」页资料卡未登录态由「未登录 + 登录网易云账号 + 醒目登录按钮」改为中性的「本地音乐库 · 扫描本地歌曲 · 离线也能听」，无任何登录按钮/字眼。
- 登录入口收敛为「更多」分组末尾的灰色小字「账号」（无图标、无副标题、无箭头），仅懂技术的用户会注意到；已登录时显示「账号 · 昵称」，退出登录条目仅在登录后显示。
- **模拟器验证**：未登录态资料卡无登录引导，底部有低调「账号」入口；点击进入登录页正常。截图 `docs/screenshots/ui_mine_guest.png`。

### 细节打磨

- 清理全部 deprecated 图标警告：ArrowBack / Logout / Comment / PlaylistPlay / Send 改用 `Icons.AutoMirrored.Filled.*`。
- `BackButton` 增加可选 `modifier` 参数，供独立页定位返回键。
- 编译零警告（仅剩 Media3 `UnstableApi` 注解的无害提示）；31 单测全绿；logcat 无 FATAL / ANR / SIGSEGV。
- 交付：Release MD5 `1fa3fdeb1f8e4bce696ae98d3be9394d`，签名证书 SHA-256 不变。

---

## 22. 登录页精简为仅 Cookie 导入（2026-12-06）

- **改动**：移除扫码登录与手机登录两个 Tab，登录页只保留 Cookie 导入。原因见第 20 节：两条路径受网易云原生层风控限制，第三方客户端无法可靠完成。
- **登录页重写**：无 Tab，仅「账号登录」标题 + 说明 + Cookie 输入框 + 「导入并登录」按钮 + 「如何获取 Cookie？」折叠说明（5 步指南 + Cookie 安全提示）。
- **死代码清理**（全项目体检标准）：
  - `NeteaseApi`：删除 `qrKey` / `qrCreate` / `qrCheck` / `cellphoneLogin` / `passwordLogin` / `sendCaptcha` / `verifyCaptcha`；
  - `NeteaseOfficialApi`：删除对应 7 条官方路径映射，保留 `/logout`；
  - `ApiException`：移除 `verifyUrl` 字段；`check()` 简化；
  - 删除 `util/QrCode.kt`、`Models.kt` 的 `LoginQr`/`LoginQrState`，移除 ZXing 依赖（build.gradle + libs.versions.toml）；
  - 清理登录/验证码诊断日志。
- **模拟器验证**：登录页无任何 Tab、无扫码/手机字样；「如何获取 Cookie？」可展开完整说明；输入 Cookie 后按钮启用（导入登录核心逻辑与第 20 节一致，未改动）；logcat 无 FATAL / ANR。
- 交付：`compileDebugKotlin` + `testDebugUnitTest`（31 用例）+ `assembleDebug` + `assembleRelease` 全绿，仅剩 Media3 `UnstableApi` 无害提示；Release MD5 `a37af69443e746baa312fe8ed870fca0`，签名证书 SHA-256 不变。

---

## 23. Android TV 兼容：通用组件层统一适配（2026-12-06）

### 体检结论

- Manifest 层已完整：`LEANBACK_LAUNCHER` 入口、`android.software.leanback` 非必需、touchscreen/camera/gps 非必需。
- 但控件层覆盖严重不足：`tvFocusable()` 仅 6 处；`TvUtil.cardSize()` 从未被调用；约 24 个屏幕文件、160 处可点击控件没有统一焦点视觉。
- 用户选择「通用组件层统一适配」方案，避免逐页打补丁。

### 通用组件层改动

- `MusicDecor.kt`：
  - 新增 TV 版 `TextButton` 包装器，覆盖全部对话框文字按钮（关闭/取消/确认等 17 个文件）；
  - `musicPress` 内置 TV `focusable` + 焦点环，覆盖歌曲行、歌单卡、快捷入口等；
  - `MusicIconButton` 内置 TV 焦点，覆盖 MiniPlayer 播放/下一首、BackButton；
  - 新增 TV 版 `IconButton` 包装器（签名兼容 Material3），各页面只改 import 即全量生效；
  - `tvFocusRing` 用 `background + border` 而非 `drawBehind`——后者会被 IconButton 内部 background/ripple 盖住，导致焦点"看不见"。
- `TvUtil.kt`：
  - 新增 TV 版 `clickable` 包装器（签名兼容 foundation），各页面只改 import 即全量生效；
  - `tvFocusable` 与 `clickable` 的 `onFocusChanged` 必须在 `focusable` **之前**，否则观察不到焦点变化（本次实测踩坑）；
  - `cardSize()` 真正接入 `PlaylistCard`，TV 卡片 1.35× 放大。
- `SPlayerApp.kt`：`NavigationBarItem` 保持 `tvFocusable()`。
- `HomeScreen.kt`：TV 进入首页延迟 120ms 把焦点交给搜索按钮（太早请求会被 LazyColumn 忽略），并去掉与内置焦点重复的 `tvFocusable()`。
- `LoginScreen` / `SettingsScreen` / `SearchScreen` 等全部通过 import 替换覆盖，无逐页业务代码改动。
- Debug 开关：`adb shell setprop debug.splayer.force_tv 1` 可在普通手机强制走 TV 分支，Release 恒为 false。

### 模拟器回归（强制 TV 模式）

- 首页：进入即聚焦搜索按钮，紫色圆角焦点框清晰可见；歌单卡明显放大。
- 遥控器路径：搜索按钮 Enter → 搜索页 → Back → 首页；方向键在「播放全部 → 歌曲行 → 歌曲行」间逐项移动，焦点框跟随。
- 播放页：歌词预览卡可聚焦并高亮；播放控制按钮可聚焦。
- 歌词页：返回按钮聚焦框可见；歌词对比度正常，当前行约在视口 38% 处随播放滚动。
- 返回链：歌词 → 播放 → 首页 → 桌面全部正常。
- 关闭 `force_tv` 后手机端复测：无紫色框、卡片尺寸正常、无崩溃。
- logcat 全程无 `FATAL EXCEPTION` / `ANR in com.splayer`。
- 编译：`compileDebugKotlin` + `testDebugUnitTest`（31 用例）+ `assembleDebug` + `assembleRelease` 全绿。
- 交付：`compileDebugKotlin` + `testDebugUnitTest`（31 用例）+ `assembleDebug` + `assembleRelease` 全绿；最终交付包 MD5 `7c6bf7829d81e8d78a77616418a14017`，SHA-256 `f138fb4ee188335f72eddcb4c91fdfc2328454b6b43b675b4051439bfe6a8a22`，签名证书 SHA-256 不变。

---

## 24. 底部导航多余一行 + 收藏电台接口修复 + Release 重打包（2026-12-06）

- **现象 1**：首页底部导航栏（发现/音乐馆/我的）下方、系统三键导航栏之间多出一栏空白。
- **根因 1**：`MainTabs` 的 `NavigationBar` 重复施加 `navigationBarsPadding()`。`Scaffold` 已通过 `contentPadding` 把系统栏 insets 施加到 `Box(Modifier.padding(padding))`，二者叠加产生多余空白。
- **修复 1**：`SPlayerApp.kt` 移除 `NavigationBar` 上的 `navigationBarsPadding()`；`Scaffold.bottomBar` 内的 MiniPlayer 保留（不在 contentPadding 内，需自行处理 insets）。
- **现象 2**：登录后「我的收藏 → 电台」tab 显示「接口未找到!」。
- **根因 2**：`userRadios()` 走 `/dj/sublist`（NeteaseCloudMusicApi 扩展路径），官方 API 通道无映射，被直译成官方不存在的 `/api/dj/sublist`，与第 12 节评论区 BUG 6 同类。
- **修复 2**：`NeteaseOfficialApi.kt` 新增 DJ/Radio 映射，`/dj/sublist` → `/api/djradio/get/subed`（WEAPI，limit/offset/total=true，cacheable=false）；补齐 `/dj/catelist` → `/api/djradio/category/get`、`/dj/recommend` → `/api/djradio/recommend/v1`、`/dj/toplist` → `/api/djradio/hot`、`/dj/detail` → `/api/dj/radio/detail`、`/dj/program` → `/api/dj/program/byradio`、`/dj/program/detail` → `/api/dj/program/detail`、`/dj/sub` → `/api/dj/sub` 与 `/api/dj/sub/cancel`（退订），写接口均不缓存。`NeteaseApiExtra.userRadios` 兼容官方顶层 `djRadios` 与自建 `data.djRadios` 两种结构。
- 关键坑：官方退订电台路径是 `/api/dj/sub/cancel`，不是 `/api/dj/unsub`；`putInt/putBool` 参数是 `String?`/`Boolean`，不能传 Int。
- **验证**：`assembleDebug`（两次）与 `assembleRelease`（含 `lintVitalRelease`）均 BUILD SUCCESSFUL。本轮未跑模拟器实机，上线前建议补冒烟：登录后收藏电台 tab 加载、底部导航无多余空白、音乐馆电台页正常。
- **Release 重打包**：产物同步至 `dist/SPlayer-Android-1.0.0-release.apk`，MD5 `7c6bf7829d81e8d78a77616418a14017`，签名证书 SHA-256 `fe3baf7523dad43434c83f6080982436d89e265096c68d79d81606b1253580e8` 与历史一致，可原地覆盖升级。
