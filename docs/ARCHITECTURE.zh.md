# 多租户、微信矩阵与插件化全栈平台架构设计文档

> **适用范围**：PC 管理后台、微信公众号 H5、微信小程序矩阵及统一后端微内核底座

---

## 1. 架构愿景与核心目标

本平台旨在将分散的 **RESTful 业务底座、微信公众号/小程序生态、多租户（Multi-Tenancy）与权限体系** 收敛至一个高内聚、低耦合的现代化工程底座中。

* **同源底座，乐高式按需裁剪**：多个独立业务模块共享同一套账号管理机制、租户、微信鉴权与前端基建；部署独立项目时，支持在**编译期**与**运行期**彻底裁剪掉无关业务的后端接口、数据库表结构及前端业务资源。
* **现代极简与强类型契约**：前后端严格遵循强类型规范，消除隐式黑盒与冗余中间层，最大化发挥 AI 辅助编码的精准度。
* **安全卫生的配置外置策略**：严格执行 12-Factor 配置分离原则，真实配置文件不入 Git 仓库，运行时通过可执行 JAR 同级目录外置覆盖。
* **原生无障碍与极致交互体验**：Web 端依托 Angular 22 Signals 与 Material 22 打造零延迟乐观更新体验；微信小程序采用原生 TypeScript + Tailwind CSS，保持轻量化与高视觉审美。

---

## 2. 技术栈基线与工程组织（Monorepo）

采用**单仓库 Monorepo** 管理前后端代码，实现接口变更的原子提交（Atomic Commits）；严格禁止使用 `git submodule`。

### 2.1 技术栈选型
* **构建与包管理**：后端采用 **Apache Maven 4.0**（配合 Maven Wrapper `.mvn/wrapper/` 统一版本）；前端采用 **`pnpm` Workspace**。
* **后端底座**：Java 25（虚拟线程开启） + **Spring Boot 4.2** + **Spring Session（无 Cookie Header 模式）** + **Spring Security** + **Flyway（多轨道独立迁移）**。
* **PC 管理后台 & 公众号 H5**：**Angular 22**（纯 Zoneless 模式 + Signals + `httpResource` + `linkedSignal`） + **Angular Material 22**（M3 语义化 CSS Variables + 明暗双色主题）。
* **微信小程序矩阵**：**微信小程序原生开发 + 严格 TypeScript** + **Tailwind CSS（`weapp-tailwindcss`）** + 极简自研视觉原语组件。

### 2.2 仓库目录规划
```text
davidia/
├── .github/workflows/             # 按路径过滤（backend/**, frontend/**）的独立 CI/CD 流水线
├── .gitignore                     # 全局忽略构建产物、依赖目录及真实 application*.yml
├── docs/                          # 架构与领域设计文档（本文件）
├── backend/                       # 后端模块化单体（Maven 4 多子项目）
│   ├── .mvn/wrapper/              # Maven Wrapper 统一构建版本
│   ├── pom.xml                    # 父 POM，统一管理 Spring Boot 4.2 BOM 与动态版本号
│   ├── platform-core/             # 微内核底座：多租户上下文、Session鉴权、微信登录、领域事件、WS推送
│   ├── biz-alpha/                 # 业务插件 A（独立实体、Flyway脚本、接口、可选默认配置）
│   ├── biz-beta/                  # 业务插件 B（独立实体、Flyway脚本、接口、可选默认配置）
│   └── platform-server/           # 最终部署启动壳（通过 Maven Profiles 按需组装插件 JAR）
└── frontend/                      # 前端工作区（pnpm workspace）
    ├── pnpm-workspace.yaml
    ├── apps/
    │   ├── admin-web/             # Angular 22 + Material 22（PC 后台 + 公众号 H5）
    │   ├── miniapp-alpha/         # 业务 A 的微信小程序（原生 TS + Tailwind）
    │   └── miniapp-beta/          # 业务 B 的微信小程序（原生 TS + Tailwind）
    └── packages/
        ├── shared-types/          # 全端共享的 DTO 接口、枚举与错误码契约
        ├── biz-alpha/             # Angular 22 后台插件 A（按需注册资源）
        └── biz-beta/              # Angular 22 后台插件 B（按需注册资源）
```

