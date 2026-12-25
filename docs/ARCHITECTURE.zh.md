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

### 2.2 仓库目录结构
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

校验范围限于各自装配的插件。未安装插件的名称保留、跨部署所有权和发布者验证由发布管理系统负责。自述身份不能证明发布者身份。

| 用途 | `example` 的命名约定 |
| --- | --- |
| Slug、Maven Profile | `example` |
| Maven Artifact、前端工作区包 | `biz-example`、`@davidia/biz-example` |
| 管理后台路由、权限点 | `/biz/example/records`、`example:record:read` |
| API、翻译键、缓存键（约定） | `/api/plugins/example/tenants/{tenantId}/records`、`plugins.example.records.heading`、`example:…` |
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

通过 Maven Profile 和 Spring 启动扫描装配插件，变更插件组合需要重新构建部署。在线安装需要运行期注册、卸载和权限更新机制。核心功能的可用性应独立于插件生命周期。

#### 构建时选择插件

`platform-server/pom.xml` 默认引入 `platform-core` 和运行平台所需的基础依赖。每个可选业务模块通过独立的 Maven Profile 声明依赖。在 `backend/` 下执行以下命令。

| 构建目标 | 命令 |
| --- | --- |
| 仅平台 | `./mvnw -pl platform-server -am package` |
| 平台和示例插件 | `./mvnw -pl platform-server -am -Pexample package` |

`example` 是 Profile 名，激活后将 `biz-example` 加入启动模块的依赖。多个已定义的 Profile 可用逗号分隔。

#### 启动时发现组件

`DavidiaApplication` 从 `com.addavidia.platform` 根包扫描 Spring 组件。每个后端插件提供一个 `BusinessPlugin` 入口 Bean。`descriptor()` 返回 `PluginDescriptor`，`resources()` 默认返回空列表。Spring 将发现的入口注入核心的 `PluginRegistry`。核心按 `PluginResource` 的具体类型检查资源，全部通过后发布只读的注册结果。没有业务插件时，两个集合均为空。

宿主为插件路由添加 `/api/plugins/{slug}/tenants/{tenantId}` 前缀。插件的 `@TenantRestController` 放在 `BusinessPlugin` 入口类所在包或其子包中，只声明业务路径，例如 `/records`。入口包必须位于 `com.addavidia.platform` 下，不能占用 `core` 包，也不能与其他插件包相同或互相嵌套。

每个接口方法必须且只能声明 `@MemberOnly` 或 `@RequirePermission("example:record:read")` 之一。插件使用普通控制器、遗漏或重复声明访问策略、引用本插件未注册的权限键，都会导致启动失败。每次请求都要校验会话中的当前租户、有效成员资格和插件启用状态。`@MemberOnly` 无需套餐或角色，`@RequirePermission` 还要校验成员的有效权限。方法省略 `TenantScope` 参数时，宿主仍执行相同的校验。

`@davidia/plugin-api/api` 提供纯 TypeScript 工厂 `createPluginApi({ slug, baseUrl, tenantId })`。Angular 宿主通过路由级的 `pluginApi` 注入实例。其他客户端可以直接调用工厂，以可选的 `baseUrl` 指定服务的绝对地址。例如，`api.tenant('/records')` 生成路径 `/api/plugins/{slug}/tenants/{tenantId}/records`。实例绑定创建时的租户，切换租户需创建新实例。未提供租户时调用 `tenant()` 会抛出异常。查询参数、认证和网络请求由客户端处理。

新增平台资源时，在核心定义新的 `PluginResource` 类型及其处理逻辑。Controller、Service 和事件监听器继续由 Spring 原生机制注册。

插件还可以携带非敏感默认配置，例如通过 `spring.config.import=optional:classpath:application-example.defaults.yml` 导入。缺少该文件时，应用仍可启动。权限字典仅驻留内存。套餐和角色直接引用完整权限键（`slug:资源:动作`，含插件标识和分隔符最多 255 个 ASCII 字符）。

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

