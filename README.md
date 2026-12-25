# campus-food

校园美食智能推荐与社交平台（Spring Cloud 微服务 + MyBatis + Redis + MongoDB）。

## 启动 Web 前端

在仓库根目录运行以下命令，打开 http://localhost:5173 。前端通过 8080 网关请求业务数据和上传图片。后端启动顺序见下方「本地运行」。

```bash
npm ci
npm run dev
```

运行 `npm run build` 可进行类型检查并生成 `campus-food-web/dist/`。

## 文档

- **[docs/README.md](./docs/README.md)**：文档总览  
- **接口文档**：[docs/校园美食平台完整接口文档.md](./docs/校园美食平台完整接口文档.md)  
- **前端交接**：[docs/frontend/README.md](./docs/frontend/README.md)（不用读 Java）  
- **后端笔记**：[docs/backend/](./docs/backend/)

## 模块与端口

| 模块 | 启动类 | 端口 | 说明 |
|------|--------|------|------|
| `eureka-server` | `com.campus.food.eureka.EurekaServerApplication` | **8761** | 注册中心，控制台 `http://localhost:8761` |
| `user-service` | `com.campus.food.user.UserServiceApplication` | **8081** | 登录、资料、收藏/提醒/动态；`/internal/**` 仅服务间 Feign |
| `food-service` | `com.campus.food.food.FoodServiceApplication` | **8082** | 美食浏览、评价、推荐（Redis：列表/搜索缓存、浏览历史） |
| `merchant-service` | `com.campus.food.merchant.MerchantServiceApplication` | **8083** | 商家入驻、菜品、管理端审核 |
| `social-service` | `com.campus.food.social.SocialServiceApplication` | **8084** | 好友、拉黑、私聊/群聊（Mongo）、拼单约饭 |
| `order-service` | `com.campus.food.order.OrderServiceApplication` | **8085** | 下单支付、用户查单、商家接单/拒单/完成 |
| `api-gateway` | `com.campus.food.gateway.ApiGatewayApplication` | **8080** | **对外统一入口**（前端 / Apifox 默认打这个） |

父工程为 Maven 多模块，根目录执行 `./mvnw`（Windows：`mvnw.cmd`）或在 IDE 中分别运行上表启动类。

网关按路径转发：`/auth`、`/user` → user；`/food` → food；`/merchant`、`/admin` → merchant；`/social` → social；`/order` → order。

## 本地运行

### 1. 环境

- JDK 17  
- MySQL：库名 `campus_food`，直接执行根目录 [建表语句.sql](./建表语句.sql)（唯一 SQL 文件，已包含建表、演示数据和全部字段/数据补丁）
- Redis：`localhost:6379`（food 浏览历史；social 好友关系；order 下单幂等。未启动时订单幂等会降级，其它依赖 Redis 的接口可能失败）
- MongoDB：`mongodb://localhost:27017/campus_food_chat`（私聊/群聊消息正文；会话元数据仍在 MySQL）

### 2. 配置

各服务数据库账号在各自 `application.yml` 中修改（默认各业务服务均指向 `jdbc:mysql://localhost:3306/campus_food`）。

数据库初始化只需执行根目录 [建表语句.sql](./建表语句.sql) 一次：脚本会重建全部业务表（含索引、角色）、导入完整演示数据，并写入口味/食材标签、延长后的演示活动与首页轮播、`user_feed_post.audit_status` 及登录日志回填数据。另外还内置了 2026-12-12 至 2026-12-18 的管理端看板演示数据（5 名新用户、44 笔订单及对应登录/日统计），重置后管理员数据看板默认近 7 天即可看到完整的趋势与排行。账号密码统一为 `123456`。

命令示例：`mysql -uroot -p --default-character-set=utf8mb4 < 建表语句.sql`。

> 注意：该脚本会先 DROP 再重建 `campus_food` 的全部表，已有数据会被清空；执行前请先备份。不要再单独执行任何 `sql/*.sql` 补丁，项目已只保留这一个 SQL 文件。

### 注册验证码

user-service 通过 Brevo 投递验证码。启动服务前设置环境变量 `BREVO_API_KEY`，邮箱渠道设置已验证的 `BREVO_EMAIL_SENDER`，短信渠道设置已开通的 `BREVO_SMS_SENDER`。本地联调可通过 `app.verification.base-url` 指向兼容的测试接收器。验证码有效期为 5 分钟。

未配置 `BREVO_API_KEY` 时（本地开发默认），验证码不会外发，而是以 WARN 级别打印到 user-service 控制台，例如 `验证码仅写入日志：type=PHONE，target=138...，code=123456`，注册时直接填日志里的 6 位数字即可。

### 3. 启动顺序

建议按顺序启动，并在 Eureka 控制台确认实例为 **UP**：

1. **Eureka**（8761）  
2. **user-service**（8081）、**food-service**（8082）、**merchant-service**（8083）、**social-service**（8084）、**order-service**（8085）  
3. **api-gateway**（8080）

### 4. 联调地址

- **浏览器 / 前端 / Apifox 业务接口**：`http://localhost:8080`  
  - 例如：`POST /auth/login`、`GET /food/recommend`、`POST /order/orders`（路径由 Gateway 转发，见 `api-gateway/src/main/resources/application.yml`）  
- **Eureka**：`http://localhost:8761`  
- **Feign 内部接口**（不要走 8080）：`http://localhost:8081/internal/...`，仅供微服务间调用  

接口列表见 [docs/校园美食平台完整接口文档.md](./docs/校园美食平台完整接口文档.md)。订单商家接口走 `/order/merchant/**`，不要打 `/merchant/**`。

## 运行配置

本地运行默认使用内置的演示数据库密码与 JWT 密钥；如本机 MySQL root 密码不同，设置 CAMPUS_DB_PASSWORD 覆盖；部署到共享环境时设置 CAMPUS_JWT_SECRET（至少 32 字节随机值，各服务相同）。服务间 `/internal/**` 接口需要 `X-Internal-Token` 请求头（默认本地开发令牌，Feign 会自动携带；共享环境可通过 `APP_INTERNAL_TOKEN` 覆盖）。

原项目来源：https://github.com/Qder/campus-food 。此仓库保存更新后的校园美食平台。