### 2.3 Git 提交与分支规范
* **主干开发（Trunk-Based）**：受保护 `main` 分支保持随时可编译部署；功能开发使用短生命周期 `feat/*` 或 `fix/*` 分支，合并后即删。
* **作用域提交（Conventional Commits）**：按影响范围标注 Scope，例如 `feat(backend):`、`feat(shared):`、`feat(admin):`、`fix(miniapp):`、`chore(repo):`。

### 2.4 插件身份与命名空间

插件是能力的交付单位，业务域组织这些能力并决定访问入口，租户是签约、结算和数据隔离单位。三者各有独立标识。一个业务域可以组合多个插件，同一插件也可以服务多个业务域。更换域名或切换租户都不改变插件身份。禁止从域名前缀推导 Slug、从 Slug 推导业务域，或将插件所有权当作租户数据访问权。

#### 自描述、发现与接纳

1. **插件声明**。每个插件携带自己的 `descriptor`（稳定的 `slug`、展示名 `name`、版本 `version`）和 `resources`（申请注册的资源）。业务插件按相同的 Slug 成对交付前后端。每端自行选择提供哪些资源。
2. **宿主发现**。Maven Profile 决定部署范围，构建脚本将选中的业务模块传给 pnpm。启动时，Spring 发现 `BusinessPlugin` Bean，Angular 宿主读取选中包的默认导出。宿主无需维护所有插件的身份清单或入口类名。
3. **核心检查**。Slug 由 1 至 32 个小写 ASCII 字母、数字和连字符组成，以字母开头，连字符只能分隔非空片段。保留 `core`、`platform`、`iam`、`tenant` 和 `flyway`。每端独立校验描述、当前装配范围内的 Slug 唯一性及所支持的资源。冲突时拒绝启动，避免覆盖已有注册。

校验范围限于各自装配的插件。未安装插件的名称保留、跨部署所有权和发布者验证留给未来的发布管理系统。自述身份不能证明发布者身份。

| 用途 | `example` 的命名约定 |
| --- | --- |
| Slug、Maven Profile | `example` |
| Maven Artifact、前端工作区包 | `biz-example`、`@davidia/biz-example` |
| 管理后台路由、权限点 | `/biz/example/records`、`example:record:read` |
| API、翻译键、缓存键（约定） | `/api/example/records`、`plugins.example.records.heading`、`example:…` |
| 数据表、迁移历史表（约定） | `example_record`、`flyway_history_example` |

迁移目录名和 SQL 标识符将 Slug 中的连字符转换为下划线。原始 Slug 禁用下划线。例如 `test-charts` 使用 `db/migration/test_charts` 和 `flyway_history_test_charts`。

---

## 3. 后端架构设计（Spring Boot 4.2 & Maven 4）

### 3.1 Maven 4.0 多子项目（Subprojects）构建规范
充分利用 Apache Maven 4.0 的现代化特性治理多模块工程：
* **子项目语义对齐**：父 `pom.xml` 使用 `<subprojects>`（替代旧版 `<modules>`）声明子项目，避免与 Java JPMS 模块概念混淆；支持子项目自动扫描发现。
* **父坐标自动推断（Parent Inference）**：子项目的 `<parent>` 声明无需重复硬编码 `groupId`、`artifactId` 和 `version`，自动向上继承对齐，消除版本维护冗余。
* **原生动态版本管理**：原生内置 Build POM 与 Consumer POM 分离机制，直接使用 `${revision}` 管理全工程统一版本号，彻底告别繁琐的 `flatten-maven-plugin`。
* **树形并行生命周期（Tree-based Lifecycle）**：利用 Maven 4 树形调度引擎实现跨子项目高度并行编译，大幅缩短多模块打包耗时。
* **平滑升级路径**：若初始使用 Maven 3.9.x 兼容语法（`modelVersion 4.0.0`），升级至 Maven 4.0 后可直接运行官方 `mvnup` 工具一键迁移至 `modelVersion 4.1.0`。

### 3.2 后端插件装配（`platform-server`）

#### 模块职责

即使没有安装任何业务插件，平台也必须能启动、迁移核心数据、初始化管理员并完成登录、查询当前用户和退出。判断代码归属时，先看移除所有业务插件后谁仍需负责这项行为。

| 模块 | 职责 | 示例 |
| --- | --- | --- |
| `platform-core`（必选） | 提供核心功能及其控制器、配置和扩展契约，不依赖具体业务插件 | `ApiSecurity`、`CurrentUserController`、`CoreMigrationConfiguration`、`BusinessPlugin` |
| `platform-server` | 启动应用，选择模块和可替换的基础设施实现 | `DavidiaApplication`、MySQL 驱动、Flyway 的 MySQL 适配器、Redis 会话存储 |
| `biz-*`（可选） | 实现业务功能，通过核心契约声明所需能力 | `ExamplePlugin` 声明示例插件的权限点 |