业务域（含主入口域名）、租户、插件绑定、套餐、租户角色、应用和客户端的整体编辑须提交读取时的 `version`。未绑定的插件版本为 `null`，仅允许首次创建。服务端在同一事务内按归属和版本更新主记录、递增版本并保存关联集合。版本过期返回 `409 Conflict`（`code=staleVersion`），客户端提示刷新，不自动重试。只读报表和独立的密钥替换不参与编辑版本校验。`session_version` 单独控制会话失效。

### 3.5 管理后台入口与会话（Spring Session）

启用的后台账号从各自入口登录，无需角色或成员资格。仅有消费者身份无法进入管理后台。

全局后台和各业务后台使用不同域名。服务端根据已配置的域名映射确定入口，校验会话所属业务域。全局管理操作要求全局管理员角色。业务后台分别校验业务域管理资格和租户成员资格。多个域名可以共用一套部署。

每次访问受保护的 API 时，入口校验通过一次查询确认访问资格并加载当前平台角色。Spring Security 使用仅对本次请求有效的安全上下文执行授权。授予或撤销角色从下一次请求生效，无需改写会话。撤销业务域管理员角色后，有效租户成员仍可使用自己的工作区。

#### 管理职责

- `GLOBAL_ADMIN` 负责平台 IT 管理，创建、配置和停用业务域。创建时在同一事务内开通首位 `BIZ_ADMIN`。平台角色不授予租户管理权。
- `BIZ_ADMIN` 负责本域运营，管理本域租户的创建、查询、编辑和启停。授权绑定业务域，独立于 `tenant_member`。即使域内尚无租户，也能进入运营页面创建首个租户。服务端从会话确定业务域，按域限定租户查询和更新。
- 两种角色均不自动授予租户内部业务数据访问权。进入租户工作区仍须有效成员资格，并按租户内权限和数据范围授权。

* **会话上下文**：Spring Session 在服务端保存登录状态，客户端持有不透明的会话标识。业务域运营会话关联账号和业务域，无需活跃租户。进入租户工作区后关联活跃租户和成员。服务端在每次受保护请求中校验当前授权，撤权在下一次请求生效。
* **会话更新**：会话保存账号登录时的 `iam_user.session_version`。改密、重置密码或账号启停会递增该值，旧会话永久失效。业务域或租户停用只暂停访问。域名按当前绑定的命名空间校验。同一命名空间启用新域名或恢复原域名后，仍有效的令牌可以继续使用。成员和权限变更在下一次请求时生效。

### 3.6 租户、成员关系与微信登录

#### 租户边界

一个普通账号（`iam_user`）可以在所属业务域的多个租户中拥有独立的成员身份（`tenant_member`）。每个租户独立签约、订阅和结算，分别管理成员、权限和业务数据。

例如，甲、乙、丁三家公司使用同一业务。张三在甲、乙两家公司担任管理员，登录后只能看到和切换甲、乙两个租户。即使提交丁公司的租户 ID，服务端也应拒绝访问。甲公司的合作伙伴不会因张三同时管理乙公司而获得乙公司的权限。

共同股东或管理员不产生租户上下级关系。租户之间没有集团或父子层级。若需要汇总报表，可按单独授权的租户范围聚合数据。

#### 活跃租户选择与切换

`GET /api/me/tenants` 按租户 ID 升序返回当前账号在本域可进入的租户（`id`、`name`）。单独拥有 `BIZ_ADMIN` 不会扩展结果。没有可用租户时返回空列表。`GET /api/tenants` 仍由业务域管理员使用。

工作区按以下规则选择和切换租户。

1. 进入租户工作区时，服务端仅列出该用户在当前业务域内具有有效成员身份的租户。没有可用租户时，拒绝进入租户工作区。
2. 按用户和业务域分别记住上次活跃租户。仍有权限时自动恢复；只有一个可用租户时自动进入。首次登录或上次选择失效时，按租户 ID 升序进入首个可用租户并记住选择。
3. 每次切换前，服务端重新校验目标租户所属业务域和成员资格。校验通过后，按新成员身份重新计算角色、权限和数据范围，并加载目标租户获授的套餐。局部资源管理员只能管理获授权的资源（见第 3.7 节）。

#### 核心数据模型
* **账号层（`iam_`）**：
  * `iam_user`：普通账号限定在一个业务域内，全局管理员独立。如需记录联系手机号，该字段可空、可重复。
