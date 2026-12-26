# 本地开发指南

准备 JDK 25、Node.js 24 和 Corepack。用 VS Code 打开 `davidia.code-workspace`。首次开发 Example 时先执行 `example/use-platform .`，让 IDE 能找到共享源码。

## 首次启动

准备 MySQL 8.4 空库和 Redis。在应用根目录将 `conf/application.example.yml` 复制为 `conf/application.yml`，按需修改连接配置。设置 `DAVIDIA_DB_PASSWORD`，数据库账号须能执行迁移。不同应用使用独立数据库和 Redis 实例或逻辑库，避免共享会话。Core 默认入口是 `localhost`，可通过 `DAVIDIA_GLOBAL_HOST` 调整。

首次登录使用 `admin`。首次启动前可设置 `DAVIDIA_INITIAL_ADMIN_PASSWORD`。留空时，应用生成随机密码并保存在工作目录的 `conf/initial_admin_password`。妥善保管并移除该文件。再次启动不会重置密码。

`./launch` 会加载本地配置。直接运行 JAR 时，在应用根目录执行下文命令。

```sh
./launch
```

访问 [本地后台](http://localhost:4200/)。后端监听 8080。加上 `--debug` 后可通过 VS Code 连接 5005。两个应用默认共用这些端口，切换应用前先停止当前进程。

VS Code 的默认构建任务（macOS 上为 `⌘⇧B`）执行 `./build`。选择 `Launch application` 后按 F5 可运行 `./launch`。如需调试 Java，先在终端执行 `./launch --debug`，再选择 `Attach to Java` 并按 F5。Davidia 和独立的 Example 工作区使用相同的操作。

## 应用打包

先停止开发服务，再运行打包后的应用。浏览器访问 [8080 端口](http://localhost:8080/)。

```sh
./build
java -jar backend/davidia-server/target/davidia.jar --spring.config.additional-location=file:./conf/application.yml
```

在 [Example](../example/README.zh.md) 中可以试用带业务页面的独立应用。

## 构建与 IDE

通过 `backend/mvnw` 固定 Maven 3.10.3，平台父 POM 继承 Spring Boot 4.2.1。所有模块使用 POM 模型 4.0.0，并在 `parent` 中写明具体版本，让 IDE 导入时可以直接解析父子关系。升级 Maven 和升级 POM 模型是两个独立决定。

在各自的 `backend` 目录运行 `./mvnw clean verify`，在 `frontend` 目录运行 `corepack pnpm test` 和 `corepack pnpm format:check`。升级构建工具时还要验证[应用隔离](../CONTRIBUTING.zh.md#7-验证与提交)，并检查从 ExamplePlugin 跳转到 BusinessPlugin 能打开当前关联的 Java 源码。

## 源码导读

阅读平台应用先看 `backend/davidia-server` 和 `frontend/apps/admin-web` 两个入口。服务端沿 Starter 查看 `backend/davidia-core` 中的契约，后台从 `bootstrapAdmin` 进入 `frontend/packages/admin`。Example 通过 `use-platform` 关联这些源码。移动任一目录后重新执行关联命令。

## 品牌生成

默认使用内置素材。仅在允许将业务描述发送给 Gemini 时设置 `DAVIDIA_BRANDING_GEMINI_API_KEY`。请勿在描述中填写敏感信息。