例如，会话标识如何从请求头读取由核心统一规定，具体使用哪种会话存储由部署选择。更换存储实现不应改变认证规则。

当前通过 Maven Profile 和 Spring 启动扫描装配插件，变更插件组合需要重新构建部署。部署后在线安装属于未来演进方向，还需要解决运行期注册、卸载和权限更新。核心功能的可用性应独立于插件生命周期。

#### 构建时选择插件

`platform-server/pom.xml` 默认引入 `platform-core` 和运行平台所需的基础依赖。每个可选业务模块通过独立的 Maven Profile 声明依赖。在 `backend/` 下执行以下命令。

| 构建目标 | 命令 |
| --- | --- |
| 仅平台 | `./mvnw -pl platform-server -am package` |
| 平台和示例插件 | `./mvnw -pl platform-server -am -Pexample package` |

`example` 是 Profile 名，激活后将 `biz-example` 加入启动模块的依赖。多个已定义的 Profile 可用逗号分隔。

#### 启动时发现组件

`DavidiaApplication` 从 `com.addavidia.platform` 根包扫描 Spring 组件。每个后端插件提供一个 `BusinessPlugin` 入口 Bean。`descriptor()` 返回 `PluginDescriptor`，`resources()` 默认返回空列表。Spring 将发现的入口注入核心的 `PluginRegistry`。核心按 `PluginResource` 的具体类型检查资源，全部通过后发布只读的注册结果。没有业务插件时，两个集合均为空。

新增平台资源时，在核心定义新的 `PluginResource` 类型及其处理逻辑。Controller、Service 和事件监听器继续由 Spring 原生机制注册。

插件还可以携带非敏感默认配置，例如通过 `spring.config.import=optional:classpath:application-example.defaults.yml` 导入。缺少该文件时，应用仍可启动。将内存中的权限字典同步到 `iam_permission` 属于后续规划。

### 3.3 外置配置与零泄露安全规范（`application.yml`）
严格执行配置文件与代码仓库彻底隔离，无需引入重型配置中心即可实现高安全性与环境解耦：
1. **Git 仓库绝对隔离**：根目录 `.gitignore` 严格忽略所有真实 `application*.yml` 与 `application*.properties` 文件，仅放行脱敏模板 `application.example.yml` 入库。
2. **同级目录外置覆盖机制**：利用 Spring Boot 原生最高优先级外部配置加载规则，生产部署时将真实 `application.yml`（含数据库密码、Redis 密钥、微信 `AppSecret`）直接放置在 `davidia.jar` 的**同一目录（或 `./config/` 子目录）**下：
   ```text
   /opt/deploy/alpha-app/
   ├── davidia.jar                # 编译好的可执行 JAR 包
   └── application.yml            # 运维外置维护的真实配置（自动覆盖内部默认值）
   ```
3. **启动自检兜底**：在启动引导阶段检查核心数据源配置是否已由外部文件注入，若缺失则输出清晰的中文提示引导参考 `application.example.yml` 创建外部配置。

### 3.4 严格语义化的 RESTful API 契约
* **查询（`GET`）**：用于列表分页与按 ID 查详情，查询参数统一映射为不可变 Java `record`，天然对接前端 `httpResource`。
* **新增（`POST`）**：用于创建资源，成功后返回 `201 Created` 及新实体 DTO。
* **全量编辑（`PUT`）**：用于完整编辑弹窗表单，提交完整资源对象覆盖更新。
* **局部变更（`PATCH`）**：用于高频快捷动作（如启用/禁用状态切换、行内改名、转移 Owner）。采用**语义化子路径 + 专属紧凑 `record`**（如 `@PatchMapping("/{id}/status")` 搭配 `record UpdateStatusRequest(@NotNull Boolean active) {}`）。
* **删除（`DELETE`）**：返回 `204 No Content`。
* **统一错误响应**：全局开启 `spring.mvc.problemdetails.enabled=true`（RFC 9457），所有业务校验与权限异常均输出标准 `ProblemDetail` JSON 格式。

### 3.5 管理后台入口与会话（Spring Session）

