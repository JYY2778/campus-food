# 校园食光 · campus-food

面向校园场景的 **美食推荐、在线点餐、拼单约饭与社交互动** 平台，采用 Spring Cloud 微服务后端与 Vue 3 前端实现，覆盖 **学生、商家、管理员** 三类角色。

从发现美食到完成订单，再到评价、营销、内容审核与数据看板，项目打通了一条完整的校园餐饮业务闭环，适合作为 Java 微服务与前后端分离课程设计项目。

## 界面预览

| 首页 · 发现美食 | 美食详情与评价 |
|:---:|:---:|
| ![首页](./campus-food-web/screenshots/home.png) | ![美食详情](./campus-food-web/screenshots/food.png) |
| **拼单约饭** | **好友与聊天** |
| ![拼单约饭](./campus-food-web/screenshots/meals.png) | ![好友与聊天](./campus-food-web/screenshots/chat.png) |
| **商家菜品管理** | **管理端商家审核** |
| ![商家菜品管理](./campus-food-web/screenshots/merchant-foods.png) | ![管理端商家审核](./campus-food-web/screenshots/admin-merchants.png) |

更多页面截图见 [campus-food-web/screenshots](./campus-food-web/screenshots) 与 [前端说明](./campus-food-web/README.md)。

## 项目亮点

- **三角色一体化**：学生端、商家工作台、管理后台在同一套前端内按 `roleId` 分流，后端统一通过 JWT 与角色权限校验。
- **个性化美食推荐**：基于用户评价矩阵的协同过滤与小型 MLP 模型打分，结合口味标签、均分、销量等特征；冷启动时回退到口味规则或热门销量。
- **完整交易链路**：购物车、下单支付（课程演示 Mock 支付）、库存扣减、订单状态流转、退款回补、营销优惠与活动效果统计。
- **校园社交与拼单**：好友申请、好友动态、私聊/群聊、消息撤回、未读角标、拼单报名/退出/取消/反馈。
- **站内信与提醒中心**：订单状态、优惠活动、好友动态等消息统一进入消息中心，支持未读角标、按类型筛选和已读处理。
- **商家经营工具**：店铺与菜品管理、商家订单处理、订单统计、评价回复、营销活动创建与下线。
- **管理端运营看板**：用户/商家/订单总览、新增与活跃趋势、留存、商家排行、分类销量、登录日志及 CSV 导出。
- **微服务工程实践**：Eureka 注册发现、Spring Cloud Gateway 网关、OpenFeign 调用、Resilience4j 熔断降级、Redis 缓存、MongoDB 消息存储、内部服务鉴权。

## 功能一览

### 学生 / 普通用户

| 模块 | 功能 |
|---|---|
| 账号 | 手机号或邮箱注册、验证码校验、密码登录、第三方登录（课程模拟）、个人资料与头像 |
| 发现美食 | 首页轮播与公告、优惠活动、分类/区域筛选、关键词搜索、分页、个性化推荐、浏览历史 |
| 美食互动 | 美食详情、评分评价、带图评价、点赞、用户/商家回复、收藏 |
| 购物车与订单 | 加购、修改数量、移除、清空、按店结算、一键买单、下单 Mock 支付、订单列表与筛选、订单详情 |
| 拼单约饭 | 发起拼单、报名、退出、取消、移出成员、成员列表、活动反馈、报名中/已满/已截止状态 |
| 社交 | 好友申请与处理、好友列表、删除好友、拉黑/解除拉黑、好友动态、公开资料、点赞/回复 |
| 消息 | 私聊、群聊、表情/图片消息、消息撤回、会话列表、好友/聊天未读、站内信消息中心、提醒开关 |

### 商家

| 模块 | 功能 |
|---|---|
| 店铺 | 提交入驻申请、查看审核状态、维护店铺资料、查看我的店铺 |
| 菜品 | 新增/编辑/上下架/删除菜品、库存与价格维护、查看评价、回复评价 |
| 订单 | 查看本店订单、接单、取消/拒单、完成订单、多店铺订单汇总、自动刷新提醒 |
| 统计 | 订单汇总、待处理数、每日订单/实付趋势、分类销量、热销菜品排行 |
| 营销 | 创建/编辑/下线折扣、满减、团购活动，查看活动效果统计 |

