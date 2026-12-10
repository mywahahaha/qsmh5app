# 阿里云一键登录弹窗布局规则（Android）

更新日期：2026-12-09。本文记录当前 Android 工程的实际实现，作为一键登录弹窗的独立 UI 规则；业务认证与接口流程见[阿里云一键登录独立需求](阿里云一键登录独立需求_aliyun-onekey-login.md)。本文的数值以代码为准，早期截图和历史设计中的独立 Logo、弧形标题栏及旧尺寸不适用于当前 Android 弹窗。

## 1. 布局来源与单位

界面由阿里云号码认证 SDK 的 `AuthUIConfig` 和应用注册的自定义头部共同组成。SDK 保留手机号、运营商说明、登录按钮、切换登录方式、协议及复选框；应用设置其尺寸和位置，并在 SDK 布局完成后对部分控件做内边距与对齐处理。除 Android `TextView` 提示层明确使用的 `sp` 外，传给 SDK 的尺寸、偏移和本地视图尺寸均按 **dp** 处理；实际绘制时再由 Android 转为像素。

初始化字段位于 `data.aliyunOnekeyConfig.config`：

| 字段 | 默认值 | 当前 UI 用法 |
| --- | --- | --- |
| `screen_code` | `1` | `1` 横屏、`2` 竖屏；其他值在当前代码中按竖屏分支计算 |
| `ui.dialog_width_percent` | `60` | 当前授权方向完整视口宽度的百分比，使用前限制在 1～100 |
| `ui.dialog_height_percent` | `75` | 当前授权方向完整视口高度的百分比，使用前限制在 1～100 |
| `ui.login_text` | `手机号一键登录` | 登录按钮文字 |
| `ui.other_login_text` | `使用其他方式登录` | 切换登录方式文字 |
| `app_protocols` | 空数组 | 最多取前两项业务协议；运营商协议由 SDK 提供 |
| `ui.title`、`ui.primary_color` | `手机快捷登录`、`#CC0000` | 配置兼容保留；当前品牌头部不显示 `title`，按钮及头部颜色也不由 `primary_color` 覆盖 |

视口优先使用宿主 `decorView` 已测得的宽高；尚未完成测量时回退到 `DisplayMetrics` 宽高。先除以屏幕密度换算为 dp，再按 `screen_code` 选择横竖方向，最后计算：

```text
短边 = min(视口宽px, 视口高px) / density
长边 = max(视口宽px, 视口高px) / density
横屏：弹窗宽 W = floor(长边 × 宽度百分比 / 100)
      弹窗高 H = floor(短边 × 高度百分比 / 100)
竖屏：弹窗宽 W = floor(短边 × 宽度百分比 / 100)
      弹窗高 H = floor(长边 × 高度百分比 / 100)
W、H 最小为 1dp
```

弹窗居中显示、不贴屏幕底部；遮罩为黑色、`alpha=0.45`。页面背景为不透明 `#eeeeee`，圆角 **14dp**。状态栏和导航栏隐藏，SDK 默认导航标题与单独游戏 Logo 隐藏。进出场均为 **200ms** 淡入／淡出。

## 2. 品牌头部与关闭入口

品牌头部使用随包资源 [`onekey_brand_header.png`](../android/app/src/main/res/drawable-nodpi/onekey_brand_header.png)，原图 **650×95px**；运行时不请求远程图片。图片左右贴边、宽度占满弹窗，并保持原始宽高比，高度由弹窗宽度决定：

```text
头部显示高度 ≈ W × 95 / 650
例如 W=400dp 时，头部约 58.5dp
```

头部背景为 `#c52d28`，圆角 **14dp**，图片随头部轮廓裁切。头部没有单独游戏 Logo，也不显示 `ui.title`。关闭按钮覆盖在图片右上方：

| 项目 | 当前值 |
| --- | --- |
| 白色“×”图标 | **16×16dp** |
| 按钮及点击区域 | **36×36dp**，仅包含图标与内边距 |
| 内边距 | 四边各 **10dp** |
| 按钮位置 | 距头部上边 **2dp**、右边 **2dp**；相较原位置下移、左移各 2dp |

点击关闭按钮接续其他登录方式。头部结构见 [`onekey_auth_header.xml`](../android/app/src/main/res/layout/onekey_auth_header.xml)，图标见 [`onekey_close.xml`](../android/app/src/main/res/drawable/onekey_close.xml)。

## 3. SDK 内容区位置与字号

阿里云 SDK **2.14.24** 即使隐藏导航，内容区仍从顶部 **50dp** 开始。下表的 `Y` 是用于计算控件位置的设计坐标；实际传给 SDK 的偏移为 `max(0, Y − 50)`。`H` 是本弹窗高度，`C=max(H−38, 1)`；`H<220dp` 时使用紧凑布局。紧凑布局的缩放系数 `S=clamp((H−50)/130, 0.4, 1)`。正数取整使用 Kotlin `toInt()`，即舍去小数部分。

