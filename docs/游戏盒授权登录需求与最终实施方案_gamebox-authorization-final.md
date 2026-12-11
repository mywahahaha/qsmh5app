# 游戏盒授权登录需求与最终实施方案

更新日期：2026-12-11。适用范围：当前 Android 游戏客户端。

本文根据已确认需求及当前代码整理，只记录最终生效规则，分为 Token 获取与授权登录、UI 布局两部分。示例 Token 均为占位值。

## 一、Token 获取与授权登录

### 1.1 目标与登录顺序

另一款安卓产品在用户登录成功后，将 Token 写入公共闹钟目录下的指定 `.mp3` 文件。游戏启动时，在隐私流程完成、本地 Token 自动登录未成功的情况下，尝试读取该文件并请求验证；验证成功后展示授权弹窗，由用户决定是否使用该账号登录。

完整启动位置为：

```text
初始化成功 → 隐私流程完成 → 现有更新流程 → 本地 Token 自动登录
                                               ├─ 成功：进入游戏
                                               └─ 无 Token / 登录失败：尝试游戏盒授权
                                                    ├─ 验证通过：展示授权弹窗
                                                    │    ├─ 用户确认且保存成功：进入游戏
                                                    │    └─ 取消 / 关闭 / 返回 / 保存失败：后续登录
                                                    └─ 配置、文件、接口或展示异常：后续登录

后续登录：按初始化配置尝试阿里云一键登录；未开启、取消或失败后进入 H5 登录。
```

- 本地 Token 登录成功时，不扫描游戏盒文件，不请求游戏盒验证接口。
- 隐私已同意包括用户主动同意，以及初始化 `privacyAuto=false` 时沿用现有逻辑自动标记同意。
- 隐私同意不等于系统媒体/存储权限已授予；本功能不借此申请系统权限。
- 用户退出游戏账号后，沿用现有阿里云/H5 登录入口，不立即重新展示同一游戏盒账号。重新启动时，仍按上述启动顺序判断。

### 1.2 初始化配置与开启条件

配置位于初始化响应的 `data.gamebox`：

```json
{
  "gamebox": {
    "api": "https://box.74meng.com/h5_app/check_gamebox_token",
    "width": 80,
    "height": 60,
    "android": {
      "open": 1,
      "app": [
        "7b932b7ac5d00b440387f88d6d54164c",
        "ba03aa6c03dcda30c9667718ce458094"
      ]
    }
  }
}
```

| 字段 | 最终规则 |
| --- | --- |
| `gamebox.android.open` | 仅数值 `1` 开启；`0`、缺失、类型错误等均跳过 |
| `gamebox.android.app` | 必须为非空字符串数组，元素为文件名主体，不包含 `.mp3` 扩展名；保持数组顺序，重复名称去重 |
| `gamebox.api` | 必须为有效 HTTP/HTTPS 地址；从初始化读取，不在游戏盒登录服务中写死地址 |
| `gamebox.width`、`gamebox.height` | 必填 JSON 整数，范围 1～100，分别表示完整窗口宽度和高度的百分比 |

文件名主体不能是空白、`.`、`..`，不能含首尾空白、路径分隔符、冒号或控制字符，长度上限为 255 个字符。数组中存在非法元素时关闭整个游戏盒分支，不擅自过滤后更换候选账号。

配置缺失或异常只跳过游戏盒授权，不使成功的初始化变为失败。当前 Android 实现不读取 `gamebox.ios`。

### 1.3 文件位置、顺序与内容

标准路径：内部存储公共目录 `Alarms/qsm/<app>.mp3`。兼容历史示例的 `Allarms/qsm/<app>.mp3` 拼写。

例如：

```text
内部存储/Alarms/qsm/7b932b7ac5d00b440387f88d6d54164c.mp3
```

按照 `android.app` 数组顺序查找，对每个名称先查 `Alarms/qsm/`，再查 `Allarms/qsm/`。文件不存在或对系统不可见时继续下一个候选；一旦命中并开始读取某个文件，就停止寻找其他账号。已命中文件读取失败、内容无效或其 Token 验证失败时，直接进入后续登录，不再尝试数组中的其他账号。

文件虽然使用 `.mp3` 扩展名，但按 UTF-8 文本读取，不播放或解码音频。处理规则：

