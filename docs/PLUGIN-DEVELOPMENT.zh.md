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

在 `permissions()` 中以 `Permission.Scope.CONSUMER` 声明业务用户权限。相对键仍为 `resource:action`，平台将其登记为 `{slug}:consumer:resource:action`。套餐勾选只开放租户可用的操作，不会授予个人权限，也不能用作后台菜单或 `PluginAccess` 的授权依据。消费者认证、会话和资源检查由插件负责。

客户端调用 `ClientAccess.requireClientDeployment` 获取当前部署。传入租户 ID 的重载还要求部署覆盖该启用租户。`coveredTenants` 返回部署覆盖的启用租户。`ManagedWechatService.requireWechatClient` 获取当前部署的托管微信客户端。

需要宿主管理微信凭据的插件显式依赖 `davidia-wechat`，从 `cc.tonyhook.davidia.wechat` 导入 `ManagedWechatService`。Example 使用 `provided`，运行时由宿主提供该库。无需微信的插件只需引入 `davidia-plugin`。

宿主为每个插件注入已绑定该插件的 `PluginAccess` 和 `ClientAccess`。`ManagedWechatService` 只接受本插件当前请求的部署。Core 负责租户管理和工作区切换。后台插件从请求取得租户 ID，调用 `requireTenantMember` 校验当前工作区，再用返回的租户和成员标识限定业务资源。

后台路由的 `permission` 与服务端使用同一相对标识。`menu` 提供菜单名称和图标。宿主按有效权限过滤菜单，进入页面时重新检查。撤销权限后，已打开的页面再次请求记录会收到 403。

每条顶层插件路由都要显式填写 `permission`，包括没有菜单的路由。仅当该插件的当前用户无需额外权限即可查看页面时，填写 `permission: null`。可选的 `audience` 同时约束菜单和路由。单个身份可写 `audience: 'TENANT_ADMIN'`。数组内任一身份匹配即可，例如 `audience: ['BIZ_ADMIN', 'TENANT_ADMIN']`。同时声明权限点时还必须满足 `permission`。同一插件下的工作区仍可能不同，业务接口须独立校验请求目标和授权。

## 托管业务用户授权

插件可以注入 `ConsumerAccess`，启动时调用一次 `register(scope, directory)`。选择 `ConsumerAccess.IdentityScope.TENANT` 或 `ConsumerAccess.IdentityScope.BUSINESS` 声明标识归属。单人授权时，Core 调用目录的 `subject(tenantId, key)` 查询一名用户。主体不存在或不属于该租户时返回 `Optional.empty()`。有效结果提供稳定且不复用的标识、供人识别的显示文本和启用状态。标识为 1 至 128 个可见 ASCII 字符，区分大小写，不含空格。目录读取失败时抛出异常，避免把故障当成空目录。

授权托管和界面托管可以独立选择。使用自有界面时省略前端的 `consumerUsers`。使用 Core 的业务用户列表时，后端实现 `ConsumerProfiles`。插件通过 `fields()` 按展示顺序提供辅助列的列名和唯一字段键，自行决定哪些字段参与身份匹配。插件实现 `search`，按租户分页、排序并搜索所有展示字段。每行 `Profile` 提供标识、显示名称、启用状态和按列键组织的辅助信息。

前端通过 `BusinessPlugin.consumerUsers` 注册可选的 `create`、`edit`、`remove` 组件加载函数。Core 显示已注册的操作，空对象只启用列表和授权管理。多个操作可以共用一个组件。

插件对话框从 `MAT_DIALOG_DATA` 取得 `ConsumerFormContext`，其中包含打开时已翻译的操作标题 `title` 和当前租户 ID，编辑或删除时另有主体标识。插件自主加载实体、处理联动、校验并调用自己的接口。每次读写都要在服务端核验 `requireAdministrator(tenantId)` 和目标归属。对话框关闭时无需返回数据。Core 在关闭后刷新当前列表，插件负责提示操作结果。