* **平台授权**：
  * `platform_role_grant`：按账号授予平台预定义的 `GLOBAL_ADMIN`、`BIZ_ADMIN` 等角色。
* **业务域层（`biz_`）**：
  * `biz_plugin`：业务域启用的插件及展示顺序。
  * `biz_package` / `biz_package_permission`：业务域定义套餐，每个套餐关联一组完整权限键，可跨插件组合。
* **租户空间层（`tenant_`）**：
  * `tenant_info`：租户通过 `namespace_id` 归属一个业务命名空间，业务域由该命名空间确定。
  * `tenant_app`：租户内独立运营的产品，名称在租户内唯一。
  * `app_client`：产品访问端。同一应用可有多个同类客户端，名称在该应用同类型内唯一。
  * `wechat_client`：与客户端共享主键，微信 AppID 全局唯一，密钥只保存密文。
  * `tenant_package_grant`：租户获授的本域套餐，可以有零个或多个。
  * `tenant_member`：账号在某租户下的成员档案（后台强配归属关系）。
  * `tenant_platform_role_grant`：按成员授予平台预定义的租户角色，使用角色代码。
  * `tenant_role` / `tenant_role_permission` / `tenant_role_grant`：租户自定义业务角色、权限组成和按角色 ID 对成员的授权。角色名在租户内唯一。
  * `tenant_group` / `tenant_group_member` / `tenant_group_role`：租户内树形用户组/部门及按组继承角色。

#### 应用管理与访问边界

当前工作区的 `TENANT_ADMIN` 在「应用管理」中维护产品及其客户端。每次操作都校验有效成员、角色和完整归属关系，无须业务套餐或插件。客户端必须归属应用。后台在 `/api/tenants/{tenantId}/apps` 管理应用，在应用下通过 `clients` 查询和维护客户端，通过 `wechat-clients` 登记微信客户端和更新密钥。

直连登记支持小程序、订阅号、服务号。管理员声明类型，可纠错。服务端在写事务外以普通模式调用微信 stable_token 验证凭证，成功后原子创建客户端和微信配置。AppID 和归属固定。密钥只写，替换失败保留原值。停用保留配置和名称，不提供删除和迁移。

业务域或租户停用会暂停应用访问，恢复后未过期的应用会话仍有效。后台账号的会话版本只影响后台。应用或客户端从启用转为停用时只递增本层会话版本，使该范围旧会话永久失效。改名、类型纠错和更新密钥均保留会话。

#### 控制面与数据面

**小程序源码属于 Plugin，小程序部署实例属于 App。** Biz 启用插件，Tenant 管理应用。插件可用同一套源码交付多个独立上架的客户端，按微信 AppID 配置品牌、外观和内容。跨客户端批量运营由插件显式提供。

Davidia 提供控制面，也可托管业务 API。插件可以把部分或全部数据面独立部署。匿名广告服务可以直接按 AppID 分发，无须平台内部 ID、网关、心跳或启动注册。依赖在线会话或微信服务的操作需要相应服务可用。原生 TypeScript SDK 只在调用时发请求，初始化不联网，不自动登录。

#### 宿主托管的小程序请求

宿主按插件归属挂载 `@AppRestController` 到 `/api/apps/plugins/{slug}`。微信适配层从 Referer 提取 AppID，仅用于定位。宿主校验客户端类型、客户端、应用、租户、业务域及该域插件的启用状态，提供 `AppScope(bizId, tenantId, appId)`。插件按此范围读写数据。请求自报的租户和 OpenID 不能作为依据。

微信是第一套外部平台公共能力。每个客户端复用一个线程安全的 `WechatService`，调用时读取当前配置。插件提交 wx.login 的临时 code，服务端交换 OpenID 和可选的 UnionID。插件决定是否登录，密钥和微信会话密钥留在服务端。会话边界见[身份设计](IDENTITY.zh.md)。

### 3.7 权限双重防线（RBAC + 用户组 + DataScope）

**插件声明权限点，核心分配命名空间。** 插件为每个权限点提供相对键、英文名称和简体中文名称。示例插件在 `resources()` 中声明了 `new PermissionResource("record:read", "Read records", "查看记录")` 等权限点。核心用校验后的 Slug 生成 `example:record:read`。不同插件可以声明相同的相对键。同一插件重复声明、传入完整权限键或角色名都会使启动失败。

