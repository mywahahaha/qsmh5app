# 安卓工程构建与联调指南

## 1. 当前交付状态

**2026-11-02 进度更新：用户已确认此前 Android 版本完成真机测试。** 后续同日新增的悬浮球 dp 尺寸、垂直位置、GIF 动画、安装器唤起后退出游戏任务及 H5 首帧就绪后淡入须单独复验，不沿用此前验收结论。本文的当前测试进度以本节为准；下文带日期的模拟器、离线测试及未执行记录保留为历史验证依据。用户未随本次确认提供设备型号、Android/API、WebView、APK 版本及逐项日志，具体覆盖信息可补录到测试记录中。

真机测试完成与[代码和文档审查问题](代码与文档一致性审查_code-documentation-audit.md)的修复进度分别记录；最新悬浮球变更见下方“悬浮球尺寸与垂直位置新规则”。

2026-10-28 初始化更新配置已修订为 `open/width/height/popup/force/title/time/desc/version/url`，详见 [初始化接口字段说明](初始化接口字段说明_initialization-api.md)。`popup=1` 外部浏览器更新、`popup=0` 内部下载安装；原生弹窗及主流程已接线，本次验证与真机验收边界见下方“原生版本更新验证”。

| 模块 | 当前状态 | 验证边界 |
| --- | --- | --- |
| Android Gradle 工程 | 已建立，Kotlin/JDK 17，最低 API 23 | 单元测试与 Debug 构建通过；Android 真机测试已完成（用户确认） |
| 原生业务模块 | 初始化、隐私同意、原生版本更新、Token 登录、阿里云登录、H5 登录、悬浮球与运营心跳已接入 MainActivity；图标由出包资源覆盖模板占位图 | 此前版本 Android 真机测试已完成（用户确认）；最新悬浮球位置变更待设备复验；具体系统、运营商及场景覆盖以实际测试记录为准 |
| Windows 出包 GUI | Tkinter 参数表单、路径选择、配置保存、后台构建服务已实现 | Python 3.8 单测；需在 Windows 桌面完成 GUI 手工验收和真实签名 APK 构建 |
| 渠道分包/读取 | 沿用 `tools/channel_apk.py`；Android 端 `ChannelCodeReader` 已实现并接入 `GameInfo`、Bridge 和请求 Header | 合成 Signing Block 测试通过；Android 真机测试已完成，真实 APK 的 apksigner 验证结果单独记录 |

此文档记录当前工程实现与验收缺口；业务定义仍以需求文档及 JSBridge 方法清单为准，不将模拟测试当成设备验收。

## 2. Android 工程构建

安装 JDK 17、Android SDK Platform 36 和 Build Tools。Windows PowerShell 设置 SDK 路径后运行：

```powershell
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
cd android
.\gradlew.bat testDebugUnitTest assembleDebug
```

Debug APK 位于 `android/app/build/outputs/apk/debug/app-debug.apk`。正式多游戏出包请使用 GUI，不要直接修改模板里的包名、游戏 ID 或签名信息。

## 3. Windows GUI 母包出包

使用 Python 3.8 或更新版本，且已安装 JDK 17、Android SDK Platform 36。可以双击项目根目录的 `启动出包工具_start_packager.bat` 启动；也可以执行：

```powershell
py -3 -m packager.gui
```

GUI 表单要求填写游戏 ID、版本、桌面名称、Android 包名、签名 alias 和签名密码，并选择 keystore、PNG 图标、闪图目录和输出目录；游戏全屏模式必选横屏或竖屏，默认横屏，构建时写入 APK Activity 的固定屏幕方向。点击保存/加载配置时分别选择独立 JSON 文件，默认保存文件名为配置名称；签名密码不会保存，加载后须重新填写。Gradle 在临时工程副本中运行；构建参数与签名信息通过临时文件传入，并在构建结束后删除。

构建完成后，输出目录同时生成 `<Android包名>_<游戏版本>.apk` 和同名 `.txt`。信息文档使用本次配置的游戏名称、ID、版本和包名；“包签名”字段是**实际 APK 签名证书的 MD5 指纹**（32 位小写十六进制，不含冒号），供阿里云号码认证方案配置使用。出包工具使用 Android SDK Build Tools 中的 `apksigner verify --print-certs` 验证签名并读取指纹；验证失败、缺少工具或未取得唯一有效指纹时返回失败，不覆盖已有 APK 和信息文档。生成时间采用运行 GUI 电脑的本地时间。APK 与文档中的版本都取 GUI 的游戏版本。

### 在其他 Windows 电脑部署

- 将整个项目目录复制或克隆到新电脑，保留 `android`、`packager` 及 Gradle Wrapper 文件；不要只复制 GUI 脚本。
- 安装 JDK 17、Python 3.8+、Android SDK Platform 36 和 Android SDK Build-Tools；将 SDK 安装在默认 `%LOCALAPPDATA%\Android\Sdk`，或提前设置 `ANDROID_HOME` / `ANDROID_SDK_ROOT`。
- 双击 `启动出包工具_start_packager.bat`。脚本从自身所在目录启动 GUI，并自动尝试探测默认 Android SDK；需联网下载的 Gradle 依赖会在首次构建时获取。
- 更换电脑后，在 GUI 中重新选择该电脑可访问的签名证书、PNG 图标、闪图目录和输出目录；必要时填写新证书 Alias/密码。保存的 JSON 配置可拷贝使用，但其中的文件路径必须在新电脑存在或重新选择。签名证书和密码应安全单独传递，不要放入仓库。

### 闪图资源命名

当前映射器读取目录内 PNG 文件名中的尺寸标记，例如 `横板-1280x768.png`、`竖版-750x1334.png`，按宽高比复制到临时 Android 工程 `drawable-nodpi` 资源，资源名形如 `splash_landscape_1280x768.png`。非 PNG、文件名无尺寸、方形图会在构建前报错。样例资源目录见 `refs/打包资料/证书/闪图`。

映射器同时生成 `qsm_splash_images` 资源数组，Activity 启动时读取该数组：优先选择与屏幕横竖方向一致、宽高比最接近的图片；比例相同时优先高分辨率。缺少对应方向时回退到目录内其他方向的图片；空目录不展示本地闪图。重复尺寸只登记一次。

本地闪图使用等比例 `centerCrop` 全屏展示，首个 H5 页面可见后退出，最短展示约 1.2 秒、最长约 5 秒，初始化失败时立即退出以显示错误。初始化接口返回的 `bgImage` 是后续 H5 页面的底层背景，与本地闪图独立。启动窗口使用黑底；Android 12 及以上的系统启动阶段隐藏默认图标，随后衔接应用内闪图。修改后须重新出包并安装，已安装的旧 APK 不会自动应用模板修复。

初始化接口返回 `code!=0` 时，立即隐藏闪图，在原生页面显示“游戏初始化失败：”加服务端 `msg`，停止后续启动流程；失败响应无需包含 `data`。`msg` 缺失或空白时显示错误码作为回退提示。