1. 文件最大为 16 KiB，超过上限回退。
2. 按严格 UTF-8 解码，解码失败回退。
3. 去除开头的 BOM 和首尾空白。
4. 清理后不能为空，不能残留控制字符。
5. 清理后的完整文本作为验证请求的 `token`。

客户端只读取文件，不修改或删除另一产品生成的文件。

### 1.4 安卓权限与读取实现

**最终要求：直接尝试读取，不检查或主动申请媒体/存储权限，不显示“允许访问设备和媒体”弹窗。**

- Android 10 及以上先通过 `MediaStore.Audio`，按目录、文件名和 `IS_PENDING=0` 精确查询已发布文件。
- MediaStore 未查到或查询失败时，再尝试系统允许的直接文件路径读取。
- 已命中 MediaStore URI 但打开失败时，终止本次文件选择并回退，不继续寻找其他账号。
- Android 10 以下直接尝试公共目录文件读取。
- 保留清单中的既有存储/音频读取权限声明，以复用用户此前已授予的权限；声明本身不会发起运行时权限申请。
- 不引导用户打开设置，不申请全文件管理权限。读取失败直接回退。

其他产品的具体写入方式尚未确认。分区存储、媒体索引和设备系统策略均会影响跨应用读取；把文本命名为 `.mp3` 不能保证可读。当前约定是“可读取则继续授权，不可读取则回退”。

### 1.5 Token 验证请求与 Header

向 `gamebox.api` 发起 **POST JSON** 请求，支持 HTTP/HTTPS：

```http
POST /h5_app/check_gamebox_token
Content-Type: application/json; charset=utf-8
```

```json
{"token":"file_token_example"}
```

复用项目常规 API Header，八项均发送，无值按既有规则发送空字符串：

| Header | 内容 |
| --- | --- |
| `Gameid` | 构建配置中的游戏 ID |
| `Devicecode` | 隐私同意后取得的设备码 |
| `Packagecode` | 当前安装包的渠道码 |
| `Devicetype` | `android` |
| `Accountoken` | 请求准备时本地账号存储中的 Token；字段拼写保持 `Accountoken` |
| `Gameversion` | 构建配置中的游戏版本 |
| `Notchscreen` | 有刘海/挖孔为 `1`，否则为 `0` |
| `Screenmode` | 当前方向：`horizontal` 或 `vertical` |

文件里的 Token 放在 JSON 请求体中，不替换 Header 中的 `Accountoken`。连接超时与读取超时分别为 15 秒；当前游戏盒业务层不主动重试验证接口。

### 1.6 验证响应与字段校验

只有 HTTP 2xx、响应明确包含数值 `code=0`，且 `data` 为有效对象时，才准备授权弹窗。不兼容 `state=1`，也不将缺失 `code` 或字符串 `"0"` 当作成功。

最终响应示例：

```json
{
  "code": 0,
  "msg": "success",
  "data": {
    "app_icon": "https://example.com/gamebox.png",
    "game_icon": "https://example.com/game.png",
    "app_name": "骑士盟游戏盒",
    "username": "ceshi09022",
    "mobile": "",
    "cancelLoginText": "其它方式登录",
    "confirmLoginText": "授权登录",
    "token": "verified_token_example"
  }
}
```

| 字段 | 最终规则 |
| --- | --- |
| `app_icon` | 必填 HTTP/HTTPS 图片地址；只使用此字段，不兼容 `gamebox_icon` |
| `game_icon` | 必填 HTTP/HTTPS 图片地址 |
| `app_name`、`username` | 必填非空字符串，清理首尾空白 |
| `mobile` | 不做必填校验；缺失、`null`、空白或非字符串均按无手机号处理 |
| `cancelLoginText`、`confirmLoginText` | 必填非空字符串，作为两个按钮的文字 |
| `token` | 必填非空字符串，用户确认后保存的业务登录 Token |
| `msg` | 不参与授权成功判断，不作为弹窗展示的必填字段 |

图片地址格式无效会使响应校验失败；地址合法但图片下载失败时显示占位图，不阻断授权。

### 1.7 暂存、确认、保存与异常处理

验证通过后，将完整 `data` 的副本与解析结果暂存在当前授权会话的内存中。**接口验证成功不等于用户已同意登录。**