**登记与授权分开。** 权限字典只驻留内存。账号级平台角色包括 `GLOBAL_ADMIN` 和 `BIZ_ADMIN`。插件登记不自动授予这两个角色任何插件权限，也不会自动保护接口。插件只引用自己的权限点，跨模块通过显式契约协作。共享 JVM 中的模块边界依赖受信代码和评审，无法隔离恶意插件。

插件声明操作需要的权限点，Core 负责校验成员、套餐和角色。插件不得替换全局认证规则或修改其他模块的访问规则。

#### 入口与管理权

每个 Biz 有一个主命名空间，可以有多个其他命名空间。每个命名空间对应一个入口。主命名空间随 Biz 创建，不单独删除，也能承载普通租户。Core 管理的业务域名和视觉资源指向主入口。

`BIZ_ADMIN` 只能在主入口登录并行使管理权。`GET /api/entries` 列出本域所有入口，包括尚无租户的入口。创建租户时只有一个入口就自动选定，有多个入口则必须指定本域的 `namespaceId`。编辑租户不会改变归属。成员关系要求账号与租户属于同一命名空间。套餐可跨本域命名空间授予，不能跨 Biz。

Core 通过 `/api/accounts` 管理自有账号。Biz 通过 `/api/entries/{namespaceId}/accounts` 管理本域指定入口的账号，主入口也须显式指定。租户通过 `/api/tenants/{tenantId}/members` 管理成员。入口管理接口用 `@PreAuthorize` 声明平台角色。租户内部管理接口用 `@RequireTenantRole` 声明租户角色，宿主在调用前核对目标租户、活跃工作区和当前成员角色。操作人权限以请求准入时为准，撤权从下一次请求生效。写操作仍须在锁内检查业务约束，例如保留最后一名有效管理员、确保邀请只能使用一次。

Core 为各业务域启用插件并指定显示顺序。套餐和角色编辑器按插件展示权限名称，保存完整权限键。已卸载插件的历史权限显示原键，允许移除。

开通租户时，系统在同一事务中创建租户、新建账号或选用同命名空间的有效 Biz 自有账号、创建首位成员，并授予租户内置角色 `TENANT_ADMIN`。用户名在所选命名空间内重复时，整笔操作回滚。新租户没有预设套餐，首位管理员没有预设业务角色。该角色通过 `tenant_platform_role_grant` 授予，限本租户管理成员、角色、授权和查看已开通能力。即使没有套餐，管理功能仍可用。管理员可显式为自己分配业务角色。上级管理员不会自动成为成员。

#### 租户业务操作

在当前业务域、租户和成员都有效的前提下，对同一个完整权限键求交集。

1. 部署中已登记该权限点，且所属插件在当前业务域启用。
2. 当前租户的有效套餐中，至少一个包含该权限点。
3. 当前成员在本租户的角色中，至少一个包含该权限点。通过用户组继承的角色也只在所属租户内合并。

`BIZ_ADMIN` 定义本域套餐并授予同域租户。租户可以同时获得多个套餐。新租户没有业务权限，默认套餐也需显式授予。`TENANT_ADMIN` 定义本租户的业务角色并授予同租户成员。每个成员可以分别拥有零个或多个平台预定义的租户角色和自定义业务角色。成员资格本身不需要角色。

每次鉴权实时计算租户套餐权限并集与成员业务角色权限并集的交集。套餐内容变化立即生效。平台管理角色不参与这个计算。新增角色权限时只能选择租户当前可用的权限点。失去套餐或插件后，已有配置保留，可查看、移除，恢复授权后重新生效。停用成员保留角色，撤权不删除账号。

#### 数据范围

授权检查只决定是否放行。通过后，宿主将已校验的 `bizId` 和 `tenantId` 绑定到请求，供插件通过 `TenantScope` 读取。租户业务查询和写入都限定业务域及租户，按记录 ID 访问同样适用。业务域公共资料按业务域隔离。消费者业务必须落到有效租户，自营业务也使用真实租户。