当前支持全局管理员和业务域管理员按域名登录。租户成员登录和工作区切换仍在规划中。

全局后台和各业务后台使用不同域名。服务端根据已配置的域名映射确定入口，校验会话所属业务域。全局后台只允许全局管理员登录，无需选择租户。业务后台分别校验业务域管理资格和租户成员资格。多个域名可以共用一套部署。

#### 管理职责

- `GLOBAL_ADMIN` 负责平台 IT 管理，创建、配置和停用业务域。创建时在同一事务内开通首位 `BIZ_ADMIN`。平台角色不授予租户管理权。
- `BIZ_ADMIN` 负责本域运营，管理本域租户的创建、查询、编辑和启停。授权绑定业务域，独立于 `tenant_member`。即使域内尚无租户，也能进入运营页面创建首个租户。服务端从会话确定业务域，按域限定租户查询和更新。
- 两种角色均不自动授予租户内部业务数据访问权。进入租户工作区仍须有效成员资格，并按租户内权限和数据范围授权。

* **会话上下文**：Spring Session 在服务端保存登录状态，客户端持有不透明的会话标识。业务域运营会话关联账号和业务域，无需活跃租户。进入租户工作区后再关联活跃租户，并记录当前成员的权限、数据范围和租户已开通的功能。微信入口还需记录当前 OpenID。
* **全端统一传输**：PC 后台（Angular 22）、公众号 H5 与微信小程序统一通过 HTTP Header **`Authorization: Bearer <token>`** 传递会话令牌；微信端额外携带 **`X-Wechat-AppId`** 标识物理入口。
* **会话更新**：账号状态、成员资格或权限变化时，服务端更新或失效相关会话。

### 3.6 租户、成员关系与微信登录

#### 租户边界

一个普通账号（`iam_user`）可以在所属业务域的多个租户中拥有独立的成员身份（`tenant_member`）。每个租户独立签约、订阅和结算，分别管理成员、权限和业务数据。

例如，甲、乙、丁三家公司使用同一业务。张三在甲、乙两家公司担任管理员，登录后只能看到和切换甲、乙两个租户。即使提交丁公司的租户 ID，服务端也应拒绝访问。甲公司的合作伙伴不会因张三同时管理乙公司而获得乙公司的权限。

共同股东或管理员不产生租户上下级关系。当前不建模集团或父子租户。未来若需要汇总报表，可按单独授权的租户范围聚合数据。

#### 活跃租户选择与切换（规划）

1. 进入租户工作区时，服务端仅列出该用户在当前业务域内具有有效成员身份的租户。没有可用租户时，拒绝进入租户工作区。
2. 按用户和业务域分别记住上次活跃租户。仍有权限时自动恢复；只有一个可用租户时自动进入。首次登录或上次选择失效且有多个候选时，由用户选择。
3. 每次切换前，服务端重新校验目标租户所属业务域和成员资格。校验通过后，按新成员身份重新计算角色、权限和数据范围，并加载目标租户的订阅。局部资源管理员只能管理获授权的资源（见第 3.7 节）。

#### 核心数据表划分
* **账号层（`iam_`）**：
  * `iam_user`：普通账号限定在一个业务域内，全局管理员独立。目标模型中 `primary_phone` 可空、可重复。
  * `iam_user_wechat`：有效登录凭证按 `(biz_id, app_id, open_id)` 唯一，UnionID 可选记录。
  * `iam_permission`（规划）：持久化权限字典，键格式为 `slug:资源:动作`。
* **租户空间层（`tenant_`）**：
  * `tenant_info`：租户基础信息。
  * `wechat_app`：微信应用路由表（`app_id -> tenant_id` 唯一映射，解决微信入口租户识别）。
  * `tenant_feature`：租户订阅的业务插件开关（`tenant_id`, `feature_code`, `enabled`）。
  * `tenant_member`：账号在某租户下的成员档案（后台强配归属关系）。
  * `tenant_role` / `tenant_role_permission` / `tenant_member_role`：租户级角色定义与成员直接赋权。
  * `tenant_group` / `tenant_group_member` / `tenant_group_role`：租户内树形用户组/部门及按组继承角色。

#### 微信登录边界（规划）

仅凭当前业务域和经服务端验证的 AppID、OpenID 查找微信账号。手机号和 UnionID 均不参与关联。

### 3.7 权限双重防线（RBAC + 用户组 + DataScope）

