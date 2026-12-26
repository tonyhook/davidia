# Example

[English](README.md)

准备 JDK 25、Node.js 24 和 Corepack。开发脚本需要 POSIX Shell 和支持符号链接的文件系统。在 Example 根目录执行以下命令。仓库内的示例可用 `..` 作为平台路径。单独复制 Example 后，重新指定 Davidia 源码目录即可。

## 首次启动

准备 MySQL 8.4 空库和 Redis。在应用根目录将 `conf/application.example.yml` 复制为 `conf/application.yml`，按需修改连接配置。设置 `DAVIDIA_DB_PASSWORD`，数据库账号须能执行迁移。不同应用使用独立数据库和 Redis 实例或逻辑库，避免共享会话。

首次登录使用 `admin`。首次启动前可设置 `DAVIDIA_INITIAL_ADMIN_PASSWORD`。留空时，应用生成随机密码并保存在工作目录的 `conf/initial_admin_password`。妥善保管并移除该文件。再次启动不会重置密码。

## 本地开发

`./launch` 会加载 `conf/application.yml`，并启动后端和前端开发服务器。

```sh
./use-platform /path/to/davidia
./launch
```

使用默认开发配置时，前端开发服务器监听 `4200` 端口。用全局管理员账号登录 [Core](http://localhost:4200/)。安装插件不会自动创建业务域。

在 Core 新建业务域，选择 `example` 插件，确认业务域名称，再填写入口域名和首位业务管理员的凭证。业务入口域名须与 Core 的域名不同。每次部署只能为 `example` 创建一个业务域。

## 本地访问

以下示例使用业务入口域名 `example.localhost`。如果使用了其他域名，请将下列地址中的 `example.localhost` 换成实际填写的域名。

用业务管理员账号登录[业务入口](http://example.localhost:4200/)，然后访问 [示例记录页](http://example.localhost:4200/biz/example/records)。

停止开发服务后，可在本地打包并启动 JAR。此时由 JAR 提供管理后台，[示例记录页](http://example.localhost:8080/biz/example/records) 的端口相应改为 `8080`。

```sh
./build
java -jar backend/example-server/target/example.jar --spring.config.additional-location=file:./conf/application.yml
```

## 服务器部署

在服务器加载的 `application.yml` 中，将 `davidia.global-host` 设为 Core 的主机名，不含协议和端口。使用配置模板时，也可以通过环境变量 `DAVIDIA_GLOBAL_HOST` 指定，未设置时取 `localhost`。

通过为 Core 配置的访问地址登录，创建业务域时填写实际的业务入口域名。反向代理应为两个入口保留原始 Host。

## VS Code

修改关联的共享源码后，下一次构建会直接使用这些修改。

关联平台后打开 `example.code-workspace`。使用默认构建任务打包 JAR，或在“运行和调试”中选择 `Launch application` 同时启动前后端。调试 Java 时，在终端运行 `./launch --debug`，再选择 `Attach to Java`。

## 用作新项目

在 **Davidia 仓库根目录**执行以下命令。目标目录 `../my-app` 须尚不存在。导出的是当前提交中的 Example，包含隐藏文件，不含本机配置、软链接和构建产物。

```sh
mkdir ../my-app
git archive HEAD:example | tar -x -C ../my-app
cd ../my-app
```

在关联平台前修改项目名称、目录、Java 包和类、插件标识、启动脚本及测试。保留 `cc.tonyhook.davidia` 和 `@davidia`。

改名后在新项目根目录执行一次以下命令，并提交更新的锁文件。

```sh
./use-platform /path/to/davidia
(cd frontend && corepack pnpm install --lockfile-only --no-frozen-lockfile)
./build
```