| 阶段或操作 | 处理 |
| --- | --- |
| 弹窗出现前及等待用户操作期间 | 不把响应 Token 写入本地账号存储，不打开游戏 |
| 用户点击授权登录 | 再次确认隐私同意状态；将响应 `data.token` 同步写入现有加密账号存储，并核对保存结果 |
| 保存成功 | 结束授权会话，打开游戏页；游戏页面就绪后，按现有悬浮球配置显示悬浮球 |
| 保存失败、弹窗无法展示或尺寸不可操作 | 结束会话，继续阿里云/H5 登录 |
| 点击其他方式、右上角关闭、系统返回 | 不保存本次授权 Token，继续阿里云/H5 登录 |
| 配置无效、文件不可用、接口异常、非零业务码或响应字段异常 | 跳过游戏盒分支，继续后续登录 |
| Activity 销毁或当前会话已结束 | 丢弃旧结果和内存中的待授权数据，不再让旧回调操作页面 |

最终保存的是**验证接口返回的 `data.token`**，不是从 `.mp3` 直接读出的原始 Token。悬浮球仍受初始化显隐配置及游戏页面就绪状态控制，不在授权弹窗出现时提前显示。

### 1.8 稳定性与排障

- 同一授权会话只启动一次文件读取和验证请求，重复入口不重复提交，不让后续异常覆盖已经准备好的授权信息。
- 确认、取消、关闭只允许进入一次终态，防止重复保存或重复回退。
- 文件读取与验证请求在后台执行；弹窗、用户选择及登录接续在主线程处理。
- 不持久化“已展示授权弹窗”标记。再次启动时重新按登录顺序判断；若本地 Token 已自动登录成功，本次正常跳过游戏盒授权。
- 日志标签为 `QSMGamebox`，记录文件可见性、读取、请求、响应校验及弹窗阶段；不记录 Token、文件内容、完整响应或异常消息。
- 常用阶段包括 `file_not_found`、`token_read`、`verify_request_started`、`verify_http_failed:<状态码>`、`response_invalid_field:<字段名>`、`authorization_ready`、`authorization_shown`。

### 1.9 代码落点与验收

| 模块 | 作用 |
| --- | --- |
| [GameboxConfig.kt](E:/Yang/youxing_item/qishimeng_h5_sdk/android/app/src/main/java/com/qishimeng/game/config/GameboxConfig.kt) | 初始化配置、开关、数组及 URL 校验 |
| [GameboxTokenSource.kt](E:/Yang/youxing_item/qishimeng_h5_sdk/android/app/src/main/java/com/qishimeng/game/auth/GameboxTokenSource.kt) | 文件遍历、MediaStore/路径读取、UTF-8 Token 处理 |
| [GameboxLoginService.kt](E:/Yang/youxing_item/qishimeng_h5_sdk/android/app/src/main/java/com/qishimeng/game/auth/GameboxLoginService.kt) | 文件读取后发起 POST，并处理验证异常 |
| [GameboxAuthorization.kt](E:/Yang/youxing_item/qishimeng_h5_sdk/android/app/src/main/java/com/qishimeng/game/auth/GameboxAuthorization.kt) | 响应字段、尺寸解析及完整 `data` 暂存 |
| [GameboxLoginSession.kt](E:/Yang/youxing_item/qishimeng_h5_sdk/android/app/src/main/java/com/qishimeng/game/auth/GameboxLoginSession.kt) | 验证去重、确认保存、一次性终态和回退 |
| [MainActivity.kt](E:/Yang/youxing_item/qishimeng_h5_sdk/android/app/src/main/java/com/qishimeng/game/MainActivity.kt) | 串接本地 Token、游戏盒、阿里云/H5 与游戏页面 |
| [ApiClient.kt](E:/Yang/youxing_item/qishimeng_h5_sdk/android/app/src/main/java/com/qishimeng/game/network/ApiClient.kt) / [GameHeaders.kt](E:/Yang/youxing_item/qishimeng_h5_sdk/android/app/src/main/java/com/qishimeng/game/network/GameHeaders.kt) | JSON POST、HTTP 状态校验及八项常规 Header |

验收重点：本地 Token 成功时跳过；无 Token 或失败时按顺序尝试；无系统媒体权限弹窗；首个文件命中后不换账号；异常均可接续后续登录；确认前无账号写入；确认后保存响应 Token；重复入口及旧会话不会造成重复授权。

已有单元回归覆盖配置解析、文件顺序与内容异常、响应字段、POST/Header、授权保存及回退；模拟新 Activity 的启动回归不能代替真机进程冷启动。真实跨应用文件可读性仍需结合另一产品的写入方式验收。