**插件声明权限点，核心分配命名空间。** 示例插件通过 `resources()` 返回 `List.of(new PermissionResource("record:read"))`。核心用校验后的 Slug 生成 `example:record:read`。不同插件可以声明相同的相对键。同一插件重复声明、传入完整权限键或角色名都会使启动失败。

**登记与授权分开。** 当前权限字典只驻留内存。当前内置角色为 `GLOBAL_ADMIN` 和 `BIZ_ADMIN`。插件登记不自动授予这两个角色任何插件权限，也不会自动保护接口。插件只引用自己的权限点，跨模块通过显式契约协作。共享 JVM 中的模块边界依赖受信代码和评审，无法隔离恶意插件。

以下为授权设计目标。插件通过平台契约声明操作所需的权限、订阅和资源范围。核心结合当前身份、业务域和租户上下文执行检查。插件不得注册替代全局认证规则的过滤链，也不得调整其他模块的访问规则。

* **第一道防线（功能权限门禁）**：用户最终权限 = 直接绑定角色权限 ∪ 所属用户组继承角色权限。后端通过 `@PreAuthorize("hasAuthority('beta:record:delete')")` 拦截接口；租户功能模块通过 `@RequiresFeature("BIZ_BETA")` 拦截未订阅租户。
* **第二道防线（行级数据权限 `DataScope`）**：所有业务表统一包含 `tenant_id`、`owner_id`、`owner_group_id` 字段。角色配置四级数据范围（`ALL` 全租户、`GROUP_AND_SUB` 本组及子组、`GROUP_ONLY` 仅本组、`SELF_ONLY` 仅本人），查询自动追加 SQL 过滤，写操作前通过 `DataScopeGuard` 校验行级所有权；支持 `PATCH /{id}/owner` 转移所有权。

### 3.8 进程内领域事件总线与统一实时推送
* **Spring 领域事件总线**：`platform-core` 严禁反向依赖任何 `biz-*` 模块。跨模块联动统一通过 `ApplicationEventPublisher` 发布：
  * 需要原子提交的变更使用默认同步 **`@EventListener`**（与主事务同生共死，异常全量回滚）。
  * 外部通知与日志使用 **`@Async` + `@TransactionalEventListener(phase = AFTER_COMMIT)`**（事务提交后由虚拟线程异步执行）。
* **全端统一原生 WebSocket**：放弃维护双套推送协议，后端采用轻量级原生 `TextWebSocketHandler` 维护 `(tenantId, userId)` 会话连接池；业务事件触发后直接推送 JSON 消息，PC 端弹出 `MatSnackBar`，小程序端触发 `wx.showToast`。

### 3.9 后端分层与数据模型

**行为按职责分层，数据模型按语义复用。** 代码按业务领域组织。`platform-core` 承载认证、用户等公共能力，`biz-*` 承载各自业务，`platform-server` 负责启动和选择模块及基础设施适配器。小型领域可将相关类放在同一个包内，默认使用包级可见性。模块之间通过明确的公开契约协作。

#### 调用方向与事务

常规 HTTP 请求沿 `Controller → Service → Repository` 调用。以查询当前用户为例：

| 角色 | 职责 | 示例 |
| --- | --- | --- |
| Controller | 解析请求、读取认证身份、返回响应 | `CurrentUserController` 从 `Principal` 获取用户名 |
| Service | 执行业务规则、编排操作、划定事务边界 | `UserService` 提供当前用户资料，并实现 Spring Security 的 `UserDetailsService` |
| Repository | 用 `JdbcClient` 执行参数化 SQL，映射查询结果 | `UserRepository` 分别查询资料和登录凭据 |

启动任务可以自行编排流程并直接调用 Repository。例如 `AdminBootstrap` 在同一个事务中调用 `lockUninitializedAdmin()` 和 `updatePasswordHash()`，使 `SELECT … FOR UPDATE` 的行锁覆盖密码更新。SQL 和结果映射仍由 Repository 管理。

有独立调用契约或多种实现时再提取服务接口。只有底层数据操作具有独立职责时才拆出 DAO，例如多个聚合共享一组复杂的表访问逻辑。

#### 何时复用或拆分对象

优先用不可变的 Java `record` 表达只读数据。类名说明用途，专用于某一边界时可用 `Request`、`Response`、`Projection` 等后缀。判断是否复用时，检查字段含义、允许暴露的范围和未来修改的原因。