需要进一步限定行级权限时，再按角色和记录的 `owner_id`、`owner_group_id` 计算数据范围（`ALL`、`GROUP_AND_SUB`、`GROUP_ONLY`、`SELF_ONLY`）。写入前由 `DataScopeGuard` 校验归属，转移归属的 `PATCH /{id}/owner` 需独立授权。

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
| Controller | 解析请求、读取认证身份、返回响应 | `CurrentUserController` 读取账号身份和请求域名 |
| Service | 执行业务规则、编排操作、划定事务边界 | `EntryAccess` 校验账号与当前入口的关系并返回用户资料 |
| Repository | 用 `JdbcClient` 执行参数化 SQL，映射查询结果 | `UserRepository` 分别查询资料和登录凭据 |

管理页面的常规操作在 Service 中使用 `list`、`get`、`create`、`update`，登记微信客户端、替换密钥等独立操作保留业务动词。Repository 用 `findAll`、`findById` 查询，单条查询返回 `Optional`，由 Service 决定记录不存在时如何处理。请求和业务操作共用的 record 与对应资源放在一起，仅用于解包 HTTP 请求的 record 留在 Controller。

启动任务可以自行编排流程并直接调用 Repository。例如 `AdminBootstrap` 在同一个事务中调用 `lockUninitializedAdmin()` 和 `updatePasswordHash()`，使 `SELECT … FOR UPDATE` 的行锁覆盖密码更新。SQL 和结果映射仍由 Repository 管理。

有独立调用契约或多种实现时再提取服务接口。只有底层数据操作具有独立职责时才拆出 DAO，例如多个聚合共享一组复杂的表访问逻辑。

#### 何时复用或拆分对象

优先用不可变的 Java `record` 表达只读数据。类名说明用途，专用于某一边界时可用 `Request`、`Response`、`Projection` 等后缀。判断是否复用时，检查字段含义、允许暴露的范围和未来修改的原因。

- **复用**：`GET /api/me` 只需要 `userId`、`username`、`bizId`、`entryName` 和 `platformRoles`。Repository 返回的 `CurrentUserProfile` 可直接经 Service 传到 Controller，各层无需复制同一组字段。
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
* **按需请求**：微信运行环境提供 Referer。SDK 只向当前插件的宿主接口附带该实例持有的 Bearer 凭据。独立业务服务可直接使用原生请求。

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

管理页面按管理对象在 `features/` 下分目录。应用和客户端各自维护列表、编辑器、数据定义、样式和翻译。客户端页面通过类型引用使用应用定义，页面的上下级关系由路由表达。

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

启动脚本仅生成选中包的静态导入和包名。应用启动时，宿主检查插件声明的 Slug 是否与包名一致，例如 `example` 对应 `@davidia/biz-example`。宿主按插件选择顺序和资源声明顺序，根据 `type` 调用对应的注册函数。资源类型包括 `routes`、`menu` 和 `translations`。宿主为子路由添加 `biz/<slug>` 前缀，统一应用访问守卫，并将通配路由放在最后。例如 `records` 对应 `/biz/example/records`。

扩展时，在 `PluginResourceMap` 中声明资源类型及其值类型，并在宿主的 `resourceProviders` 中登记对应函数。已有插件和构建脚本无需修改。

#### 菜单归属和展示顺序

菜单与路由独立声明。开发者定义菜单 ID、名称、图标、目标和查询参数。同一路由可以有多个参数不同的入口，详情页也可以没有菜单。菜单可见性不授予数据访问权，服务端仍需独立授权。

Core 和每个插件分别拥有自己的菜单。完整标识为 `来源:局部ID`，来源为 `core` 或插件 Slug。同一来源内 ID 必须唯一，不同来源允许同名。整棵子树归一个来源所有，禁止跨来源追加、合并或覆盖。来源内部保持声明顺序，装配顺序不能改变所有权或语义。

业务域只能排列整个插件。Core 的 `biz_plugin` 以 `(biz_id, plugin_slug)` 标识绑定，使用插件声明中的稳定 Slug。只读取启用的绑定，按 `display_order` 升序排列，同序按 Slug 排列。间隔和并列均允许，切换部署组合不删除绑定。展示时仅采用已装配插件的声明，Core 入口在前。没有绑定的业务域仍可使用 Core 功能。这一顺序不影响插件加载或 Flyway 迁移顺序。业务域管理页面的职责限于维护插件绑定和顺序，租户不能重排菜单。