## 二、UI 布局

当前 Android 弹窗的尺寸、定位和界面数值另见[游戏盒授权登录弹窗布局规则](游戏盒授权登录弹窗布局规则_gamebox-authorization-dialog-layout.md)。

### 2.1 最终布局目标与尺寸来源

1. “其他方式登录”和“授权登录”两个按钮固定在弹窗底部，按钮下边缘距面板底边 12dp，按钮上边缘距浅灰账号区域下边缘 22dp。
2. 扣除标题栏、合并说明、按钮与既有间距后，剩余高度全部分配给图标和账号卡片。
3. 图标行与账号作为一个整体，在卡片内垂直居中。
4. 卡片高度不足时，图标与账号保持原尺寸，超出卡片的部分自动裁切。

**宽高来源是初始化接口的 `data.gamebox.width`、`data.gamebox.height`。** 两个值均为 1～100 的 JSON 整数，分别表示当前完整窗口宽度和高度的百分比。游戏盒验证接口响应中的同名字段不参与尺寸计算。

例如初始化返回 `width=80`、`height=60`，面板即为当前完整窗口的 80% × 60%。横竖屏或窗口尺寸改变时重新布局，不由该弹窗强制切换方向。

### 2.2 原生视图结构

```text
全屏透明容器与遮罩
└─ 白色圆角面板：使用接口宽高、整体居中
   ├─ 标题栏：固定 42dp
   │  ├─ 16dp 人像图标 + “快捷登录”
   │  └─ 16dp 关闭图标，点击区域 48dp × 42dp
   ├─ 检测到您已在“<app_name>”登录，是否以此账户登录游戏？：单个 TextView，高度按文案实际换行固定
   ├─ 账号卡片：占剩余高度，内容居中，溢出裁切
   │  ├─ 应用图标 ⇄ 游戏图标
   │  └─ 账号：<username> [有手机号时追加 (手机号)]
   └─ 底部按钮栏：固定 40dp，上方留 22dp、底部留 12dp
      ├─ 左：cancelLoginText
      └─ 右：confirmLoginText
```

账号卡片使用纵向权重分配剩余高度；卡片内部使用 `Gravity.CENTER` 让图标行和账号整体居中，并开启子视图裁切。标题栏、合并说明和按钮栏位于卡片之外。

### 2.3 各区域最终样式

| 区域 | 最终设置 |
| --- | --- |
| 面板 | 白色背景，12dp 圆角，居中展示 |
| 遮罩 | 窗口暗化比例 0.55，点击遮罩不确认、不关闭 |
| 标题栏 | 42dp 高，背景 `#F6F6F6`，左内边距 12dp |
| 标题文字 | “快捷登录”，15sp，`#808080`，垂直居中 |
| 标题前图标 | 用户提供的人像 PNG，16dp × 16dp，与标题文字间距 6dp |
| 关闭图标 | 用户提供的关闭 PNG，16dp × 16dp，居中放在 48dp × 42dp 点击区域内 |
| 合并说明 | 单个 TextView，中间使用中文逗号、不插入换行符；12sp，`#464646`，常规字重，居中，允许按实际宽度自动换行 |
| 说明内间距 | 上、下各 3dp，左、右为 0；`includeFontPadding=false` |
| 合并说明上外边距 | 距 42dp 标题栏底部 5dp；加上 3dp 上内边距后，文字内容起点距标题栏底部 8dp |
| 账号卡片 | 背景 `#F8F8F8`，8dp 圆角；内部内容整体居中 |
| 两个应用图标 | 正方形视图，图片 `FIT_CENTER` 等比显示；白色底，10dp 圆角；加载失败显示占位图 |
| 中间箭头 | `⇄`，`#A6A6A6`，38sp，容器固定 76dp 高 |
| 账号文字 | 16sp，`#464646`，居中；行距倍率 0.9、额外行距 0；允许换行 |
| 账号内间距 | 左、右各 4dp，上、下各 1dp |
| 两个按钮 | 固定高 40dp，文字 17sp；单行，文字过长省略，宽度等分，中间间距 20dp |
| 左按钮 | 背景 `#EAEAEA`，文字 `#828282`，8dp 圆角 |
| 右按钮 | 背景由 `#DD0000` 到 `#FF292D` 横向渐变，白字，8dp 圆角 |

手机号展示规则：

```text
mobile 有非空文本：账号：ceshi09022 (180****2115)
mobile 为空或缺失：账号：ceshi09022
```

