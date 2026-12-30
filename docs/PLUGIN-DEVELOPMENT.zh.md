# 业务插件开发

[English](PLUGIN-DEVELOPMENT.md)

从 [Example](../example/README.zh.md) 开始。先启动示例，在记录页切换语言，观察空列表提示的变化。下面沿这张页面找到插件与应用各自负责的代码。

## 独立工程

将仓库里的 `example` 目录单独导出到一个新目录。在 Davidia 仓库根目录运行以下命令，目标目录应当尚不存在。

```sh
platform=$(pwd)
mkdir ../records-demo
git archive HEAD:example | tar -xf - -C ../records-demo
cd ../records-demo
./use-platform "$platform"
./build
```

导出的是当前提交中的示例。平台库直接取自关联的工作树，尚未提交的修改也会参与下一次构建。若要固定版本，将链接指向检出指定版本的另一份 Davidia 工作树。

## 用户注册

插件决定何时创建平台账号。以小程序为例，插件可以先验证 OpenID，自行管理访问者的会话、权限和数据。此时平台没有对应的用户授权。需要平台授权时，插件可以引导用户登录已有账号，再按业务规则验证并绑定新凭据。

允许微信和后台各自注册时，同一人可能得到两个独立账号。设计注册流程时就要处理这个结果。例如，工作人员可先登录小程序再认领邀请。平台不会事后合并账号，也不会按手机号转移权限或业务数据。参见[账号与身份模型](IDENTITY.zh.md)。

## 服务端权限

后台 API 的 Controller 放在插件入口类所在的包或其子包中。各插件使用互不重叠的包。用 `@BusinessRestController` 标记类，声明相对路径，例如 `/tenants/{tenantId}/records`。宿主按插件归属添加 `/api/biz/{slug}`，Example 的完整路径为 `/api/biz/example/tenants/{tenantId}/records`。启动时检查归属和映射。路径前缀只划分命名空间，接口仍须按需检查工作区授权。

[ExamplePlugin](../example/backend/biz-example/src/main/java/cc/tonyhook/example/plugin/ExamplePlugin.java) 实现 `BusinessPlugin`。`descriptor()` 提供标识、名称和版本。`permissions()` 和 `clients()` 分别列出权限和客户端，默认均为空。Example 用 `Permission.Scope.TENANT` 声明租户级权限 `record:read`。平台将其登记为 `example:record:read`。记录接口调用 `PluginAccess.requireTenantMember`，传入请求中的租户 ID 和注册时使用的 `ExamplePlugin.READ_RECORDS` 权限对象。平台核对会话中的工作区，按当前授权检查权限，返回业务域、租户、成员与账号标识。插件用这些标识限定数据范围。仅需成员资格时调用不带权限参数的 `requireTenantMember`，无需查询角色和套餐。业务域操作使用 `requireBusinessUser`。

客户端调用 `ClientAccess.requireClientDeployment` 获取当前部署。传入租户 ID 的重载还要求部署覆盖该启用租户。`coveredTenants` 返回部署覆盖的启用租户。`ManagedWechatService.requireWechatClient` 获取当前部署的托管微信客户端。

宿主为每个插件注入已绑定该插件的 `PluginAccess` 和 `ClientAccess`。`ManagedWechatService` 只接受本插件当前请求的部署。Core 负责租户管理和工作区切换。后台插件从请求取得租户 ID，调用 `requireTenantMember` 校验当前工作区，再用返回的租户和成员标识限定业务资源。

后台路由的 `permission` 与服务端使用同一相对标识。`menu` 提供菜单名称和图标。宿主按有效权限过滤菜单，进入页面时重新检查。撤销权限后，已打开的页面再次请求记录会收到 403。

应用在 [example-server/pom.xml](../example/backend/example-server/pom.xml) 中依赖业务模块。[ExampleApplication](../example/backend/example-server/src/main/java/cc/tonyhook/example/ExampleApplication.java) 指定插件的组件扫描范围。插件只依赖平台契约，无需引用启动类。

## 后台页面

[业务包入口](../example/frontend/packages/biz-example/src/index.ts) 提供相对路由 `records` 和中英文翻译。[应用入口](../example/frontend/apps/admin-web/src/main.ts) 将业务包交给 `bootstrapAdmin`。宿主拼出 `/biz/example/records`，访问时才加载记录组件。

可选的 `audience` 同时约束菜单和路由。单个身份可写 `audience: 'TENANT_ADMIN'`。数组内任一身份匹配即可，例如 `audience: ['BIZ_ADMIN', 'TENANT_ADMIN']`。同时声明权限点时还必须满足 `permission`。

试着修改业务包里的两条 `records.empty` 文案。切换语言后，记录页应显示对应文案。同步更新翻译测试的预期值，在业务工程的 `frontend` 目录运行 `corepack pnpm test`。

## 插件标识

标识长度为 1 至 32 个字符，以小写英文字母开头。其余字符可以是小写英文字母、数字和分隔非空段的单个连字符。保留名称有 `core`、`platform`、`iam`、`tenant` 和 `flyway`。

业务模块与应用使用同一个 Maven groupId。

## 从 Example 创建新业务

以 `orchard` 为例。先按照上面的导出步骤取得干净源码，在执行 `./use-platform` 之前完成改名。只在新工程内修改文件。

1. 将 `example.code-workspace`、`backend/example-server` 和前后端的 `biz-example` 目录分别改为 `orchard.code-workspace`、`backend/orchard-server` 和 `biz-orchard`。
2. 将 Java 源码和测试的包 `cc.tonyhook.example` 改为 `cc.tonyhook.orchard`，移动对应目录。重命名 `ExampleApplication`、`ExamplePlugin` 和引用它们的代码，更新 `launch` 中的模块名和启动类。
3. 检查 POM、前端包、TypeScript 配置、插件描述符、应用入口、页面标题、测试和 VS Code 任务中的 `example` 和 `Example`。保留平台坐标、`@davidia` 包作用域、`platform` 链接和 `.env.example` 等通用模板规则。

在新工程根目录关联平台并刷新锁文件。日常构建会检查锁文件，包名变化后请随改名一起提交新的 `frontend/pnpm-lock.yaml`。

```sh
./use-platform /path/to/davidia
(cd frontend && corepack pnpm install --lockfile-only --no-frozen-lockfile)
./build
java -jar backend/orchard-server/target/orchard.jar --spring.config.additional-location=file:./conf/application.yml
```

按 Example 的说明配置独立的 MySQL 和 Redis。在 Core 选择 `orchard` 插件创建业务域。假设入口域名填的是 `orchard.localhost`，按 Example 的授权步骤为租户成员授予 `orchard:record:read`，再以该成员身份进入租户，访问 [Orchard 记录页](http://orchard.localhost:8080/biz/orchard/records)，检查页面标题、路由和中英文提示。