- **复用**：`GET /api/me` 只需要 `id`、`username`、`superAdmin` 和 `bizId`。Repository 返回的 `CurrentUserProfile` 可直接经 Service 传到 Controller，各层无需复制同一组字段。
- **拆分**：登录验证需要密码哈希，单独查询 `AdminCredentials`，仅供认证流程使用。若将来内部资料增加敏感字段或外部 API 独立演进，应在边界处显式映射到专用响应对象。

---

## 4. 数据库模块化与独立演进策略（Flyway）

为确保任意组合裁剪业务插件时数据库表结构零冲突，执行以下规范：
1. **表名命名空间硬隔离**：严禁使用通用词建表。底座表使用 `iam_` / `tenant_`；各插件强制使用专属前缀（如 `alpha_record`、`beta_record`）。
2. **多轨道独立 Flyway 迁移**。平台先迁移 Core，再按 Slug 排序执行所有已加载插件的迁移，与入口域名无关。插件在自己的目录（如 `classpath:db/migration/alpha/`）中提供 SQL 或 Java 迁移，按版本管理表结构和初始数据。平台为每个插件维护独立历史表（如 `flyway_history_alpha`）。停用插件不会清除数据或历史，重新加载时只执行待执行的版本。
3. **跨模块软关联**：业务表与底座表通过 ID 逻辑关联，业务插件之间严禁建立数据库物理外键或跨模块 `JOIN`。

---

## 5. 前端架构设计（Angular 22 & 微信小程序）

### 5.1 Angular 22（PC 后台 & 公众号 H5）
* **纯净现代基底**：彻底移除 `zone.js`，全量采用 Signals 驱动；沿用 Material 22 标准主题与 M3 语义化 CSS Variables（支持 Light/Dark 双色切换），杜绝 `::ng-deep`。
* **统一变更管理中心（`createOptimisticList`）**：
  * **查询读取（`GET`）**：使用 `httpResource` 绑定筛选与分页 Signal，参数变更自动取消在途旧请求。
  * **局部修改（`PATCH`）**：基于 `linkedSignal` 构建可写本地镜像，点击瞬间完成乐观更新，配合行级微转圈过渡态；底层结合 RxJS `groupBy(id) + switchMap`（开关类取消前任请求）或 `exhaustMap`（删除/提交类防连点）。一旦断网或后端报错，自动精准回滚该行快照并弹出具名归因的 `MatSnackBar`。
  * **分页增删刷新策略**：新增（`POST`）成功后重置至第 1 页并重载；删除（`DELETE`）成功后若当前页已空且非首页则自动回退一页并重载。

### 5.2 微信小程序矩阵（原生 TS + Tailwind CSS）
* **零第三方重型 UI 库**：摒弃传统组件库模板风，直接采用 **微信小程序原生 + 严格 TypeScript + `weapp-tailwindcss`**，仅沉淀 5～6 个高复用插槽化视觉原语（`ui-card`、`ui-button`、`ui-empty`、`ui-bottom-sheet`、`ui-form-field`）。
* **统一请求拦截器**：自动注入 `Authorization: Bearer <token>` 与 `X-Wechat-AppId`，无缝接入后端租户解析与账号认证流程。

### 5.3 运行时翻译键

每个键表示一条能独立翻译的完整文案。采用英文 lowerCamelCase 段，按「归属 → 场景 → 用途 → 含义」组织，例如 `auth.login.errors.missingCredentials`。标题可以直接用 `auth.login.heading`。各语言采用相同的键集合；调整措辞、移动组件或拆分字典文件时保留键名。

- **归属**：平台功能使用领域名（如 `auth`、`account`），应用外壳使用 `shell`，业务插件使用 `plugins.<slug>`。插件自己维护文案。跨功能且含义、语气和修改理由都一致的文案才放入 `shared`。
- **场景与用途**：场景可以是流程、页面或领域概念，例如 `login`、`profile`、`roles`。表单标签、操作和错误分别使用 `fields`、`actions`、`errors`。登录输入框和账号详情各用自己的 `username` 键；跨页面的退出动作复用 `auth.session.actions.signOut`。
- **校验与错误**：根据触发条件选键。缺少登录凭据用 `auth.login.errors.missingCredentials`；通用字段提示“此项必填”若需要复用，可用 `shared.validation.errors.required`。后端错误码由前端结合操作场景映射；界面状态保存键与参数，渲染时按当前语言取值。
- **维护与审查**：同一改动补齐每种语言，整句带动态值时使用具名参数，数量变化按语言处理复数。新增键前检查同一归属与场景下是否已有相同意图的键。只有两个位置未来应当同步修改措辞时才共用一个键。