### 管理员

| 模块 | 功能 |
|---|---|
| 商家管理 | 查看待审核店铺、审核通过/驳回、直接创建店铺 |
| 用户管理 | 关键词/状态筛选、分页、封禁与恢复账号（拦截旧 Token 继续访问） |
| 内容治理 | 审核用户评价、回复、动态等内容，支持通过/驳回及状态联动 |
| 平台运营 | 发布平台公告、首页推荐位/轮播、查看登录日志 |
| 数据看板 | 用户增长与活跃、订单与实付趋势、留存、商家实付排行、分类销量、CSV 日报导出 |

## 技术栈

| 层次 | 主要技术 |
|---|---|
| 后端基础 | Java 17、Spring Boot 4.1.1、Spring Cloud 2025.1.2、Maven 多模块 |
| 微服务治理 | Eureka、Spring Cloud Gateway、OpenFeign、Spring Cloud LoadBalancer、Resilience4j |
| 持久化 / 缓存 | MyBatis（XML Mapper）、MySQL 8、Redis、MongoDB、HikariCP |
| 安全与鉴权 | JWT（JJWT）、BCrypt、角色权限校验、服务间 `X-Internal-Token` 鉴权 |
| 前端 | Vue 3.5、TypeScript 5.9、Vite 6、Element Plus、Pinia、Vue Router、Axios、ECharts |
| 辅助能力 | Lombok、Bean Validation、Spring Boot Actuator、Apache Commons、Brevo（验证码/邮箱短信，可选） |

## 系统架构

```mermaid
flowchart LR
    Web["campus-food-web<br/>Vue 3 + Element Plus + ECharts"]
    Gateway["api-gateway :8080"]
    Eureka["eureka-server :8761"]
    User["user-service :8081"]
    Food["food-service :8082"]
    Merchant["merchant-service :8083"]
    Social["social-service :8084"]
    Order["order-service :8085"]
    MySQL[(MySQL :3306<br/>campus_food)]
    Redis[(Redis :6379)]
    Mongo[(MongoDB :27017<br/>campus_food_chat)]

    Web -->|API 请求 :8080| Gateway
    Gateway --> User
    Gateway --> Food
    Gateway --> Merchant
    Gateway --> Social
    Gateway --> Order
    User -.->|注册/发现| Eureka
    Food -.->|注册/发现| Eureka
    Merchant -.->|注册/发现| Eureka
    Social -.->|注册/发现| Eureka
    Order -.->|注册/发现| Eureka
    Gateway -.->|发现| Eureka
    User --> MySQL
    Food --> MySQL
    Merchant --> MySQL
    Social --> MySQL
    Order --> MySQL
    User --> Redis
    Food --> Redis
    Social --> Redis
    Order --> Redis
    Social --> Mongo
```

### 网关路由

| 请求前缀 | 目标服务 |
|---|---|
| `/auth/**`、`/user/**`、`/uploads/**` | `user-service` |
| `/food/**` | `food-service` |
| `/merchant/**`、`/admin/**` | `merchant-service` |
| `/social/**` | `social-service` |
| `/order/**` | `order-service` |

前端开发服务器运行在 `http://localhost:5173`，代码中以 `/api` 开头请求，由 Vite 代理去掉前缀后转发到网关 `http://localhost:8080`。服务间调用走 OpenFeign 的 `/internal/**` 接口，不经过网关。

### 数据存储职责

- **MySQL（`campus_food`）**：用户、店铺、菜品、评价、社交元数据、拼单、订单、支付、营销、站内信、审核、日统计等核心业务数据。
- **Redis**：美食列表/搜索短期缓存（列表 60 秒、搜索 30 秒）、浏览历史、验证码、下单幂等令牌、社交关系缓存、未读相关缓存等。
- **MongoDB（`campus_food_chat`）**：聊天消息正文；会话、成员、消息索引等仍在 MySQL 中。

## 模块与端口