没有手机号时不显示括号，不保留空的 `()`。来源图标读取 `app_icon`，游戏图标读取 `game_icon`。

### 2.4 内间距与剩余高度分配

以下计算先将 dp 按屏幕密度四舍五入为 px，各项分别换算。定义面板宽为 `W`、高为 `H`：

```text
横向内边距 P = min(dp(18), floor(W / 18))
按钮上方间距 T = dp(22)，底部间距 B = dp(12)
```

- 合并说明左右各留 `P`，上下各有 3dp 内边距，另有 5dp 上外边距。
- 按钮栏左右各留 `P`，按钮下边缘到面板底边固定为 `B`。
- 账号卡片距说明区 12dp，距按钮栏固定为 `T`；卡片左右内边距各为 `P`，上下内边距各 7dp。
- 按钮上方的 `T` 位于账号卡片之外，卡片内容被裁切时仍保留该间距。
- 图标行与账号之间留 3dp。
- 两按钮之间由左按钮右侧 10dp、右按钮左侧 10dp 组成。

账号卡片高度按以下方式分配：

```text
卡片高度 = H
         - 标题栏高度 42dp
         - 合并说明上外边距 5dp
         - 按钮栏高度 40dp
         - 按钮上方与底部间距 T + B
         - 合并说明的实际测量高度（含内边距与换行）
         - 卡片上外边距 12dp
```

卡片变高时，新增空间分配到内容整体的上下两侧；不增加图标到账号之间的 3dp 间距，也不拉伸图片。

### 2.5 图标裁切与小窗口处理

合并说明按实际宽度测量高度，随后将剩余高度分配给账号卡片。图标和箭头保持固定尺寸：

```text
图标行高度 = 76dp
每个图标边长 = 68dp
箭头容器高度 = 76dp，字号 = 38sp
```

图标行与账号文字作为整体在卡片中垂直居中；卡片空间不足时保持尺寸，由卡片边界裁切超出部分。

若账号文字过长，超出卡片的内容同样裁切；标题栏、合并说明和底部按钮始终保留。

如果尺寸小到固定栏和基本操作区域也放不下，则放弃显示本次授权弹窗并进入后续登录，不自动授权：

- 高度必须容纳 42dp 标题栏、合并说明上外边距 5dp、合并说明按实际换行测得的高度、卡片上方 12dp、40dp 按钮栏以及按钮上方 22dp、下方 12dp 间距。
- 扣除左右内间距和按钮中间间距后，每个按钮至少保留 30dp 宽。
- 不通过擅自放大接口尺寸来解决极小配置。

### 2.6 UI 实施位置与验证记录

布局、图片加载、尺寸测量与按钮操作集中在 [GameboxAuthDialog.kt](E:/Yang/youxing_item/qishimeng_h5_sdk/android/app/src/main/java/com/qishimeng/game/auth/GameboxAuthDialog.kt)。沿用 Android 原生视图和 Glide，不新增 UI 依赖。

标题与关闭资源分别为：

- [gamebox_login_user.png](E:/Yang/youxing_item/qishimeng_h5_sdk/android/app/src/main/res/drawable-nodpi/gamebox_login_user.png)
- [gamebox_login_close.png](E:/Yang/youxing_item/qishimeng_h5_sdk/android/app/src/main/res/drawable-nodpi/gamebox_login_close.png)

界面回归见 [GameboxAuthDialogTest.kt](E:/Yang/youxing_item/qishimeng_h5_sdk/android/app/src/test/java/com/qishimeng/game/auth/GameboxAuthDialogTest.kt)，覆盖：手机号括号、按钮与关闭操作仅执行一次、初始化百分比尺寸、底部位置及内间距、剩余高度分配、整体居中、图标保持原尺寸并裁切、极小配置回退。登录主流程另有回归确保正常窄屏配置仍可弹出授权。

此前布局版本曾完成 Android **227 项单元测试、Debug/Release 构建及独立代码审查**。该记录早于本次初始化尺寸来源修正；本次验证结果以当前构建和测试输出为准。真机视觉效果仍需重新安装 APK 验收。

正式游戏需重新构建母包/渠道包并安装后生效。真机验收应同时覆盖：横竖屏、较小窗口、大字体、长账号、有/无手机号、图片失败、按钮固定与点击、真实公共目录文件读取，以及完全退出后重新启动的登录路径。