### 5.4 TypeScript 导入与对象排版规范

1. 按来源依次分组：Angular（含 Material 和 CDK）、其他外部依赖、仓库共享包（`@davidia/*`）、应用内别名、相对路径。省略空组，组间空一行。
2. 组内按模块路径自然排序，忽略大小写。纯类型导入也归入对应来源组。
3. 合并同一模块中可以合并的导入。命名成员先列运行时值，再列类型，各自按本地名称排序，忽略大小写。
4. 仅用作类型的成员显式标记为类型。整条声明都是类型时用 `import type`，混合时用 `import { Component, type OnInit }`。依赖注入等运行时使用的值保留普通导入。
5. 保持副作用导入（例如 `import './setup'`）的执行顺序，在其前后分别整理。
6. 在 `admin-web` 中，跨目录引用核心服务、共享组件和功能模块时使用 `@core/*`、`@shared/*`、`@features/*`。同目录文件使用 `./`。
7. TypeScript 对象字面量有两个及以上属性时，每个属性单独占一行，花括号与属性分行。单属性对象可写在一行。此规则不适用于解构和命名导入。
8. TypeScript 和 JavaScript 中的条件分支（`if`、`else if`、`else`）和循环（`for`、`while`、`do...while`）一律使用花括号，即使只有一条语句。

在 `frontend/` 运行 `pnpm format` 自动修复，运行 `pnpm format:check` 只检查。ESLint 依据 TypeScript 中的用法识别类型并检查对象换行和控制语句的花括号，Prettier 插件负责合并、分组、排序和排版。编辑器单独运行 Prettier 时只执行后一个步骤。

### 5.5 TypeScript 项目配置

在 `frontend/tsconfig.json` 中维护公共编译选项。新增应用或包时，将其配置加入根配置的 `references`，方便编辑器定位源码所属项目。各项目通过 `extends` 继承公共选项，自行声明源码范围、路径别名、运行环境类型库和框架选项。应用编译范围排除测试文件。

### 5.6 管理后台插件装配（`admin-web`）

#### 构建时选择插件

在 `frontend/` 下统一使用 pnpm，版本由 `package.json` 的 `packageManager` 指定。如果已安装 Corepack 但找不到 `pnpm` 命令，先运行一次 `corepack enable pnpm`。

- `pnpm install` 安装依赖，`pnpm test` 运行插件测试。
- `pnpm build` 或 `pnpm start` 默认只加载平台。
- `pnpm build --plugins=biz-example` 构建示例插件，开发时使用 `pnpm start --plugins=biz-example`。
- 多个已注册名称用英文逗号分隔。未知名称或空名称会在 Angular 启动前报错，重复名称只装配一次。

在 `packages/biz-<名称>` 创建工作区包，作为 `@davidia/biz-<名称>` 工作区依赖在 `apps/admin-web` 注册一次。页面与翻译由插件维护。按第 5.5 节登记 TypeScript 项目。

启动脚本在 Git 忽略的 `apps/admin-web/.generated/` 中生成静态导入。生产构建和开发服务使用独立清单。调整开发插件组合时重启开发服务。外壳或其他插件直接导入业务包会绕过裁剪。

#### 应用启动时注册资源

业务包默认导出一个 `BusinessPlugin` 对象。`resources` 数组只列出插件实际提供的资源。每项的 `type` 决定 `value` 的类型。插件可以只提供一种资源，也可以组合多种资源，无须为其他类型填写空值。

启动脚本仅生成选中包的静态导入和包名。应用启动时，宿主检查插件声明的 Slug 是否与包名一致，例如 `example` 对应 `@davidia/biz-example`。宿主按插件选择顺序和资源声明顺序，根据 `type` 调用对应的注册函数。当前支持 `routes` 和 `translations`。宿主为子路由添加 `biz/<slug>` 前缀，统一应用访问守卫，并将通配路由放在最后。例如 `records` 对应 `/biz/example/records`。

扩展时，在 `PluginResourceMap` 中声明资源类型及其值类型，并在宿主的 `resourceProviders` 中登记对应函数。已有插件和构建脚本无需修改。

#### 内置资源与自定义资源

两类资源都使用 Angular 依赖注入。宿主将注册函数返回的 Provider 加入 `ApplicationConfig.providers`。资源的区别在于谁定义注入令牌、谁读取数据。