### 游戏期间屏幕常亮

游戏页 `web_game` 首次成功显示后，通过 `FLAG_KEEP_SCREEN_ON` 保持前台游戏窗口常亮；福利大厅和运营弹窗覆盖游戏期间继续常亮，不依赖悬浮球是否启用。关闭游戏窗口、退出登录或重新初始化时清除常亮标志；登录页沿用系统自动息屏设置。

常亮仅对前台窗口生效，切到后台恢复系统息屏策略，手动按电源键仍可锁屏；无需新增权限或修改手机全局设置。须重新构建并安装 APK 后生效，仅对旧母包重新渠道分包不会更新此行为。

设备回归用例 `MainActivityFloatingBallTest#loadedGameKeepsScreenAwakeUntilGameCloses`、`logoutRestoresAutomaticScreenTimeout` 覆盖登录、游戏加载、福利大厅、关闭游戏及退出登录。2026-11-02 用户已确认完成真机测试，常亮相关真机测试进度同步为已完成。后续变更复验包括：静置超过系统息屏时间后仍亮屏、后台自动息屏及手动锁屏；自动化设备用例是否执行另按运行日志记录。

### H5 Bridge 注入与就绪

初始化 `h5Pages` 中的隐私页（`agreement`）、登录页（`login`）和游戏页（`game`）均通过同一容器注册 `QSMNative`，对配置中可信主机的顶层页面注入 `QSMH5APP`。支持 `DOCUMENT_START_SCRIPT` 的 WebView 在页面脚本执行前完成注入；页面刷新和 `changeGameUrl` 后继续生效。旧 WebView 通过页面开始和加载完成回调补注入，不能保证首段同步脚本即可调用。

H5 初始化时先检查 `window.QSMH5APP`，未就绪则监听 `window` 的 `QSMH5APPReady` 事件后再调用；现有等待 Bridge 的轮询方式也可继续使用。注入脚本幂等，不会因补注入清空待返回的回调。原生方法分发到 UI 线程执行，避免 H5 打开/关闭窗口时跨线程操作 WebView。

设备回归测试：在 `android` 下执行 `./gradlew.bat connectedDebugAndroidTest`，覆盖隐私同意、登录通知、游戏 Token 读取、刷新与切换地址、打开配置窗口，以及非配置页面不注入。测试 Activity 和本地 HTTP 测试权限只进入 Debug APK。

线上页面只读联调可显式执行：

```powershell
.\gradlew.bat connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.qishimeng.game.bridge.BridgeInjectionTest#configuredLivePagesCanCallBridge' '-Pandroid.testInstrumentationRunnerArguments.bridgeLivePages=true'
```

该联调从游戏 ID 92 的初始化响应读取页面地址，逐页检查 `QSMH5APP.getGameInfo` 回调；不执行线上登录或隐私同意。2026-10-21 在 Android 15 WebView 中验证：线上隐私页、登录页、游戏页均注入成功且 `getGameInfo` 回调正常；隐私页和登录页的 `Bridge.bridgeOver` 均已就绪。

仍有 H5 调用迁移问题：登录页 `Base.sdkGetPreferenceData`、`Base.sdkLoginSuccess` 的部分路径调用旧 `QsmSDK`，游戏页 `Base.getSdkBaseData` 仍读取旧 `QsmSDK.getGameConfigInfo`。线上三个页面中的 `window.QsmSDK` 均为 `undefined`。这部分 H5 业务调用需对齐新接口，单纯完成 `QSMH5APP` 注入不能证明这些旧调用可用。

### 游戏登录后的悬浮球显示

2026-10-22 排查发现，初始化解析器已读取 `floatball`，但原有 `MainActivity` 没有创建 `FloatingBallView` 或连接 `FloatingBallController`；Bridge `setFloatingBall` 仍是固定返回 `false` 的占位回调，因此即使配置 `show=true` 且游戏加载成功也不会显示。

现已将悬浮球接入主流程：登录成功且 `web_game` 文档可见提交后，按初始化的显隐、图标、尺寸和位置创建。悬浮球位于独立原生层，保持在游戏 WebView 上方。H5 `setFloatingBall` 更新真实运行状态；点击悬浮球打开福利大厅，福利大厅打开时隐藏、关闭后恢复最新状态；游戏关闭或退出登录时隐藏，Activity 销毁时释放图片线程和视图。

`MainActivityFloatingBallTest` 运行真实 MainActivity，仅替换外部初始化/Token HTTP 传输，页面和图标使用本地真实 HTTP 服务。覆盖 H5 登录、Token 登录、游戏文档提交前不创建、初始隐藏、提前设置运行状态、激活图标、福利大厅开关、退出和关闭游戏；截图中心像素断言用于确认图标实际绘制在游戏页面上方。该设备回归不代表线上图片资源及完整设备矩阵已验收。

首次接入修复前 3 项专项均复现失败，接入后均通过。

同日对用户当前安装的正式包继续排查，确认悬浮球已在游戏上层创建，但横屏 `1280×720` 下，`width=36、height=36、right=10、bottom=200` 经当时的宽度缩放后，实际球框为 `[1117,-119,1245,9]`，仅露出 9 像素。此前夹具使用较小的 `bottom=20`，未覆盖该真实配置问题。当时修复为优先采用悬浮层实测宽高，将尺寸与位置限制在可见区域内；窗口尺寸变化时重新计算，拖动上界也保证非负。以下坐标为历史记录，垂直偏移单位已在 2026-11-02 再次调整。

新增横屏大间距、窗口缩小和超大尺寸三个设备回归，修复前三项均能复现越界、修复后均通过。截图断言等待实际屏幕合成，避免启动闪图尚未退出或图标属性已更新但帧尚未绘制时误判。当时全量验证为 64 项单元测试通过、37 项设备测试中 33 项通过及 4 项按配置跳过，Debug 构建通过。独立只读代码审查未发现本次越界修复的待处理问题。

已使用天尊传奇现有出包配置重新生成正式签名 APK，通过签名验证并覆盖安装至 `emulator-5554`。用户完成登录后，现场截图确认右侧“福利”悬浮球完整可见；当时线上配置下球框为 `[1160,500][1245,585]`，位于 `1280×720` 可见区域内，所属独立原生层的绘制顺序为 2，在游戏 WebView 之上。

其他已安装的 APK 仍须重新出包并安装，旧包不会自动应用代码变更。心跳主流程接入已于 2026-10-29 补齐，见下节；此前正式包仍不具备这次补齐的逻辑。

### 悬浮球尺寸与垂直位置新规则（2026-11-02）

