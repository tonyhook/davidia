# Example 微信小程序

[English](README.md)

## 从 Example 创建独立小程序

已导出的项目可直接进入[配置与联调](#配置与联调)。

在 Example 根目录（Davidia 仓库中的 `example/`）执行以下命令。第一条关联平台源码，第二条把示例导出到一个尚不存在的目录。独立存放的 Example 请把 `..` 换成 Davidia 仓库的路径。

```sh
./use-platform ..
./export-miniapp ../my-miniapp
```

仓库里的 `miniprogram/sdk.ts` 只转发平台 SDK，避免维护两份实现。直接复制 `miniapp/` 会保留这个外部引用。导出脚本在新项目中用当前 SDK 源码替换该文件，导出后无需 npm 或平台目录。以后平台 SDK 的更新不会自动同步到新项目。

## 配置与联调

以下步骤用 Example 后端验证登录。若业务管理员已完成前两步，请向他索取 AppID、消费者 API 的 HTTPS 地址和部署标识，从第 3 步开始。小程序开发者无需 AppSecret。

1. 用业务管理员账号从主入口登录，先开通至少一个租户。登记消费者 API 域名，配置 DNS、HTTPS 和反向代理，保留 Host。可复用后台域名，但需单独登记。
2. 在「客户端部署」中选择示例记录和微信小程序，填写名称、服务范围、AppID 和 AppSecret。复制生成的部署标识。AppSecret 仅在管理后台输入。
3. 在交付副本的 `project.config.json` 中将 `touristappid` 换成登记的 AppID。在 `miniprogram/config.ts` 填写 HTTPS 地址（不带路径或末尾斜杠）和部署标识。将该地址加入微信 request 合法域名。
4. 用微信开发者工具导入交付目录。首次打开显示访客。微信登录后选择租户，查看本次登录时间，再退出。撤销某个租户的服务范围后，原页面不能继续读取该租户记录。更换部署标识不能沿用原会话。

联调通过后，在导出目录中修改 `project.config.json` 的 `projectname`，从 `miniprogram/pages/home/` 开始开发自己的页面。接入其他 Plugin 时，按该 Plugin 的部署信息和 API 替换示例配置及请求。

示例允许登录者选择服务范围内的任一有效租户，只展示本次访问的信息。它不读取后台成员数据。会话只保存在内存中，30 分钟后或服务重启时失效。真实业务应自行校验资源权限。

遇到 403 时检查入口、插件、部署状态、服务范围和代理是否保留 `X-Deployment-Key`。401 时重新登录。保留 `Authorization` 请求头供示例传递会话。