| 模块 | 启动类 | 端口 | 职责 |
|---|---|---:|---|
| `eureka-server` | `com.campus.food.eureka.EurekaServerApplication` | 8761 | 服务注册与发现中心 |
| `api-gateway` | `com.campus.food.gateway.ApiGatewayApplication` | 8080 | 统一对外入口、路由转发 |
| `user-service` | `com.campus.food.user.UserServiceApplication` | 8081 | 登录注册、用户资料、收藏/提醒/动态、站内信 |
| `food-service` | `com.campus.food.food.FoodServiceApplication` | 8082 | 美食、分类、搜索、评价、推荐、缓存 |
| `merchant-service` | `com.campus.food.merchant.MerchantServiceApplication` | 8083 | 商家入驻、菜品、营销活动、管理端接口与数据看板 |
| `social-service` | `com.campus.food.social.SocialServiceApplication` | 8084 | 好友、拉黑、私聊/群聊、好友动态、拼单约饭 |
| `order-service` | `com.campus.food.order.OrderServiceApplication` | 8085 | 购物车、下单支付、订单状态流转、商家订单统计 |
| `campus-food-common` | — | — | 公共 DTO/VO、Feign 客户端、拦截器、异常处理与分页工具 |
| `campus-food-web` | — | 5173 | Vue 3 前端（学生端、商家端、管理端） |

## 项目结构

```text
campus-food/
├── campus-food-web/            # Vue 3 + TypeScript 前端（含页面截图与演示脚本）
├── campus-food-common/         # 公共 DTO/VO、Feign 客户端、拦截器、工具类
├── eureka-server/              # 注册中心
├── api-gateway/                # API 网关
├── user-service/               # 用户、认证、资料、站内信
├── food-service/               # 美食、评价、推荐与缓存
├── merchant-service/           # 商家、菜品、营销、管理端
├── social-service/             # 好友、聊天、拼单
├── order-service/              # 购物车、订单、支付、商家统计
├── docs/                       # 接口文档、答辩脚本、测试清单、后端/前端说明
├── sql/mongo_smoke_test.js     # MongoDB 冒烟测试脚本（可选，非 SQL）
├── 建表语句.sql                 # 唯一数据库脚本：建表 + 完整演示数据
├── pom.xml                     # Maven 父工程
├── package.json                # npm workspaces 根配置
├── mvnw / mvnw.cmd             # Maven Wrapper
└── README.md
```

## 快速开始

### 1. 环境要求

- **JDK 17+**（项目编译目标为 Java 17，实际可用 JDK 21 运行）
- **Node.js 20.19+ 或 22.12+**、npm 10+（Vite 6 要求）
- **Maven**：可使用仓库自带的 `mvnw` / `mvnw.cmd`，无需单独安装
- **MySQL 8**
- **Redis**：默认 `localhost:6379`
- **MongoDB**：默认 `localhost:27017`，聊天库 `campus_food_chat`

### 2. 初始化数据库

项目只维护一个 SQL 文件：[建表语句.sql](./建表语句.sql)。它包含全部表结构、索引、角色、演示数据、口味标签、活动/轮播、动态审核字段及登录日志回填数据。

```bash
# 在 Git Bash / Linux / macOS 中：
mysql -uroot -p --default-character-set=utf8mb4 < 建表语句.sql
```

Windows PowerShell / IDEA 用户也可以在 MySQL 客户端（Navicat、DataGrip、MySQL Workbench）中打开该文件并**整体执行**。

> **注意**：脚本会先 `DROP` 再重建 `campus_food` 的全部表并重新灌入演示数据，执行前请备份现有数据。不要再单独执行任何 `sql/*.sql` 补丁，项目已全部合并到这个文件。
> 脚本通过 `DROP + CREATE` 重置数据，所有 `UPDATE`/`DELETE` 都带有 `WHERE` 条件，无需关闭 MySQL 客户端的「安全更新」模式；若导入中途失败，请先回滚或重连原会话再从头整体重跑，避免残留事务继续锁表。

初始化后默认包含 **21 个用户、7 家店铺、32 道菜品、52 笔订单（其中 51 笔有效）**。其中 2026-12-12 至 2026-12-18 新增了 44 笔用于管理端看板演示的有效订单及相应登录、日统计数据。