- Android 初始化解析保留 `top/bottom` 小数，`top` 存在时完全忽略 `bottom`，包括无效的 `bottom`；两者均缺失时按 `top=0`。
- `width/height` 单位为 dp，只按 `floor(配置值 × density)` 转换为 px，不再按 360 宽设计基准缩放。例如 `20 × 20` 表示 20dp × 20dp，在 density=3 时为 60×60px，横竖屏宽度变化不放大球体。
- 仅 `0 < top/bottom < 1` 按悬浮层完整高度比例计算，`0.2` 表示 20%；`0` 贴边、`值 ≥ 1` 按 dp 转 px，`1` 表示 1dp。此前同日草案中的物理 px 约定已被该 dp 约定替代。
- `top` 从球上边缘、`bottom` 从球下边缘量距，最终限制在容器内并向下取整；窗口改变时重新计算。仅 `left/right` 保留历史宽度缩放，计算公式与 PC 视觉差异见[初始化接口字段说明](初始化接口字段说明_initialization-api.md#为什么宽高与-pc-的同数字像素观感不同)。
- 回归测试覆盖小数解析、top 优先、默认顶部、1dp 边界、dp 密度换算、比例不受密度影响、上下边缘、视口变化及越界。设备夹具包含 `fractionalTopWinsOverBottomInActualView`、`configuredDpSizeDoesNotGrowWithHostWidth`，并增强 `ballRepositionsWhenItsHostViewportShrinks`、`landscapeGameKeepsLargeBottomOffsetBallFullyAboveGame` 的实际坐标断言。
- 前一轮垂直位置改动验证：Android 115 项单元测试、Python 出包工具 20 项、渠道工具 2 项及 JavaScript 7 项回归全部通过，Debug、Release 及设备测试 APK 构建成功。新增解析测试已在修复前复现失败；恢复旧优先级及小数截断行为时，布局测试也会失败。该记录保留为历史，不代表 dp 纠正后的验证结果。
- dp 纠正后验证：新增的尺寸 dp 换算与垂直偏移 dp 换算两项测试均在旧实现上失败，修正后全量 Android 117 项单元测试通过；`testDebugUnitTest assembleDebug assembleRelease assembleDebugAndroidTest` 成功，Python 出包 20 项、渠道 2 项、JavaScript 7 项回归均通过。构建保留现有 AGP/compileSdk 提示及测试 API 弃用警告；`adb devices -l` 无连接设备，设备用例仅编译，未执行设备回归或真机验收。
- 重新构建并安装后，需复验 20dp 宽高、横竖屏、小数比例、top/bottom 同传、1dp 边界、垂直拖动及容器尺寸变化；此前真机完成状态不覆盖本次变更。
- 旧包不会自动更新。仅重新渠道分包不能获得此实现；使用原宽高和 `bottom=200` 等配置时，需按新的 dp 尺寸与间距核对布局。

### GIF 动画与安装后退出（2026-11-02）

- GIF 根因：旧悬浮球通过 `BitmapFactory.decodeStream` 得到静态位图，即使地址为 GIF 也不会播放。已只读核验用户提供的 `2026080308461747.gif`：90×90、25 帧、无限循环，素材本身具有动画。
- Android 悬浮球改用 Glide 4.16.0，兼容最低 API 23；按内容识别静态图片及 GIF，并绑定宿主 View 的生命周期。显示/隐藏与前台/后台控制播放，图标切换和视图销毁时清理旧请求。同状态、同地址不重载；GIF 的帧时间和循环设置来自素材，尺寸继续遵守 dp 规则。
- 内部下载更新成功唤起安装器后，使用 `FLAG_ACTIVITY_NEW_TASK` 分离安装任务，再 `finishAndRemoveTask()` 退出并移除游戏任务。未知来源授权设置打开或权限拒绝时不退出；安装器启动异常仍按原异常策略处理。成功发起后不继续登录，安装完成或取消后需从桌面重新打开，重新初始化。外部浏览器更新不走该退出分支。
- 不调用强杀进程、不立即删除 APK；安装器仍通过 FileProvider 和临时 URI 读取权限获取文件。成功启动安装页面不等于安装完成，也不能据此确认厂商推荐页问题已经在原手机解决。
- Windows 新增 Robolectric 4.14.1 本地 Android 环境测试：`FloatingBallImageTest` 在 API 23/28 以本地 HTTP 和真实多帧 GIF 验证帧推进、PNG/GIF 切换、隐藏/前后台暂停恢复及销毁；`ApkInstallerLifecycleTest` 验证成功后退出、独立任务标记、授权返回和失败不退出。Windows JVM 的 FileProvider 路径包含检查不兼容其文件分隔符，因此该测试仅替换 URI 生成边界，真实 URI 读取仍由设备用例 `ApkInstallerTest` 验证。
- 设备用例 `MainActivityUpdateTest#internalDownloadRequestsInstallThenExitsAndNextLaunchCreatesFreshGameTask` 已改为检查自动安装请求、旧 Activity 退出及再次启动创建新 Activity，不自动点击系统安装确认。真实手机需复验完整覆盖升级、取消安装、拒绝/允许未知来源权限，以及桌面入口是否回到正常启动流程。
- 本轮验证：新增 9 项专项测试已在旧实现上复现失败，修复后通过；全量 Android 单元测试 126 项通过，失败、错误及跳过均为 0。`testDebugUnitTest assembleDebug assembleRelease assembleDebugAndroidTest` 构建成功，Python 出包工具 20 项、渠道工具 2 项及 JavaScript 7 项回归通过。构建仍有现有阿里云 AAR 的 D8 栈映射警告、AGP/compileSdk 提示及 API 弃用提示；`adb devices -l` 无连接设备，本轮设备用例仅编译，未执行真机验收。
- 本次须通过 GUI 重新构建并安装母包后再复验；仅渠道分包不会改变逻辑。已经安装的旧版本更新器不具备新退出行为，须先使设备运行包含本次改动的 APK，才能验证后续在线更新的退出流程。

### 运营心跳与弹窗管理（2026-10-29）

- 登录完成、游戏页 `web_game` 可见且悬浮球显示后，等待 `popupInterval.interval` 秒首次 POST `popupInterval.url`，请求体 `{}`，携带现有八项请求头和当次 Token（含 `Notchscreen`、`Screenmode`）。每次请求完成后等待配置间隔再发下一次，不并发叠加。
- `code != 0` 忽略，`code = 0` 同步 `data.floating_ball.show/active` 与 `data.popup_pages`。同状态不重新加载球图标；隐藏球不停止已有轮询，后续响应可恢复。
- 只清理已标记的运营弹窗。所有初始化 `h5Pages` 实例及其他功能窗口受保护；已存在 instance 不重载、不换地址、不前置。新运营窗口按清单顺序创建并前置。
- 新运营页 Bridge 使用原生来源和主 frame 校验，拒绝子 frame、其他主机和已销毁实例的请求。不支持 `WEB_MESSAGE_LISTENER` 的旧 WebView 只展示页面、不授予不安全的原生入口，并输出 `QSMHeartbeat` 警告；应更新 Android System WebView。功能页现有 Bridge 兼容路径不在本轮全面重构范围。
- 退出登录、关闭 `web_game` 停止轮询，重新显示球后重新计时；新会话恢复初始化球状态。宿主销毁释放线程，旧请求及主线程排队响应失效。
- 2026-10-29 实施阶段的模拟测试覆盖实际本地 HTTP 请求、业务成功/非零码、隐藏与恢复、弹窗清单、重复实例、退出重启及过期回调，当时未进行真机打包或设备端 Bridge 注入时序测试。2026-11-02 用户已确认完成 Android 真机测试，当前进度见第 1 节。

### 游戏角色按游戏索引及加载后清理

2026-10-22 调整角色 Bridge：`getGameRole({gameId:266})` 只需游戏 ID，无法读取时 `data:false`；`saveGameRole` 保持原参数，以 `gameId` 为唯一索引全量替换角色，未传可选字段不保留旧值，其他游戏资料保留。`web_game` 每次主文档成功提交后清空所有游戏角色，包括首次加载、刷新和 `changeGameUrl`；加载中、失败及其他页面加载不清理，也不影响通用本地存储。

2026-10-22 历史验证：新增真实 MainActivity 设备测试覆盖上述 Bridge 契约、持久化、加载等待、切换地址成功/404 失败、登录/福利页隔离，以及通用存储保留。崩溃前 3 项角色专项设备测试全部通过，独立只读审查未发现待修问题。系统崩溃后隔离损坏的 Gradle 转换缓存并强制重新构建，66 项单元测试通过、Debug APK 构建成功；当时完整设备回归因模拟器调试连接离线未能重新执行，尚未重新生成或安装正式签名包。2026-11-02 用户已确认完成 Android 真机测试，当前进度见第 1 节；源码后续变更仍须重新出包安装。

### H5 页面加载容错与错误码

隐私页、登录页、游戏页和共用容器打开的其他 H5 窗口，加载主文档与自动重试期间保持静默，不显示加载文案、进度或重连提示。连接失败、代理错误、DNS 错误、超时及临时 HTTP 错误在首次失败后最多自动重试三次（含初次共四次），每次等待主文档可见提交最多五秒，失败后不额外延迟重试。Android 加载期间整个页面窗口保持透明，WebView 继续布局与加载，保留底层游戏或启动背景；内部面板屏蔽 WebView 系统错误文档，但不向用户显示深色加载遮罩。主文档可见提交后撤去内部面板，再以约 200ms 淡入 H5；最终失败时才淡入原生错误码及“重试”“网络设置”按钮。从设置返回后重新加载；手动重试重新计算尝试次数，并立即隐藏上次错误提示。

2026-11-02 首帧显示调整：原 `WebContainer.open()` 在发出加载请求后立即淡入整个窗口，导致 `WebPageView` 的 `#14181E` 加载面板先覆盖游戏。现由 `WebPageView` 统一控制显示时机，首次加载、导航和重试时取消未完成淡入并保持透明；仅有效的主文档可见提交或最终失败才淡入。点击悬浮球打开福利页时保留游戏实例与画面；已有大厅实例继续复用置顶。关闭加载中的窗口后忽略迟到回调。该改动不等待 H5 全部资源或业务初始化完成，也不改变 H5 自身绘制的背景与加载画面。

本次新增 `WebPagePresentationTest`：API 23/28 下验证等待首帧、有效提交与重复提交、无关/提前提交、自动重试与最终失败、手动重试恢复以及关闭后的迟到回调。设备 HTTP 用例增加 `slowWelfareKeepsGameVisibleUntilFirstContentCommit`，以延迟响应核验福利页等待期间游戏实例仍在且新窗口透明；原重试用例新增透明度断言，成功等待条件纳入淡入完成。设备用例需在连接设备后执行，不能用本地回调测试替代 WebView 真机渲染验收。

本轮验证：上述 12 项显示时机专项测试在原实现上均因窗口提前显示而失败，修改后通过；全量 Android 单元测试 138 项通过，失败、错误及跳过均为 0。`testDebugUnitTest assembleDebug assembleRelease assembleDebugAndroidTest` 构建成功，保留现有 AGP/compileSdk 提示与测试 API 弃用警告。`adb devices -l` 无连接设备，设备测试仅编译；须用 GUI 重新构建母包并安装，复验首次点击悬浮球、慢网等待、失败与重试、关闭后再次打开，旧 APK 不会随源码修改自动更新。

| 错误码 | 含义与处理 |
| --- | --- |
| `H5_PROXY` | 代理连接失败，检查模拟器/WLAN 代理配置或更换网络 |
| `H5_DNS` | 域名解析失败，检查网络或 DNS |
| `H5_CONNECT` | 服务器连接或数据传输失败，检查网络及应用联网设置 |
| `H5_TIMEOUT` | 主文档在五秒内未能可见提交 |
| `H5_SSL` | 证书或安全连接校验失败，检查设备时间或网络；取消请求且不自动重试，不绕过证书验证 |
| `H5_HTTP_状态码` | 主文档 HTTP 失败；408、429、5xx 有限重试，其他 4xx 直接提示 |
| `H5_NETWORK` | 其他 WebView 主文档连接错误 |

仅主文档失败会替换整页；图片、脚本等子资源的失败以及 H5 自己的接口错误不触发原生整页重试。此处理不代表检查 H5 业务初始化是否完成。刷新、切换游戏地址时重新管理加载状态；窗口关闭后立即停止等待和重试。提示不展示完整 URL、账号或设备码。

自动重试只重放明确为 GET 的页面请求；页面内 POST 表单等非 GET 主文档失败后直接提示，不自动重复提交或转换为 GET。手动恢复使用最近一个明确的 GET 页面地址，便于重新操作表单。重定向的最终主文档失败同样进入错误码提示。

设备回归使用本地真实 HTTP 服务与拒绝连接端口，覆盖初次加载和三次自动重试期间无提示、503 四次失败后提示及手动恢复、404、图片失败、真实连接失败、五秒超时后恢复、关闭窗口取消重试、302 重定向成功/失败，以及 POST 失败后不自动改为 GET。执行 `./gradlew.bat connectedDebugAndroidTest`；代理错误分类另由单元测试覆盖。当时未连接故障夜神环境；2026-11-02 用户已确认完成 Android 真机测试，具体环境覆盖按实际记录保留。

### 本地 Token 自动登录与清理

隐私同意且本地存在非空 `accountToken` 时，使用 POST `/h5_app/login_by_token`，请求 Header `Accountoken` 携带该 Token。

- `code=0` 且 `data.token` 是非空字符串：覆盖本地加密存储，完成登录并打开游戏页。
- 任意 `code!=0`：删除本地 Token，完成持久化后回退后续登录方式；不再依赖服务端失效码列表。即使失败响应含 `data.token`，也不保存。
- 未收到有效业务响应的网络异常：保留旧 Token并回退；`code=0` 但缺少有效新 Token 时也回退，不视为成功。

原生 `gameInfo()`、Bridge `getGameInfo` / `getAccountToken` 与后续原生请求都从同一存储读取最新 Token。删除后返回空字符串，请求 Header `Accountoken` 为空；已创建的一键登录服务在兑换时同样重新读取，避免旧快照残留。重新启动且期间没有其他方式登录成功时，跳过 Token 登录，继续阿里云或 H5 登录。

设备回归覆盖真实加密存储、WebView Bridge、实际 HTTP Header 和成功刷新。跨进程专项使用 `AccountTokenRestartTest`，依次传入 `tokenRestartPhase=prepare`、结束目标进程、再传 `tokenRestartPhase=verify`；校验两阶段 PID 不同且重启后不再请求 Token 登录。该专项默认跳过，运行时使用独立测试包。

### 阿里云一键登录顺序与接入检查

当前顺序为：隐私流程完成 → 有本地 Token 时尝试自动登录 → `gamebox.android.open=1` 且配置有效时尝试游戏盒授权 → 初始化 `aliyunOnekeyConfig.open=1` 时尝试阿里云一键登录 → 取消或失败后回退 H5。本地 Token 登录成功时跳过游戏盒及一键登录，游戏盒确认成功时跳过阿里云及 H5。

2026-11-25 增加游戏盒授权：在公共 `Alarms/qsm/`（兼容 `Allarms/qsm/`）按配置数组匹配第一个 `.mp3` 文本文件，POST 文件 Token 到 `gamebox.api`。仅验证成功才展示来源、账号、图标及授权按钮，用户确认后保存响应 `data.token` 并进入游戏；取消、系统拒绝读取、读取失败、验证异常均接续阿里云/H5。完整字段及 Android 分区存储限制见[初始化字段说明](初始化接口字段说明_initialization-api.md#android-游戏盒授权登录-datagamebox)。

需重点真机复验 Android 10+ 的跨应用媒体索引及无新增授权时的可读范围；当前已按用户要求直接试读，不主动申请媒体/存储权限。仅给文本改 `.mp3` 后缀不保证可被系统媒体索引识别。本地回归不能替代另一个产品写入文件后的真实联调。代码变更需重新构建母包及渠道包后生效。

本轮自动验证：201 项单元测试通过，Debug、Release 模板构建及 Release 必要 Lint 检查成功。游戏盒授权确认使用同步加密保存，写入失败进入回退；独立审查复核后无残留重要问题。全量 `lintDebug` 仍被两项既有错误阻断：`NotchScreenDetector.kt:21`（NewApi）与 `StartupSplashView.kt:10`（AppCompatCustomView）；本轮未修改这两个文件，也未生成生产签名渠道包。

同日真机联调修正：服务器成功响应使用 `app_icon`，客户端已按用户要求仅读取该字段；手机号可缺失或为空，不阻断授权且不显示空括号。新增回归后，208 项单元测试及 Debug/Release 构建通过，独立审查无重要问题。排障可使用 `adb logcat -s QSMGamebox:I '*:S'` 查看权限、文件读取、验证及弹窗阶段；日志不输出 Token 或响应正文。需重新构建并安装新包后生效，既有 1.0.2 APK 不会自动更新原生代码。

2026-11-26 界面与稳定性调整：标题改用用户提供的透明人像图标；“是否以此账户登录游戏？”独立展示；两个应用图标宽高缩小 10%，按钮基准高度缩小 10%，账号行距及其上方留白收紧。复现并修复了重复权限回调导致二次验证、后续失败关闭已有授权框的问题，每个游戏盒会话只允许一次验证。212 项单元测试与 Debug/Release 构建通过；20 轮已有权限的新 Activity 回归均显示授权，取消后重建及小窗口滚动可达性检查通过。

当前仍没有 adb 设备，这些测试不是实际进程冷启动，不能认定重复回调就是手机偶发回到 H5 的原因。请安装新母包/渠道包后复验；再次出现时保留 `QSMGamebox` 日志。日志现可进一步区分 `verify_http_failed:<状态码>`、`response_business_rejected:<业务码>`、`response_invalid_field:<字段名>` 与 `dialog_show_failed:<异常类型>`；不输出真实 Token、完整响应或异常消息。

同日进一步收紧样式：使用用户提供的关闭 PNG，左右标题图标缩小 15%并垂直居中；说明文字、应用图标与账号区域的显式上下留白减半；按钮文字减至 18sp，高度在上一轮基础上再缩小 10%。212 项单元测试与 Debug/Release 构建通过，既有关闭、取消和小窗口滚动检查继续通过；视觉效果需重新出包安装后复验。

2026-11-26 最终要求：中间图标账号卡片改为内容自适应高度，不再分配弹窗剩余高度；外层宽高仍按接口。读取 mp3 改为直接尝试，不再检查或发起媒体/存储权限申请，也不再处理相关权限回调。清单保留声明以复用此前已有授权；系统拒绝、文件缺失或内容不可用时直接继续一键/H5，不弹系统授权或设置引导。212 项单元测试及 Debug/Release 构建通过，20 轮有/无既有授权的模拟启动均未发起权限申请；独立审查无重要问题。当前 adb 无设备，模拟文件读取成功不能证明真机无权限跨应用可读，需重新出包安装后复验。

同日固定尺寸确认：标题前与关闭图标均改为 16dp × 16dp，关闭点击范围保留 48dp × 42dp；取消和登录按钮固定为 30dp 高、14sp 单行文字，不再按最小高度随换行扩展。两按钮仍等宽自适应，中间间隔 20dp。

2026-12-01 布局调整：按钮固定到底部并保留原内间距。中间图标和账号区域改为占满剩余高度，其内容整体垂直居中；空间不足时等比压缩图标和箭头，不缩小账号文字，恢复空间后恢复原图标尺寸上限。长账号或较小高度使文字本身放不下时，仅正文滚动，标题栏与按钮保持固定。弹窗总尺寸继续使用验证响应中的 `data.width` / `data.height`。若连固定栏及一行正文视口也放不下，或扣除间距后每个按钮不足 30dp 宽，则直接继续后续登录，不显示无法操作的弹窗。

2026-12-03 尺寸单位修正：验证接口 `data.width` / `data.height` 为 JSON 数值时按完整窗口的百分比计算，`50` 表示 50%；带 `%` 的字符串也按百分比计算，无单位的数字字符串按 dp 计算。旧版将整数 `80`、`50` 误当成 80dp、50dp，尺寸过小时会直接进入后续登录流程。需要重新构建并安装 APK 才能看到本次修正。

本次布局验证：227 项单元测试全部通过，Debug/Release 构建成功。覆盖底部位置与间距、剩余高度分配、整体居中、图标压缩及恢复、长账号滚动、极小配置回退，以及原有授权登录流程。独立代码审查通过；当前无 adb 设备，真机视觉效果需重新出包安装后复验。

2026-12-03 间距调整：按钮下边缘距面板底边固定 12dp，按钮上边缘距浅灰账号区域下边缘固定 12dp。按钮上方留白移至正文滚动区域之外，长内容滚动时仍保留 12dp；最小可显示高度也计入这两处固定间距。

2026-12-04 游戏盒授权弹窗当前规则：整体宽高读取**初始化接口** `data.gamebox.width`、`data.gamebox.height`，两者均为 1～100 的 JSON 整数，分别按当前完整窗口宽高的百分比计算。例如 `80`、`60` 对应 80% × 60%；验证接口响应中的 `data.width` / `data.height` 不再参与尺寸计算。标题栏、两段说明文字和底部按钮保持固定，图标账号卡片占用剩余高度；内容在卡片内垂直居中，空间不足时保持图标大小并裁切溢出。此规则取代上方 2026-12-01 至 2026-12-03 的验证响应尺寸及滚动、缩图记录。真机需要重新构建并安装包含本次修改的 APK。

Android SDK 使用 `setAuthSDKInfo(scheme_secret)` 设置完整方案密钥，再调用 `getLoginToken(activity, timeout)` 唤起授权页。H5 `requestPhoneLogin` 无需传入 SDK 密钥等认证配置。

#### 2026-10-28 一键登录交互与 Bridge 唤起边界调整

- 正常弹窗的登录按钮字号由 18dp 调整为 16dp，较矮弹窗对应缩小；头部沿用此前增加 15% 后的高度。
- 点击复选框或“我已阅读并同意”等普通说明文字，均切换勾选状态；协议链接仍只打开详情，不改变勾选。
- `requestPhoneLogin` 只负责展示授权弹窗。SDK 返回 `600001` 后立即回复 `{code:0,msg:"唤起成功",data:true}`，JS 回调执行完成后关闭 `web_login`。展示前失败返回 `3001`，关闭功能返回 `3003`。
- 展示后的取消、切换方式及认证/兑换结果不再回调原请求；取消或失败创建新的 H5 登录窗口，兑换成功保存业务 Token 并进入游戏。SDK 单例由进程级会话保护，重复唤起不得覆盖既有监听器。
- 独立需求及 iOS 参考以 [阿里云一键登录独立需求](阿里云一键登录独立需求_aliyun-onekey-login.md) 为准。源码调整后须重新生成母包、渠道包，在手机安装后验证真实运营商取号及兑换。

本轮最终验证：80 项单元测试通过；66 项设备用例中 62 项通过、4 项按配置跳过；`assembleRelease`（含关键 Lint）通过。设备测试含真实 WebView 回调先送达后关闭、展示前失败、取消先于回调交付、后续认证成功不重复回调，以及真实 SDK Activity 中触摸说明文字与协议链接。SDK 页面使用离线假号码，未执行手机运营商取号及真实业务兑换。日志：`android/build/onekey-ui-verification/phone-launch-final-recheck.log`。

中间一轮全量曾出现 `MainActivityGameRoleTest.successfulGameLoadsClearAllGamesIncludingReloadAndChangeGameUrl` 的 JS 执行超时，以及 `UpdateDialogTest.multilineTitleIsFullyMeasuredAndRemainsScrollable` 的长标题裁切断言失败；期间更新弹窗源码有其它变更。按当前源码重新完整构建和回归后，两项均通过，最终报告无失败。

#### 2026-10-28 手机授权弹窗样式修复

授权页现使用居中弹窗，宽高分别按 `ui.dialog_width_percent` 和 `ui.dialog_height_percent` 计算；背景为 `#eeeeee`、14dp 圆角，窗口遮罩为黑色 45%。品牌头部直接使用随包 `onekey_brand_header.png`，以 `#c52d28` 为背景、宽度铺满并等比缩放，头部与外层同为 14dp 圆角；关闭图标为 16×16dp，按钮为 36×36dp，四周各有 10dp 内边距，按钮距头部右边和上边各 2dp。协议复选框为 18×18dp 圆形；协议文字起点距复选框左缘至少 28dp，多行共用同一左边界，复选框相对整块文字垂直居中。忽略 `ui.title`；橙色登录按钮使用 `ui.login_text`、白字；协议详情页标题栏为 `#c52d28`。

阿里云 2.14.24 隐藏导航后，内容区仍保留顶部 50dp；手机号、运营商说明、登录按钮与切换方式的偏移已据此换算。协议从底部定位，保留多行空间；较矮弹窗使用紧凑字号与间距。SDK 的自行取消模式通过 UI 事件处理返回键和切换登录，终态清理 Token/UI 监听器及自定义头部，避免重复回调和持有旧 Activity。

`OnekeyAuthUiTest` 直接在 SDK 真实 `LoginAuthActivity` 中注入离线假号码，验证默认高度及 50% 高度下内容完整显示、协议导航、关闭和系统返回键。该用例不调用取 Token 或业务登录；截图仅证明授权页布局，不代替手机 SIM 卡和蜂窝网络认证验收。源码修复后必须重新生成母包及渠道包，已有 APK 不会自动更新。

最终验证：68 项单元测试通过，50 项设备测试中 46 项通过、4 项按配置跳过，Release 编译及关键 Lint 检查成功。本轮只编译未签名模板 APK，未重新生成正式签名母包或渠道包。

#### 2026-10-27 初始化配置核对

使用 `Gameid: 92`、`Gameversion: 1.0.1`，其余设备与账号 Header 为空，POST 初始化接口返回 `code=0`。线上联调测试与天尊传奇保存的出包配置已使用该 ID 和版本；通用工程仍由出包参数设置游戏 ID/版本。历史 `1.0.0` APK 的身份信息不会自动更新。

| 接口字段 | 当前返回值 | 客户端处理 |
| --- | --- | --- |
| `open` | `1` | 开启一键登录 |
| `scheme_secret` | 已配置（不记录原文） | 传入 `setAuthSDKInfo` |
| `exchange_url` | `https://box.74meng.com/h5_app/login_by_onekey` | POST `auth_token` 兑换业务登录 Token |
| `screen_code` | `1` | 横屏授权弹窗 |
| `launch_total_timeout_ms` | `5000` | 传入 `getLoginToken` |
| `launch_attempt_timeout_ms` | `2000` | 尚未解析和实现 |
| `launch_max_attempts` | `2` | 尚未解析和实现 |
| `launch_retry_interval_ms` | `500` | 尚未解析和实现 |
| `app_protocols` | 用户协议、隐私政策各一条 | 分别设置 SDK 两条自定义协议，保留返回的名称和 URL；当前 `sid=9&gid=92`，`type` 分别为 `1`、`2` |
| `ui.title` | 手机快捷登录 | SDK 导航标题 |
| `ui.login_text` | 手机号一键登录 | SDK 登录按钮文案 |
| `ui.other_login_text` | 使用其他方式登录 | SDK 切换登录方式文案 |
| `ui.primary_color` | `#CC0000` | SDK 登录按钮文字颜色 |
| `ui.dialog_width_percent` | `60` | 按横屏可用视口计算宽度 |
| `ui.dialog_height_percent` | `75` | 按横屏可用视口计算高度 |

2026-10-21 的接口核对仅覆盖接口返回、配置解析和 SDK 参数传递；2026-11-02 用户已确认完成 Android 真机测试，当前进度见第 1 节。客户端当前未实现上述三个重试相关参数，不能声称接口的一键登录设置全部生效。

SDK 必须同时打入随包 `SDK/` 目录中的 `auth_number_product-2.14.24-log-online-standard-cuum-release.aar`、`main-2.2.3-release.aar` 和 `logger-2.2.2-release.aar`。缺少后两者会因运行时类不可用导致 helper 初始化失败，编译通过不能证明依赖完整。按随包 Demo 显式注册 `LoginAuthActivity`、`PrivacyDialogActivity` 和 `AuthWebVeiwActivity`；内部 Activity 不导出，前两者使用 SDK 弹窗主题与 `screenOrientation=behind`。

2026-10-21 修复上述依赖和 Activity 缺失：设备回归已验证依赖类可加载及三个 Activity 已注册。使用游戏 ID 92 线上初始化配置在本机 Debug 包中执行 SDK 环境检查，SDK 可初始化并返回 `600017`（AppID Secret 解析失败），不代表正式包的一键登录已验收。需确认初始化 `scheme_secret` 是阿里云 Android 号码认证方案提供的完整 SDK 密钥（不是 AccessKey Secret），并核对正式包与方案绑定的包名、签名。模拟器不能替代有真实 SIM 和运营商网络的手机验收。

只读线上环境检查需显式运行以下命令；仅初始化与检查，不拉起授权页、不取得手机号或 Token、不调用登录兑换，输出只保留阶段与 SDK 结果码：

```powershell
.\gradlew.bat connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.qishimeng.game.auth.AliyunEnvironmentTest' '-Pandroid.testInstrumentationRunnerArguments.onekeyLiveEnv=true'
```

默认设备测试仅执行依赖和 Activity 注册检查，线上环境检查默认跳过。

### 启动联网提示与设备码

启动前检查是否有具备互联网能力的网络连接。无连接时提示开启 WLAN 或移动数据，提供“网络设置”“重试”“退出”；存在连接但初始化请求因断网、超时或系统联网限制失败时，提示检查网络和本应用联网设置，提供“应用联网设置”“重试”“退出”。从设置返回后重新检查并继续初始化，同一次初始化不会并发重复发送请求。

清单已声明 `INTERNET` 和 `ACCESS_NETWORK_STATE`。Android 将这两项作为普通权限授予，不存在通用的运行时“允许联网”授权框；厂商系统的应用联网限制须由用户在系统设置中开启，客户端不能代替用户自动放行。网络连接状态也不能直接判定某个应用是否被厂商限制，最终以请求结果为准。

设备码链路为：隐私同意 → OAID（当前未接入厂商 OAID 实现，默认不可用）→ `ANDROID_ID` → 随机 DIY 回退。OAID/`ANDROID_ID` 读取失败不会阻断回退；前两者 MD5 大写，DIY MD5 小写，均为 32 位。首次取得后加密保存并在后续启动复用，已有 DIY 码不会被新出现的系统标识覆盖。

`agreePrivacyPolicy` 成功回调前完成设备码生成和保存；同意后 `getGameInfo.data.deviceCode` 与原生请求 Header `Devicecode` 使用同一个值。未同意或撤回同意时，H5 返回值与请求 Header 均为空，不读取或生成设备码。H5 如缓存了同意前的 `getGameInfo` 结果，应在同意成功后重新获取。

设备回归覆盖：离线提示、设置返回与重试、连接存在但请求失败的设置入口；真实 WebView 同意前后回调、加密保存及重建提供器后的复用、HTTP 请求 Header、撤回后的空值。

### APP 激活上报（2026-12-01）

初始化成功后，在隐私完成、开始更新检查的共同入口异步请求 `GET https://box.74meng.com/h5_app/activate`。首次点击同意、初始化 `privacyAuto=false` 自动同意、以前已同意后的再次启动均上报一次。同次启动的重复回调不重复上报，退出登录也不会重报；下次启动重新上报，不保存跨启动的“已上报”标记。去重限于当前 Activity 的启动流程；系统重建 Activity 并重新初始化时会重新上报，恢复同一 Activity 不重报。

请求复用八项常规 Header，不带查询参数或请求体；设备码仅在隐私同意后准备，Token 使用请求时的本地值，数据准备后若已撤回隐私同意则取消上报。底层 GET 支持 HTTP/HTTPS，默认地址为 HTTPS，不自动降级、不跟随重定向。上报在独立线程执行，接口慢、网络失败或返回异常均不拖住更新/登录，也不弹错误窗口或自动重试。

调试日志标签为 `QSMActivation`：`request_completed:http=<状态码>` 仅表示 HTTP 2xx 完成；`request_failed:<异常类型>` 表示请求失败。不打印设备码、Token、完整 Header、响应内容或异常消息。

自动化回归包括隐私三个入口、未同意拦截、重复回调去重、新 Activity 启动再次上报、失败/慢请求继续登录，以及 GET 的八项 Header、HTTP/HTTPS 请求构造与本地真实 HTTP 空请求体/204 响应。真机需重新出包安装后核对服务端：首次同意前无上报、同意后一次；关闭隐私弹窗配置后启动一次；已有同意状态再次启动一次。Activity 测试不等于真机进程冷启动验收。

本轮验证：225 项 Android 单元测试全部通过（包含 13 项激活专项），Debug、Release 及设备测试 APK 构建成功；两个补充回归在修复前分别复现自动重定向和准备 Header 期间撤回同意的问题，修复后通过。独立静态审查与 `git diff --check` 通过。当前无 adb 连接设备，设备测试 APK 仅编译，未执行真机验收；正式游戏仍需重新出包安装。

### H5 页面实例生命周期

- 登录成功打开 `web_game` 后销毁 `web_login`，各登录方式共用同一切换入口。页面关闭沿用约 200ms 淡出，结束后移除视图并调用 `WebView.destroy()`。
- 页面从容器关闭时，其 Bridge 立即失效；派发请求前同时校验实例仍存在且 WebView 对象身份相同，拒绝旧文档在淡出期间或排队后操作新会话。
- `logout` 清除持久化登录凭证，销毁游戏、福利大厅和运营弹窗等当前会话页面并隐藏悬浮球，然后按初始化配置从一键登录步骤重新开始：开启则尝试阿里云授权，未开启、配置不足、取消或认证/兑换失败则创建新的 H5 登录页；不复用旧登录文档，不再用旧 Token 自动登录，也不重跑初始化/更新检查。重新登录成功保存新 Token 并创建新的游戏 WebView；通用本地存储与隐私同意状态保留。
- 打开福利大厅只创建或置顶 `web_welfare`，保留游戏实例与当前文档。大厅调用 `changeGameUrl` 在原游戏 WebView 中加载新地址并置顶，保留大厅在后方；此时恢复运行时悬浮球状态。导航会替换游戏文档，但不销毁或重建 WebView。
- `MainActivityFloatingBallTest` 覆盖登录页移除、退出后登录与游戏实例更新、大厅反复打开时实例复用、换地址后的游戏对象身份及悬浮球恢复；使用真实 MainActivity、WebView 与本地 HTTP 页面。
- 2026-10-23 验证：新增两项生命周期回归在修复前均失败；旧游戏退出回调继续打开游戏、覆盖 Token 的回归也在修复前失败。修复后 66 项单元测试通过，Android 15 模拟器全量设备测试 43 项中 39 项通过、4 项按配置跳过（两个跨进程专项及两项线上环境专项），无失败，Debug 构建通过。独立只读审查发现的旧 Bridge 时序问题已修正并复核通过。本次没有重新生成或覆盖安装天尊传奇正式包。

### 原生版本更新验证（2026-10-28）

- 在 `android` 下执行 `./gradlew.bat testDebugUnitTest assembleDebug assembleRelease`，80 项单元测试通过，Debug 和 Release 构建成功。Release 为模板未签名包，不替代 GUI 生产签名出包。
- Android 15 模拟器更新专项 12 项全部通过：窗口宽度/固定高度/自适应高度、空文案、长描述和多行标题、45% 遮罩、强制返回拦截、进度与安装按钮、安装 URI 可读、授权返回/拒绝、隐私先于更新、关闭后登录、关闭更新配置，以及真实本地 HTTP APK 下载后自动与再次请求安装。独立测试包名为 `com.qishimeng.updateverification`。

2026-11-05 更新弹窗尺寸契约调整：纯数字为 dp、带 `%` 才是完整窗口百分比、`height="auto"` 按内容自适应，并取消旧版 0.7 整体缩放。版本与更新时间、关闭按钮和主按钮样式同步调整。上述 2026-10-28 模拟器验收记录仅适用于旧版；本次变更须重新出包并在设备上复验。

2026-11-05 后续调整：线上游戏 ID 29 与 92 的初始化响应均返回空 `updateInfo.version`，因此此前版本栏被隐藏。客户端现于有更新时间但无目标版本时显示“最新版本：未提供”；服务端填写 `version` 后显示准确值。标题栏缩短约 20% 并允许头图拉伸；主按钮增加 10px、底部留白减半、关闭按钮扩大一倍且改纯黑。对应 Robolectric 布局测试已加入，真机视觉仍需复验。

2026-11-05 关闭按钮再次微调：在上述翻倍尺寸基础上，宽高各缩小 20%，背景仍为纯黑；最小尺寸约 35dp × 35dp。本次调整同样需重新出包后复验。
- 同时核对当前源码的全量 `connectedDebugAndroidTest` 报告：66 项中 62 项通过、4 项按配置跳过，0 失败、0 错误；12 项更新专项全部包含在全量报告内。跳过项为现有跨进程与线上环境专项。
- 独立代码审查发现的长标题裁切已先用 9 行标题复现，再修复并通过设备回归。头部在长标题时扩展同色背景，上传 PNG 始终按原始比例保留；资源 SHA-256 与用户原图一致。
- 已保存并逐张核对界面截图：[更新提示](images/update-offer.png)、[下载进度](images/update-progress.png)、[下载完成与立即安装](images/update-ready.png)。截图底层为黑色测试 Activity；遮罩透明度另由窗口属性断言验证。
- 实施阶段的安装测试验证 FileProvider 文件可读及实际安装 Intent 的发出，拦截最终安装调用，未自动点击系统确认；Android 8+ 安装授权分支通过注入授权结果验证。2026-11-02 用户已确认完成 Android 真机测试。生产签名渠道包的设置页返回、安装确认、覆盖升级及外部浏览器行为保留为后续复验项目；Android 8/10/13/15 的具体覆盖按实际设备记录填写。
- 使用本次功能须先通过 GUI 重新构建母包，再运行渠道分包脚本。仅重新分包旧母包不会更新原生代码。`url` 应由服务端指向相应渠道 APK，确保更新后渠道保持一致。

## 4. 渠道分包与验签

在 GUI 产出的签名 APK 上运行：

```powershell
py -3 tools/channel_apk.py .\base.apk .\channel.apk "1-25-6#10028"
```

母包和渠道包都应运行 Android SDK Build Tools 中的 `apksigner verify --verbose --print-certs`，确认签名有效且证书指纹一致。`ChannelCodeReader` 可从 Signing Block 读取完整 UTF-8 渠道码，异常返回空字符串；已通过 `MainActivity.gameInfo()` 接入 `GameInfo`、`getGameInfo.data.packageCode` 和服务器请求 Header `Packagecode`。2026-11-02 用户已确认 Android 真机测试完成；具体母包、渠道包及验签输出应随测试记录保存。

## 5. Android/H5 联调清单

当前进度：Android 真机测试已完成（2026-11-02 用户确认）。以下保留为后续版本复验清单，具体设备、场景及结果按实际测试记录填写。

- 初始化：确认 `POST https://box.74meng.com/h5_app/init` 的请求体、八项 Header（含 `Notchscreen`、`Screenmode`）和真实响应字段/错误处理；在刘海或挖孔真机核对游戏 WebView 覆盖完整屏幕、`Notchscreen: 1` 与 `getGameInfo.data.notchScreen === 1`，并由 H5 避让顶部重要内容；分别在横竖屏核对 `Screenmode` 与 `getGameInfo.data.screenMode` 一致。
- 登录：核对 Token 登录成功覆盖、任意非 0 清理和重启跳过；核对阿里云 `exchange_url` 的请求体字段、回包 token 和本机安全存储。
- 隐私：首次同意、拒绝、撤回后重启；未同意前确认 `Devicecode`、`Accountoken` 均为空。
- WebView/Bridge：在实际 WebView 验证 `QSMH5APP` 调用形式、回调时机、页面销毁竞态、隐私同意/拒绝、登录通知、角色读写、URL 切换，以及 `changeScreenmode` 横竖屏切换、同方向幂等成功和非法参数错误响应。
- 心跳/窗口：验证服务端返回结构、间隔单位、多弹窗和实例清理、`web_game`/`web_welfare` 与悬浮球状态协调。
- 更新：覆盖 `open=0`、正常强制/非强制更新、百分比尺寸、自适应高度、外部浏览器/内部下载两种模式、未知来源安装授权、成功唤起安装器后退出、安装完成/取消后从桌面重新启动，以及字段错误、网络失败和下载失败；异常必须放行登录，拒绝安装授权时保留手动安装入口。
- 出包：至少用两份游戏配置分别构建，检查包名、桌面名、游戏常量、图标、闪图选择、签名证书和 APK 安装。
- 设备矩阵：Android 8、10、13、15 的 WebView、窗口/屏幕方向、系统安装器和返回键行为均需记录设备型号、API 与 WebView 版本。

本次真机测试完成状态依据用户确认更新；自动化测试数量、桌面 GUI 验收、APK 验签及完整设备矩阵分别按对应证据记录。后续变更需复验，代码与文档审查问题按审查报告继续跟踪。