| 控件 | 常规布局：`H≥220dp` | 紧凑布局：`H<220dp` |
| --- | --- | --- |
| 手机号位置 `numberY` | `38 + floor(C×0.08)` | `50` |
| 手机号字号 `numberSize` | `clamp(floor(H×0.10), 20, 30)dp` | `max(10, floor(20×S))dp` |
| 运营商说明位置 `sloganY` | `numberY + ceil(numberSize×1.4) + 4` | `numberY + ceil(numberSize×1.4)` |
| 运营商说明字号 | **12dp** | **12dp** |
| 登录按钮位置 `buttonY` | `max(sloganY+20, 38+floor(C×0.39))` | `sloganY+ceil(12×1.5)+3` |
| 登录按钮高度 | `clamp(floor(H×0.13), 30, 44)dp` | `max(16, floor(26×S))dp` |
| 登录按钮文字字号 | **16dp** | `max(9, floor(14×S))dp` |
| “其他方式登录”最终位置 | 在完整登录按钮底部与协议区域顶部之间垂直居中 | 同左 |
| “其他方式登录”字号 | **14dp** | **14dp** |

手机号颜色为 `#555555`、水平居中。运营商说明颜色为 `#999999`。登录按钮宽度为 `floor(W×0.82)`，水平居中，文字取 `ui.login_text`、白色；背景为 `#ff6600`，圆角 **5dp**。切换登录方式文字取 `ui.other_login_text`、颜色 `#666666`，SDK 布局完成后给其文字控件上下各加 **5dp 内边距**，内边距属于可点击区域。以完整登录按钮的底部和协议行（复选框与协议文字的共同容器）的顶部为边界，使该文字控件上下留白相等；协议换行或弹窗、控件尺寸变化时重新计算，重复布局不累计位移。仅移动切换登录方式控件，登录按钮、协议行及字号保持原样。若可用空间不足以容纳文字控件，则回退到 SDK 初始位置，不挤动其他控件；极小弹窗仍需单独检查是否重叠。居中按包含内边距的控件区域计算，可见字形还受字体留白影响。

`38dp` 是上述内容区位置计算使用的设计基准，**不是当前品牌图片的固定高度**；品牌图片仍按 `95/650` 等比缩放。

## 4. 协议文字与复选框

协议默认**未勾选**，SDK 登录按钮下方默认协议提示隐藏。协议文字为 **11dp**，普通文字 `#666666`，链接为蓝色；前缀“我已阅读并同意”，业务协议最多两项，运营商协议由 SDK 拼接。协议整行由 SDK **从弹窗底部定位**：常规布局底部偏移 **16dp**，紧凑布局 **8dp**。传给 SDK 的协议边距为 `max(16, floor(W×0.09))dp`，文字水平重力为左对齐，使换行后继续沿同一文字起点排列。

复选框的选中、未选中资源均为 **18×18dp 圆形**，SDK 复选框上边距设为 `0`。协议行最小高度 **28dp**。SDK 完成布局后，应用测量复选框左缘和协议 `TextView` 内容起点；如果两者距离不足 **28dp**，只增加协议 `TextView` 的左内边距到该值。已经大于 28dp 的 SDK 布局不向左拉回。因此 **28dp 是从复选框左缘到文字起点的最小距离**，通常框右缘到文字约 **10dp**，并非固定外边距。

复选框所属分支按协议整块文字高度垂直居中，两行或更多行时仍相对整块文字居中。其点击范围在图标四周各扩展 **6dp**，并限制在协议行内部；普通协议说明文字也可切换勾选，协议链接只打开详情。选中资源为橙色圆底白色勾，未选中资源为灰色圆框浅灰底。

未勾选时点击登录，由页面中央显示短提示“请阅读并同意用户注册协议及隐私政策”：文字 **14sp**，白色；提示背景为 80% 不透明黑色、圆角 **8dp**，左右内边距各 **16dp**、上下各 **10dp**，最多占宿主宽度减两侧各 **24dp**，约 **1 秒**后消失。

协议详情页标题栏为 `#c52d28`，标题文字和返回图标为白色；返回资源尺寸 **24×24dp**。

## 5. 代码与验收边界

| 内容 | 实现位置 |
| --- | --- |
| 弹窗百分比、字号、内容区偏移、协议对齐 | [`OnekeyAuthUi.kt`](../android/app/src/main/java/com/qishimeng/game/auth/OnekeyAuthUi.kt) |
| 头部图片、圆角与关闭按钮 | [`onekey_auth_header.xml`](../android/app/src/main/res/layout/onekey_auth_header.xml) 和 `onekey_header_background.xml` |
| 弹窗、登录按钮、复选框与返回图标资源 | `android/app/src/main/res/drawable/onekey_*.xml` |
| 未勾选提示 | [`OnekeyPrivacyPrompt.kt`](../android/app/src/main/java/com/qishimeng/game/auth/OnekeyPrivacyPrompt.kt) |
| 布局回归 | [`OnekeyAuthLayoutTest.kt`](../android/app/src/test/java/com/qishimeng/game/auth/OnekeyAuthLayoutTest.kt) |

当前构建可通过单元测试及 Android 测试包构建核对资源与布局配置。SDK 实际页面的字形测量、运营商返回文案、多行协议和点击效果仍应在安装新版 APK 后用真机复验；仅更新接口值不会改变旧包中已编译的头部与本地资源。