普通资料变更无需通知。停用或恢复时，插件先校验管理员权限，在本地事务内持久化待通知状态，提交后调用 `ConsumerAccess.setEnabled(tenantId, key, enabled)`。失败时只重试最新状态，按用户串行投递。停用期间插件必须阻止访问，目录返回 `Subject.enabled=false`。Core 保留授权关系，恢复后按当前规则计算权限。租户管理员永久删除业务用户时，插件后端调用 `ConsumerAccess.retire(tenantId, key)` 清理该租户内的授权关系。调用可重试，注销后的标识不得复用。

客户端请求中，插件根据已验证会话确认主体存在、属于当前租户且仍启用，再以稳定标识调用 `resolve(tenantId, key)`。Core 不回查插件目录。没有授权记录时，`active` 为真且权限集合为空，插件仍可检查自己的业务范围。平台核验部署覆盖范围，返回授权状态和完整权限键。只有 `active` 为真时才能继续检查权限和业务范围。调用失败时拒绝受限操作。详见[业务用户授权设计](BUSINESS-USERS.zh.md)。

## 登记与打包

在业务模块的 `src/main/resources/META-INF/services/cc.tonyhook.davidia.core.plugin.BusinessPlugin` 中写入唯一声明类的全限定名。声明类提供公共无参构造器，只放静态登记信息。不要加 `@Component`。

沿用 [biz-example 的打包配置](../example/backend/biz-example/pom.xml)。`package-business` 把业务代码和运行库放进独立归档。[服务端 POM](../example/backend/example-server/pom.xml) 以 `runtime` 引入业务包并排除所有传递依赖。启动类只需 `@DavidiaHost`。平台路径或模块发生变化时，重新运行 `./use-platform`。运行 `./build` 或 `./launch` 完成打包。

默认保留私有 Spring。Example 可用 `-Ddavidia.framework.scope=provided` 借用同版本的 Web 框架。若其他依赖仍带入 Spring Core，打包会补齐私有框架，避免两套 Spring 混用。共享模式要求与宿主版本兼容。

## 启动和配置

声明类所在包及子包是组件和实体扫描范围。把启动类放在外面。保留业务的 `ApplicationRunner`、`ApplicationReadyEvent` 和 `@EnableScheduling`。定时任务可能早于 runner 执行，各副本独立调度。插件自行释放创建的资源。类加载器只隔离受信任的代码，JVM 全局状态仍然共享。

把 `app.server` 写入服务器上的 `conf/plugins/reading-room.yml`，代码仍用 `@Value("${app.server}")`。各插件可使用相同键。部署配置和密钥留在服务器。

## 业务数据库

Example 插件无需单独的业务库。宿主仍需配置 MySQL 和 Redis。按需引入 `spring-boot-starter-data-jpa`、数据库驱动、`spring-boot-starter-flyway` 和对应数据库的 Flyway 模块。首个迁移可放在 `src/main/resources/db/migration/V1__create_books.sql`。共享库时单独配置 `spring.flyway.table`。Redis 同样由插件引入自己的 starter。见[服务器配置](SERVER.zh.md#32-mysql-配置)。

## 后台页面

[业务包入口](../example/frontend/packages/biz-example/src/index.ts) 提供相对路由 `records` 和中英文翻译。[应用入口](../example/frontend/apps/admin-web/src/main.ts) 将业务包交给 `bootstrapAdmin`。宿主拼出 `/biz/example/records`，访问时才加载记录组件。

应用的 TypeScript 配置启用 `resolveJsonModule`。从应用自己的 `package.json` 导入 `dependencies`，传给 `bootstrapAdmin` 的第一个参数。第二个参数按菜单顺序列出包名与插件对象，如 `{ '@davidia/biz-example': example }`。所有 `@davidia/biz-*` 依赖都要登记。无业务插件的应用传入空对象。编译检查漏登项，启动时再次检查声明和插件标识，服务端打包时还会核对 Maven 依赖。

业务包通过 `@davidia/plugin-api` 使用平台契约。应用入口负责引入 `@davidia/admin`。共享 ESLint 配置在 `packages/biz-*/` 的 TypeScript 文件中检查静态导入、再导出和使用字符串字面量的动态导入。相对路径应留在本包内。服务端打包时会执行检查。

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
