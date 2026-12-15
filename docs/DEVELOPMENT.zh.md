# 本地开发指南

在仓库根目录运行 `./launch` 启动前后端，运行 `./build` 生成包含管理后台的可执行 JAR。两个命令默认使用同一份插件配置。

## 首次运行

准备 JDK 25、Node.js 24 和 pnpm。pnpm 版本由 [frontend/package.json](../frontend/package.json) 指定。脚本也支持通过 Corepack 调用 pnpm。后端使用仓库自带的 Maven Wrapper。

启动本地 MySQL 和 Redis。为 Davidia 创建独立的开发数据库，让应用账号可以在库内建表、修改表和读写数据。后端启动时，Flyway 会自动执行 Core 和所选插件的迁移。

```bash
cp -n conf/application.example.yml conf/application.yml
```

[配置模板](../conf/application.example.yml) 默认连接本机的 MySQL 数据库 `davidia` 和 Redis。设置环境变量 `DAVIDIA_DB_PASSWORD`，或在本地 `conf/application.yml` 中填写连接信息。已有配置时无需重新复制。

```bash
./launch
```

管理后台默认使用 4200 端口，API 使用 8080 端口。前端开发服务器代理 API 和登录页资源。通过不同的域名进入对应的后台。

| 入口 | 地址 | 首次登录 |
| --- | --- | --- |
| Core | [localhost:4200](http://localhost:4200/) | 用户名为 `admin`。未指定初始密码时，查看 `conf/initial_admin_password`。 |
| Example | [example.localhost:4200](http://example.localhost:4200/) | 使用 `./launch example` 启动示例业务。用户名为 `admin`，初始密码文件为 `conf/biz-<业务域 ID>/initial_admin_password`，具体路径见首次启动日志。 |

初始密码文件只在初始化时生成。请勿提交本地配置和密码。

## 选择插件

| 启动 | 打包 | 插件选择 |
| --- | --- | --- |
| `./launch` | `./build` | 读取 `conf/plugins.json` |
| `./launch --core` | `./build --core` | 只使用 Core |
| `./launch example` | `./build example` | 本次启用 Example |
| `./launch --list` | `./build --list` | 列出可用插件后退出 |

首次按默认配置运行时，脚本会从[插件配置模板](../conf/plugins.example.json) 创建缺失的 `conf/plugins.json`。模板中的空数组表示只使用 Core。要默认启用 Example，将配置改为以下内容。

```json
{
  "plugins": ["example"]
}
```

命令行可指定多个插件名，以空格分隔。显式选择只影响本次执行，不改写配置文件。更换插件后重新启动或打包。

## 调试与构建

- 在 VS Code 打开仓库根目录或 [Davidia 工作区](../davidia.code-workspace)。选择 Davidia 并按 F5 启动前后端。运行默认构建任务即可打包，在 macOS 上可按 ⇧⌘B。
- 使用 `./launch --backend` 或 `./launch --frontend` 单独启动一端。前端端口被占用时，可运行 `DAVIDIA_DEV_PORT=4300 ./launch`。在终端按 Ctrl+C 停止。
- `./build` 通过 Maven 构建后端，根据实际加载的插件编译 Angular 管理后台，输出 `backend/platform-server/target/davidia.jar`。打包无需启动本地服务，也无需提供 `conf/application.yml`。部署时单独提供服务器配置。

测试和提交前检查见[贡献指南](../CONTRIBUTING.zh.md)。部署 JAR 见[服务器配置指南](SERVER.zh.md)。
