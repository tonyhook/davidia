# Davidia Example 微信小程序

这是 Example 插件的原生 TypeScript 客户端。交付目录已包含 SDK 源码，无需安装 npm 依赖。请复制整个交付目录后再配置，每个部署实例使用自己的副本。

1. 在 Davidia 加载 Example，并在目标业务域启用它。租户管理员在应用管理中为目标应用登记微信小程序。AppSecret 只在后台填写，不写入小程序。
2. 在副本的 `project.config.json` 中将 `touristappid` 换成登记的 AppID。在 `miniprogram/config.ts` 中填写服务地址，例如 `https://api.example.org`。不加路径或末尾斜杠。将该地址配置为微信小程序的 request 合法域名。
3. 在微信开发者工具导入包含 `project.config.json` 的目录，使用小程序模式编译。不要单独导入 `miniprogram` 子目录。
4. 预览并验证登录流程后，在开发者工具中上传代码。在微信公众平台的版本管理中将上传的开发版本选为体验版。正式发布还需提交审核，审核通过后再发布。

首页访问 Example 的 `GET /home`，首次显示「访客」。点击「微信登录」后，页面用新会话重新读取首页，显示「已登录」。点击「退出登录」应恢复「访客」。刷新状态只查询首页。凭据仅保存在内存，重启后需重新登录。

如遇 401，刷新后重新登录。404 时检查登记的 AppID、客户端类型、应用及插件启用状态。服务端反向代理需保留 Referer 和 Authorization 请求头，以及 Authorization 响应头。