#### 内置资源与自定义资源

两类资源都使用 Angular 依赖注入。宿主将注册函数返回的 Provider 加入 `ApplicationConfig.providers`。资源的区别在于谁定义注入令牌、谁读取数据。

| 资源 | 注入令牌 | 注册函数 | 消费者 |
| --- | --- | --- | --- |
| 路由 | Angular Router 的 `ROUTES` | `providePluginRoutes` | Angular Router |
| 菜单 | `pluginMenus` | `providePluginMenu` | `Navigation` |
| 词典 | 每份词典自己的注入令牌 | `providePluginTranslations` | 插件组件 |

`biz-example` 同时提供路由、菜单和词典。插件在入口处用 `defineTranslations` 创建词典，再把它作为 `translations` 资源的 `value` 交给宿主。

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

业务域只能定制 Core 明确开放的资源项。查找时先看当前业务域，未定义时直接使用 Core 默认值。其他业务域的定义和插件注册顺序均不参与选择。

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

### 6.2 租户工作区与 Example

兼有业务域管理和租户成员资格的账号登录后优先进入业务域管理页面。该页面无需活跃租户，隐藏切换器。租户工作区只列出可访问的租户，只有一个时隐藏切换器。服务端返回当前成员的有效权限键。菜单与路由守卫按权限键判断可见性，后端对直接请求独立授权。切换时轮换会话，清空原租户的页面数据，拒绝上下文已过期的请求。

Example 以 `example.localhost` 上的 `admin` 账号演示同一成员在两个租户中的权限差异。示例迁移仅在默认示例域尚未绑定 Example 插件时预置这两个租户。两个租户都授予该成员 `TENANT_ADMIN`，业务权限由套餐与业务角色共同决定。

| 租户 | 套餐 | 业务角色 | 可用操作 |
| --- | --- | --- | --- |
| 湖畔工作室 | 基础包、增值包 | 运营、分析师 | 查看、新增和删除曲目，查看按音乐人汇总的报表 |
| 山谷电台 | 基础包 | 听众 | 仅查看本租户曲目。基础包包含新增权限，听众角色没有该权限 |

`POST /api/me/workspace/{tenantId}` 校验成员资格并返回按插件顺序排列的有效权限键。浏览器按业务域和账号记住选择。重试时保留目标租户。目标不可用时优先保留当前租户，当前租户也不可用时选择首个可访问租户。切换租户时使用响应中的新令牌重新加载当前页面，保留路由和查询参数。目标租户无权访问该页面时，进入首个可用业务菜单。没有可用菜单时显示空工作区，仍可切换到其他租户。界面在打开工作区时读取权限，每个业务请求独立检查当前授权。

插件声明 `/biz/example/records` 和 `/biz/example/report` 两个页面。菜单与路由分别要求 `example:record:read` 和 `example:report:read`。新增、删除按钮分别要求 `example:record:create` 和 `example:record:delete`。业务接口位于 `/api/plugins/example/tenants/{tenantId}` 下，服务端核对会话中的活跃租户，读写均按业务域和租户限定范围。

[示例 SQL](examples/tenant-records.sql) 可在 MySQL 8 中直接执行。数据仅在本次查询中存在。假设已验证业务域会话，示例将套餐授权和角色关联作为输入。每行 `passed` 应为 1。

| 场景 | 预期 |
| --- | --- |
| 账号 7 在甲、乙都有阅读角色，只有甲获授套餐 | 在甲只能读到记录 501，切换到乙后无入口，直接请求也拒绝 |
| 账号 8 在甲只有 `TENANT_ADMIN` | 可管理成员，不能读记录。显式授予阅读角色后才可读 |
| 成员停用、没有成员资格或业务域不匹配 | 拒绝访问，即使客户端仍有旧菜单 |

SQL 演示权限交集与数据隔离。集成测试应覆盖成员登录、切换后旧页面写入被拒绝、取消最后一个套餐后立即失权，以及恢复套餐授权后原角色重新生效。