### 3. 配置环境变量（可选）

各服务 `src/main/resources/application.yml` 默认连接本机 MySQL（库名 `campus_food`）、Redis 与 MongoDB。数据库账号默认 `root`，本地开发配置带默认值，开箱即可运行；共享环境请通过环境变量覆盖：

| 变量 | 默认值 | 说明 |
|---|---|---|
| `CAMPUS_DB_PASSWORD` | 内置本地演示值 | MySQL root 密码；本机密码不同时设置 |
| `CAMPUS_JWT_SECRET` | 内置本地开发值 | JWT 签名密钥，各服务必须一致，至少 32 字节随机值 |
| `APP_INTERNAL_TOKEN` | 内置本地开发令牌 | 服务间 `/internal/**` 的 `X-Internal-Token`，Feign 会自动携带 |
| `BREVO_API_KEY` | 未设置 | 未设置时验证码打印到 user-service 控制台，仅适合本地演示 |
| `BREVO_EMAIL_SENDER` / `BREVO_SMS_SENDER` | 未设置 | 启用 Brevo 邮箱/短信渠道时配置已验证的发件人 |

验证码有效期为 5 分钟。未配置 Brevo 时，注册用的 6 位验证码会以 WARN 日志打印在 `user-service` 控制台。

### 4. 启动后端

建议在 IDEA 中导入根目录 `pom.xml`，等待 Maven 依赖加载完成，按下表顺序运行启动类（或先打包再用 `java -jar` 运行）。

打包命令：

```bash
# Linux / macOS
./mvnw -DskipTests package

# Windows
mvnw.cmd -DskipTests package
```

启动顺序（Eureka 控制台确认已注册服务为 **UP**）：

1. `eureka-server`（8761）
2. `user-service`、`food-service`、`merchant-service`、`social-service`、`order-service`
3. `api-gateway`（8080）

命令行运行 jar 的示例（先确保 `target` 下已生成 jar）：

```bash
java -jar eureka-server/target/eureka-server-0.0.1-SNAPSHOT.jar
java -jar user-service/target/user-service-0.0.1-SNAPSHOT.jar
java -jar food-service/target/food-service-0.0.1-SNAPSHOT.jar
java -jar merchant-service/target/merchant-service-0.0.1-SNAPSHOT.jar
java -jar social-service/target/social-service-0.0.1-SNAPSHOT.jar
java -jar order-service/target/order-service-0.0.1-SNAPSHOT.jar
java -jar api-gateway/target/api-gateway-0.0.1-SNAPSHOT.jar
```

### 5. 启动前端

在仓库根目录执行（npm workspace 会自动处理 `campus-food-web`）：

```bash
npm install
npm run dev
```

打开 **http://localhost:5173**。前端通过 Vite 将 `/api` 与 `/uploads` 代理到网关 `8080`。

常用前端命令：

| 命令 | 作用 |
|---|---|
| `npm run dev` | 启动开发服务器（5173） |
| `npm run build` | `vue-tsc` 类型检查并构建到 `campus-food-web/dist` |
| `npm run typecheck` | 仅执行 Vue/TypeScript 类型检查 |
| `npm run preview` | 预览构建结果 |
| `npm run demo` | 使用前端内置 Node 模拟接口做纯前端演示（不替代真实后端） |

### 6. 访问与验证

| 地址 | 说明 |
|---|---|
| http://localhost:5173 | Web 前端入口 |
| http://localhost:8080 | API 网关（接口文档 / Apifox 联调地址） |
| http://localhost:8761 | Eureka 控制台 |
| http://localhost:8081–8085 | 各业务服务直连端口（联调优先走 8080） |

接口完整定义见 [docs/校园美食平台完整接口文档.md](./docs/校园美食平台完整接口文档.md)。

## 演示账号

所有演示账号的密码统一为 **`123456`**，使用「手机号 + 密码」登录：

