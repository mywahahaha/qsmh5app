# 游戏盒授权登录实施计划

> 执行方式：使用 executing-plans，在本会话直接实施；先写失败测试，再实现并验证。交付为可审查的工作区改动，不自动提交、合并或发布。

**目标：** 在本地 Token 自动登录失败后、阿里云之前增加游戏盒授权；任一步异常均接续原登录流程。

**架构：** 配置容错解析、公共音频 Token 读取、HTTP 验证和原生授权弹窗分别实现；MainActivity 协调权限与生命周期。确认前只保留内存待授权数据，确认后复用加密 Token 存储和游戏页入口。

**技术栈：** Kotlin、Android MediaStore、Gson、HttpURLConnection、Glide、JUnit、Robolectric。

**设计：** [游戏盒授权登录设计](../specs/游戏盒授权登录设计_gamebox-login-design.md)。

## 全局约束

- 仅改安卓与共用文档；文档及提交说明使用中文。
- 保留现有出包配置修改，不修改 iOS。
- 用户确认“可读取则授权、不可读取则回退”；不索取全文件管理权限。
- 本地登录成功时不扫描文件、不申请媒体权限。

## 审查重点

- 畸形 gamebox 配置不能导致初始化失败。
- 第一个匹配文件命中后不再继续其他账号，包括读取或验证失败。
- HTTP 非 2xx、缺少 code、空 Token 都不能展示成功授权。
- 取消、重复点击、旧会话响应均不得保存 Token 或重复回退。
- Android 分区存储限制与横竖屏小窗口不能阻断登录流程。

## 任务一：配置、读取和接口验证

文件：`InitConfig.kt`、`InitConfigParser.kt`、`ApiClient.kt`；新增 `auth/GameboxLoginService.kt`、`auth/GameboxTokenSource.kt`、`auth/GameboxAuthorization.kt` 及对应测试。

接口：`GameboxConfig(apiUrl, apps)`；`GameboxTokenSource.readFirst(apps): String?`；`GameboxLoginService.prepare(config, gameInfo, privacyAgreed): GameboxAuthorization?`。

- [x] 写配置容错、目录顺序与边界、文件内容、请求与响应校验测试；运行并确认功能尚未实现的失败。
- [x] 实现隔离解析、首个文件读取和只返回内存待授权数据的验证服务。
- [x] 运行新测试；要求全部通过，确认未修改本地 Token。

## 任务二：授权弹窗与登录接续

文件：新增 `auth/GameboxAuthDialog.kt`、`auth/GameboxLoginSession.kt` 及测试；修改 `MainActivity.kt`、`AndroidManifest.xml`。

接口：待授权数据来自任务一；会话统一处理确认、回退和失效；弹窗接受确认/取消回调并按服务端尺寸布局。

- [x] 写确认后保存响应 Token、取消不保存且只回退一次、会话失效及弹窗尺寸/操作测试；先运行确认失败。
- [x] 实现原生弹窗和会话；申请对应媒体权限；接入本地登录失败分支，退出仍沿用原认证入口。
- [x] 运行上述测试；要求通过，并覆盖弹窗销毁及横竖屏适配。

## 任务三：文档、整体验证与审查

文件：初始化字段说明、安卓联调指南及本计划。

- [x] 同步配置、请求响应、权限与写入方平台限制。
- [x] 执行 `gradlew.bat testDebugUnitTest assembleDebug assembleRelease lintDebug`；测试及构建通过，全量 Lint 的既有错误记录如下。
- [x] 独立审查全部改动并处理实际缺陷；未修改 iOS，保留用户已有的出包配置修改。
- [x] 记录设备验证情况：当前 adb 没有连接设备，跨应用真实文件读取需后续真机联调。

## 验证记录（2026-11-25）

- `testDebugUnitTest assembleDebug assembleRelease` 最终成功，201 项测试，0 失败、0 错误。Release 为未签名模板包，不是渠道生产签名包。
- 独立审查发现“写入内存后立即读回不能确认磁盘写入”的问题；先加入并复现回归，再增加 `AccountTokenStore.saveToken` 同步保存入口。游戏盒确认使用 `commit()` 检查磁盘写入结果，失败回退；其他既有写入保持原有异步方式。复核后无残留重要问题。
- `lintDebug` 报告两项既有错误：`NotchScreenDetector.kt:21` 的 `NewApi` 与 `StartupSplashView.kt:10` 的 `AppCompatCustomView`。两个文件均与分支起点一致，本次未新增 Lint Error；Release 必要 Lint 检查通过。
- 工具链仍有 AGP 8.6.1 与 compileSdk 36 支持范围、SDK XML 版本等既有警告。
- 当前没有 adb 设备，未验证真实产品的文件写入、系统权限交互、线上 Token 兑换和弹窗视觉效果；这些需安装新母包/渠道包后联合真机验收。

