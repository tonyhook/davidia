# Example

[English](README.md)

准备 JDK 25、Node.js 24 和 Corepack。开发脚本需要 POSIX Shell 和支持符号链接的文件系统。在 Example 根目录执行以下命令。仓库内的示例可用 `..` 作为平台路径。单独复制 Example 后，重新指定 Davidia 源码目录即可。

```sh
./use-platform /path/to/davidia
./launch
```

用 VS Code 打开 `example.code-workspace`，访问 http://localhost:4200/biz/example/records 查看示例记录页。修改关联的共享源码后，下一次构建会直接使用这些修改。

停止开发服务后，可独立打包并启动。JAR 内含管理后台，访问 http://localhost:8080/biz/example/records 即可。

```sh
./build
java -jar backend/example-server/target/example.jar
```

## VS Code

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
