# 图片保存接口开发计划

目标：Android 新增 `QSMH5APP.saveImgBase64(base64, callback)`，保持 Result 回调。

设计：接收纯 Base64 或图片 Data URL；验证图片后在后台保存到 Pictures 下的应用相册。成功返回 `{code:0,msg:"ok",data:1}`；参数错误返回 1001，权限拒绝或写入失败返回 9999，失败 data 均为 0。Android 6–9 按需申请写入权限，Android 10 及以上通过 MediaStore 写入并在写完后发布。每个请求只回调一次。受平台约束，本次不修改 iOS。

- [x] 先添加并运行 JS 注册、参数透传、重复回调测试，确认新增方法尚不存在。
- [x] 添加图片解码和相册写入测试，覆盖非法输入、格式、写入失败和清理。
- [x] 实现独立图片保存服务与旧系统权限处理，接入 BridgeActions 和 MainActivity。
- [x] 更新 Promise 包装及方法清单，运行 JS 测试、Android 单元测试和构建检查。

验证记录：Android 全量单元测试及 assembleDebug 通过；JS 三组测试通过；git diff --check 通过。使用临时 Gradle init 脚本切换依赖镜像，未修改仓库构建配置。尚未进行真机相册验证。