## 真机响应修正与复验（2026-11-25）

- 用户确认服务器已收到文件 Token，最新成功响应为数值 `code=0`，来源图标实际使用 `app_icon`。旧代码要求 `gamebox_icon`，导致响应校验失败而不显示弹窗。
- 按用户最终要求只读取 `app_icon`，不兼容旧字段；`mobile` 不做必填校验，缺失、null、空白或非文本不阻断授权，只在非空文本时显示 ` (手机号)`。
- 新增复现测试并先观察到断言失败，再修复。补齐“权限允许 → 公共目录读取 → POST → 显示授权”的主流程回归，以及手机号括号显示和敏感值不进入诊断日志的检查。
- 增加 `QSMGamebox` 阶段日志，仅包含固定状态、系统版本、权限名和异常类型，不输出 Token、完整响应或异常消息。
- 最终 `testDebugUnitTest assembleDebug assembleRelease` 成功：208 项测试，0 失败、0 错误；独立只读审查未发现重要缺陷。旧的全量 Lint 限制仍见上节，当前未连接设备，新的母包/渠道包需重新安装后复验弹窗。

## 界面与冷启动稳定性调整（2026-11-26）

- [x] 使用用户提供的人像 PNG 替换标题图标，保持图片比例；确认问句单独成行；两个应用图标宽高缩小 10%，按钮基准高度缩小 10%，收紧账号文本及周围间距。
- [x] 排查已授权后的冷启动、重复权限回调与旧会话响应；先通过回归复现确认的问题，再修复，不改变本地 Token 优先级，不增加盲目重试。
- [x] 回归覆盖本地 Token 失败后弹窗、已有权限重启、取消后重建及重复回调；细化不含 Token 的回退诊断。
- [x] 执行完整安卓单测与 Debug/Release 构建，独立审查本次调整；当前没有 adb 设备，无法确认真机偶发根因。

本轮复现：连续两次权限成功回调会提交两次 POST；首个验证成功、第二个失败时，后者会关闭首个授权窗口并进入一键/H5。已在后台任务入队之前增加会话级单次验证守卫，重复回调仅记录 `skipped_duplicate_verification`，不再提交验证。不同会话旧响应的身份和生命周期校验保留。

验证：212 项单测通过，Debug/Release 构建与 Release 必要 Lint 检查成功；重复权限回调回归先失败后通过，20 轮已有权限的新 Activity 启动均能显示授权，取消后新 Activity 仍可授权，横竖屏和小窗口可滚动到完整操作按钮。独立审查未发现重要问题。这里的 20 轮是模拟执行器与新 Activity 回归，不能视为真实进程冷启动或手机偶发根因已确认。

同日紧凑样式复调：关闭按钮换为用户原始 32×32 PNG（源文件与资源 SHA-256 相同），左右标题栏图标统一缩小 15%并垂直居中，保留关闭点击区域；说明和账号区域的显式上下留白减半，按钮文字 19sp→18sp，按钮高度在上轮基础上再减少 10%。未新增低影响样式测试，调整既有按钮可操作性尺寸边界并复用取消、横竖屏及滚动可达性回归。`testDebugUnitTest assembleDebug assembleRelease` 成功，仍为 212 项测试、0 失败、0 错误。

## 中间区域自适应与直接试读（2026-11-26 最终要求）

- [x] 图标账号卡片初始及重排均改为 `wrap_content`，取消卡片 `weight=1` 及卡片/正文额外最小高度；同宽不同窗高时卡片保持内容高度，外层宽高仍按接口。
- [x] 移除游戏盒媒体/存储权限检查、申请、回调与请求码，直接尝试文件读取；无法读取或系统拒绝时回退，不弹系统申请或设置引导。
- [x] 保留清单声明复用此前已有授权，不新增授权、不绕过系统读取限制，隐私门槛及每会话一次验证保持。
- [x] 调整回归先观察原行为失败，再验证无权限时也尝试读取且无系统申请；覆盖 20 轮有/无既有授权的新 Activity、文件缺失回退、取消后重建、重复入口和自适应高度。

最终 `testDebugUnitTest assembleDebug assembleRelease` 成功：212 项测试，0 失败、0 错误；独立只读审查无重要缺陷。Robolectric 文件访问不代表真机无权限跨应用访问一定可用，当前 adb 无设备，读取可用性及视觉仍需重新出包真机复验。