| 角色 | 手机号 | 昵称 | 主要用途 |
|---|---|---|---|
| 管理员 | `13800000001` | 平台管理员 | 商家审核、用户管理、内容审核、公告、数据看板 |
| 学生（主测） | `13800000002` | 小杨 | 浏览、搜索、收藏、评价、购物车、下单、拼单 |
| 学生（联动） | `13800000003` | 小李 | 好友、聊天、拼单报名等联动演示 |
| 学生（陌生人视角） | `13800000004` | 小王 | 查看他人公开资料、隐私设置效果 |
| 商家 A | `13800000007` | 刘老板 | 一食堂·家常菜：接单、菜品、活动、评价回复 |
| 商家 B（备用） | `13800000008` | 赵老板 | 二食堂·轻食沙拉：多商家对比 |
| 商家 C | `13800000011` | 陈老板 | 北区·川味小炒：多商家/活动演示 |

其他种子用户及商家账号同样使用 `123456`；初始化脚本还包含 5 名看板演示学生（`13800000017`～`13800000021`）。

### 管理端演示数据

SQL 脚本内置的看板演示数据集中在 **2026-12-12 ～ 2026-12-18**。如果当前日期已经超出该范围，管理端“数据统计”的默认近 7 天窗口可能不包含这些数据，在日期选择器中手动选择该区间即可看到完整的用户趋势、订单/实付趋势、分类销量与商家排行。

### 使用提示

- 商家账号若通过学生账号提交入驻并审核通过，需要**退出后重新登录**，`roleId` 更新为商家后才会出现商家工作台。
- 聊天消息与好友申请通过 WebSocket（`/ws/notifications?token=JWT`）实时推送，聊天页保留 10 秒轮询作为断线兜底；聊天正文保存在 MongoDB，`sql/mongo_smoke_test.js` 可用于验证 MongoDB 集合与索引。
- 下单支付、第三方登录等为课程设计模拟流程，不涉及真实资金交易。
- Redis 未启动时美食列表/推荐/幂等/社交缓存等能力会受影响，MongoDB 未启动时聊天不可用，请先确认三项中间件正常运行。

## 文档导航

| 文档 | 说明 |
|---|---|
| [docs/README.md](./docs/README.md) | 文档总览 |
| [docs/校园美食平台完整接口文档.md](./docs/校园美食平台完整接口文档.md) | 前后端唯一接口契约（路径、请求、响应） |
| [docs/答辩演示脚本.md](./docs/答辩演示脚本.md) | 约 20 分钟三角色答辩演示流程与避坑清单 |
| [docs/浏览器功能测试清单.md](./docs/浏览器功能测试清单.md) | 手工 / 浏览器验收检查项 |
| [docs/课程设计任务书.md](./docs/课程设计任务书.md) | 课程设计任务范围 |
| [docs/frontend/README.md](./docs/frontend/README.md) | 前端开发说明、页面与接口对照 |
| [docs/backend/推荐功能笔记.md](./docs/backend/推荐功能笔记.md) | 推荐打分链路：规则、CF、MLP 与冷启动 |
| [docs/backend/群聊实现讲解.md](./docs/backend/群聊实现讲解.md) | 群聊实现与时序说明 |
| [docs/backend/JWT鉴权笔记.md](./docs/backend/JWT鉴权笔记.md) | JWT 签发、校验与角色权限 |
| [docs/backend/Eureka注册与发现笔记.md](./docs/backend/Eureka注册与发现笔记.md) | Eureka / Feign / Gateway 服务发现流程 |
| [campus-food-web/README.md](./campus-food-web/README.md) | 前端详细说明、目录与脚本 |

## 已知边界与说明

- 本项目为课程设计演示项目，默认配置中的数据库密码、JWT 密钥、内部令牌仅用于本地开发，部署到共享/生产环境必须替换。
- 根目录 [建表语句.sql](./建表语句.sql) 为全量重建脚本，会清空现有业务表；日常升级或保留现有数据时请先备份，不要随意重跑。
- `uploads/` 为运行时上传目录，已加入 `.gitignore`；首次运行后由上传接口自动写入。
- 原项目来源：[Qder/campus-food](https://github.com/Qder/campus-food)。当前仓库为在其基础上的课程设计完善版本，修复并扩展了购物车、订单、社交、站内信、推荐、缓存、管理看板与安全鉴权等能力。