| 资源 | 注入令牌 | 注册函数 | 消费者 |
| --- | --- | --- | --- |
| 路由（已实现） | Angular Router 的 `ROUTES` | `providePluginRoutes` | Angular Router |
| 词典 | 每份词典自己的注入令牌 | `providePluginTranslations` | 插件组件 |

`biz-example` 同时提供路由和词典。插件在入口处用 `defineTranslations` 创建词典，再把它作为 `translations` 资源的 `value` 交给宿主。

```typescript
export const translations = defineTranslations({
  en: {
    'records.empty': 'No example records yet.',
  },
  'zh-CN': {
    'records.empty': '暂无示例记录。',
  },
});
```

宿主检查各语言的键是否一致，并拒绝重复注册同一个令牌。每份词典的令牌独立，因此不同插件都可以使用 `records.empty`，无需手写 Slug 前缀。平台词典由核心维护，插件词典不会合并进平台词典。

组件通过 `readonly text = injectTranslations(translations)` 获取当前语言的词典，在模板中使用 `{{ text()['records.empty'] }}`。宿主提供的 Signal 跟随 `activeLanguage` 更新。TypeScript 根据英文词典检查键名，插件还可以用 `ErrorKey<typeof translations.messages.en>` 从自己的词典中筛选错误文案键。
#### Core 公共资源与业务域

Core 始终加载，无需参加业务插件发现。它与插件复用词典定义、注册及注入机制。例如，Core 注册公共请求错误词典，通过 `plugin-api` 的 `requestErrors` 提供错误识别和当前语言的文案。调用方先处理自己的业务情况，再用 `resolve(error)` 取得兜底文案键。平台无需逐项注册或解释业务 API 错误码。

当前不支持覆盖。将来只有 Core 明确开放的资源项才允许业务域定制。查找时先看当前业务域，未定义时直接使用 Core 默认值。其他业务域的定义和插件注册顺序均不参与选择。

---

## 6. 前后端插件裁剪与租户启用

### 6.1 构建期：确定部署范围

在 `backend/` 运行 Maven Wrapper 构建单个 `platform-server/target/davidia.jar`。构建机需要 JDK、Node.js 和 pnpm（或 Corepack）。运行 JAR 无需 Node.js。Core 和管理后台外壳始终打包。

| Maven 命令 | 后端业务依赖 | 自动执行的前端构建 |
| --- | --- | --- |
| `./mvnw package` | 无 | `pnpm build` |
| `./mvnw -Pexample package` | `biz-example` | `pnpm build --plugins=biz-example` |

在 `prepare-package` 阶段，Maven 将 `platform-server` 的运行时依赖树写入 `target/runtime-dependencies.json`。`package-admin-web.mjs` 从中提取同组的 `biz-*` 模块，检查管理后台是否声明了对应的 `@davidia/biz-*` 包，然后执行 `pnpm install --frozen-lockfile` 和前端构建。缺少配对包时构建失败。一个 Profile 可以选择多个业务模块。仅在前端注册的包不会自动进入部署产物。

Maven 将 `frontend/dist/admin-web/browser/` 同步到启动壳的 `target/classes/static/`，移除上次构建遗留的文件。后端接口统一放在 `/api` 和 `/api/**` 下，其他路径的 GET 和 HEAD 请求允许匿名访问。Spring MVC 优先匹配控制器和静态文件。仅当找不到资源，且 GET 或 HEAD 请求明确接受 `text/html` 时，才回退到 `index.html`，由 Angular 匹配页面路由。无论文件位于哪个目录，只要能根据扩展名识别媒体类型，文件缺失时就返回 404。独立开发仍可使用第 5.6 节的 pnpm 命令。

### 6.2 运行期：确定租户可用范围（规划）

同一套部署可以服务多个租户。租户只能启用已打包的功能，订阅变化无法补回构建时排除的代码。

- **后端**根据 `tenant_feature` 判断当前租户的订阅，由 `@RequiresFeature` 在接口调用时执行检查。
- **管理后台**根据 `AuthStore.enabledFeatures()` 决定显示哪些入口，并用 `canMatch` 阻止未开通功能的路由匹配和懒加载。

例如，部署包含 A、B 两个插件，而某租户只订阅 A。该租户看不到 B 的入口，即使直接请求 B 的接口，后端也会拒绝访问。
