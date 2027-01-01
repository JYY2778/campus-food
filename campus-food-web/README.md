# 校园食光 · 校园美食智能推荐与社交平台（Web 前端）

面向课程设计的 Web 前端，使用 **Vue 3 + TypeScript + Element Plus** 实现。覆盖学生、商家、管理员三类角色，对接《校园美食平台完整接口文档》中**已实现**的接口；尚待接入的功能在对应页面标出。

- 接口唯一来源：[校园美食平台完整接口文档](../docs/校园美食平台完整接口文档.md)
- 课程设计要求：[课程设计任务书](../docs/课程设计任务书.md)
- 页面预览：[screenshots](./screenshots)

## 技术栈

| 层 | 选型 |
|----|------|
| 框架 | Vue 3.5（`<script setup>` + Composition API） |
| 路由 | Vue Router 4（history 模式、登录/角色守卫） |
| 状态 | Pinia（登录态持久化到 localStorage） |
| UI | Element Plus 2.x + `@element-plus/icons-vue`，全局主题定制 |
| 请求 | Axios（`/api` 前缀、Bearer Token、统一 401 / 错误提示） |
| 构建 | Vite 6 + TypeScript + vue-tsc |

## 快速开始

要求 Node.js **20.19+ / 22.12+**（Vite 6 要求），npm 10+。

```bash
npm install
```

### 方式一：对接真实后端（推荐联调）

1. 后端同学启动网关 `http://localhost:8080`；
2. 启动前端：

```bash
npm run dev
```

3. 打开 `http://localhost:5173`。

开发服务器已按后端 README 配置代理，代码里写 `/auth/login`，浏览器实际请求 `/api/auth/login`，由 Vite 去前缀转发到 8080：

```ts
server: {
  proxy: {
    '/api': {
      target: 'http://localhost:8080',
      changeOrigin: true,
      rewrite: (path) => path.replace(/^\/api/, ''),
    },
  },
}
```

如果网关在局域网另一台机器上，把 `vite.config.ts` 里的 `target` 换成对方 IP 即可。

### 方式二：没有后端时本地演示（可选）

仓库带一个**仅用于演示**的 Node 模拟服务 `tools/demo-server.mjs`，按接口文档返回同样的 JSON（不是生产代码，也不替代真实后端）：

```bash
npm run demo
```

它会先构建，再在 `http://localhost:4173` 同时托管 `dist` 和 `/api`。

也可以让模拟服务只监听 8080，配合 `npm run dev`：

```bash
npm run mock   # 另一个终端
npm run dev
```

模拟数据存在内存里，重启即恢复初始状态。演示账号：

| 角色 | 账号 | 密码 | 说明 |
|------|------|------|------|
| 学生 | `13800138000` | `demo123` | 小杨，有收藏、动态、订单、好友、拼单 |
| 商家 | `13900139000` | `demo123` | 一食堂窗口，已通过审核 |
| 管理员 | `13700137000` | `demo123` | 平台管理员，可审店、看用户 |
| 其他学生 | `13800138002` / `...003` / `...004` | `demo123` | 小李、阿敏、大熊 |

> 页面里的图片链接都留空，占位图使用与菜名匹配的 emoji + 暖色渐变，避免依赖外网图片。

本地注册时，填写手机号或邮箱后点击「获取验证码」。真实后端通过已配置的短信或邮箱渠道发送（见根目录 README），Node 模拟服务在其终端输出；两项都填时使用手机号。

## 页面与角色

登录后严格按 `roleId` 分流：`1` 学生 → 首页，`2` 商家 → 商家工作台，`3` 管理员 → 商家审核。

### 公共页面

| 路由 | 页面 | 主要接口 |
|------|------|----------|
| `/login` | 登录 / 注册 | `POST /auth/login`、`POST /auth/register` |
| `/` | 发现美食（分类、区域、推荐） | `/food/categories`、`/food/list`、`/food/recommend` |
| `/search` | 关键词搜索 | `/food/search` |
| `/food/:id` | 美食详情、评价、下单、收藏、分享 | `/food/:id`、`/food/:id/reviews`、`/order/orders` |
| `/meals` | 拼单约饭列表、发起拼单 | `/social/meal-activities` |
| `/meals/:id` | 拼单详情、报名/退出/取消、成员、反馈 | 第 5 章全部已实现接口 |
| `/merchants` | 营业中店铺列表 | `/merchant/list` |
| `/merchants/:id` | 店铺详情、本店菜单、收藏状态 | `/merchant/get/:id` |

### 学生端

| 路由 | 页面 | 说明 |
|------|------|------|
| `/orders` | 我的订单 | 按状态筛选、分页、查看详情 |
| `/orders/:id` | 订单详情 | 菜品明细、金额、状态时间线 |
| `/me` | 个人中心 | 资料、收藏、动态、提醒四个 Tab |
| `/friends` | 好友与聊天 | 好友、好友申请、黑名单、好友动态、群聊及公开资料 |
| `/chat/:sessionId` | 私聊 / 群聊 | 拉取历史、发送消息、撤回、已读、WebSocket 实时接收（10 秒轮询兜底） |

### 商家端

| 路由 | 页面 | 说明 |
|------|------|------|
| `/merchant` | 我的店铺 | 提交入驻、编辑资料、删除店铺、查看审核状态 |
| `/merchant/foods` | 菜品管理 | 新增、编辑、上下架、删除、查看评价 |
| `/merchant/orders` | 店铺订单 | 接单、完成、取消 |
| `/merchant/campaigns` | 营销活动 | 新增、编辑、下线 |

学生也能进入 `/merchant` 提交入驻申请；审核通过后需要**退出重新登录**，`roleId` 才会变成 2 并出现商家工作台菜单。

### 管理端

| 路由 | 页面 | 说明 |
|------|------|------|
| `/admin/merchants` | 商家审核 | 待审列表、通过/驳回、管理员直接建店 |
| `/admin/users` | 用户管理 | 关键词/状态筛选、分页、账号封禁与恢复 |
| `/admin/more` | 平台运营 | 公告发布、内容审核、统计总览与 CSV 导出 |

## 目录结构

```
campus-food-web/
├─ public/favicon.svg
├─ screenshots/              # 页面预览截图
├─ src/
│  ├─ api/                   # 按模块拆分的接口函数
│  │  ├─ http.ts             # Axios 实例、Token、401、错误封装
│  │  ├─ auth.ts user.ts food.ts social.ts
│  │  ├─ meal.ts merchant.ts order.ts admin.ts
│  ├─ components/
│  │  ├─ AppLayout.vue       # 侧栏 + 顶栏 + 路由出口
│  │  ├─ CoverImage.vue      # 图片/emoji 占位
│  │  ├─ FoodCard.vue
│  │  ├─ PageHeader.vue
│  │  └─ StatusTag.vue       # 订单/拼单/审核/角色/隐私状态
│  ├─ lib/
│  │  ├─ format.ts           # 金额、时间、状态文案
│  │  ├─ session.ts          # localStorage 登录态
│  │  ├─ clipboard.ts
│  │  └─ useAsyncData.ts     # 请求组合式函数
│  ├─ router/index.ts        # 路由与守卫
│  ├─ stores/auth.ts         # Pinia 登录态
│  ├─ styles/global.css      # 设计系统 + Element Plus 主题覆盖
│  ├─ views/                 # 页面（含 merchant/、admin/ 子目录）
│  ├─ App.vue
│  ├─ main.ts
│  └─ types.ts               # 与接口文档一致的 TS 类型
├─ tools/
│  ├─ demo-server.mjs        # 本地模拟后端（演示用）
│  └─ cdp-check.mjs          # 浏览器登录/下单冒烟测试
├─ index.html
├─ vite.config.ts
└─ package.json
```

## 接口约定

前端严格按后端文档处理，**没有**再包一层 `{ code, data }`：

- 成功：HTTP 200，`const { data } = await http.get(...)` 拿到的就是业务 JSON；`void` 接口 body 为空，商家 `insert/update/delete` 返回数字。
- 失败：HTTP 400，body 为 `{ code, message }`，页面直接展示后端 `message`。
- 401：清空本地 Token，触发 `campus:unauthorized`，自动回登录页并保留 `redirect`。
- 分页：`{ total, page, size, list }`，页码从 1 开始。
- 鉴权：`Authorization: Bearer <token>`。
- 角色：`1` 学生、`2` 商家、`3` 管理员。
- 金额是数字，时间形如 `2026-11-10T21:00:00`，用户主键是 `id`。
- 路径保持后端现状，例如 `/social/sendFriendRequest`、`/social/handleFriendRequest`，没有改写成 REST 风格。

## 已接入功能

**已对接**：登录注册、个人资料、收藏、提醒、动态、分类/列表/搜索/详情/推荐/评价、好友申请与好友列表、私聊、黑名单、拼单全流程、店铺列表与详情、入驻与店铺维护、菜品 CRUD/上下架、商家订单、用户订单、管理员审店与用户列表。

学生可在首页查看公告和优惠，在评价区点赞、回复和上传图片。商家可管理活动、回复评价；管理员可审核内容、管理用户、发布公告和导出统计。微信和 QQ 入口使用后端提供的课程模拟授权。完整联调使用 Java 网关。

## 联调检查

1. 登录成功，`localStorage` 里有 `campus_food_token`，后续请求带 `Bearer`。
2. 未登录也能打开 `/food/list`、`/food/search`、`/food/{id}`。
3. 登录后 `GET /food/recommend` 返回数组，首页出现「为你推荐」。
4. 学生下单 `POST /order/orders` 返回 `status: "PAID"`，跳到订单详情。
5. 商家账号在「店铺订单」能看到该订单并接单。
6. 管理员账号在「商家审核」能通过/驳回待审店铺。
7. 任意 400 错误，页面显示后端返回的 `message`，不是英文兜底。

## 脚本

| 命令 | 作用 |
|------|------|
| `npm run dev` | 启动开发服务器（5173），代理到 8080 |
| `npm run build` | `vue-tsc` 类型检查 + 生产构建到 `dist/` |
| `npm run preview` | 预览 `dist/`（不含模拟接口） |
| `npm run typecheck` | 仅做 TypeScript 检查 |
| `npm run mock` | 模拟后端，监听 8080，配合 `npm run dev` |
| `npm run demo` | 构建后启动 4173 静态站 + 模拟接口 |

## 设计说明

- 以暖橙 `#e8622f` 为主色、奶油底 `#f7f3ec` 为背景，圆角卡片与柔和阴影，贴合校园餐饮场景。
- 通过 Element Plus CSS 变量统一按钮、输入框、标签、表格、弹窗的圆角与配色。
- 首页包含 Hero 搜索、个性化推荐横排、分类/区域筛选与美食网格；详情页采用「内容 + 右侧下单面板」布局。
- 所有列表都有加载、空状态、错误重试；危险操作使用二次确认；表单带校验和字数限制。
- 响应式：1080px 以下侧栏变抽屉，860px 以下详情页单列，640px 以下卡片与表单自适应。

## 已知限制

- 后端支持 POST /user/upload。当前头像、菜品图和执照图表单可填写图片 URL 或上传接口返回的 /uploads/ 路径。
- 聊天消息和好友申请通过 WebSocket 实时推送（`/api/ws/notifications?token=JWT`），聊天页每 10 秒轮询、未读角标每 25 秒刷新作为断线兜底。
- 商家/管理员角色在登录时写入本地，审核通过或角色变更后需要重新登录。
- 模拟服务仅用于演示，数据不持久化；真实联调请使用 Java 网关。

## 页面预览

| 登录 | 首页 |
|------|------|
| ![登录](./screenshots/login.png) | ![首页](./screenshots/home.png) |

| 美食详情 | 拼单约饭 |
|----------|----------|
| ![美食详情](./screenshots/food.png) | ![拼单](./screenshots/meals.png) |

| 个人中心 | 好友聊天 |
|----------|----------|
| ![个人中心](./screenshots/profile.png) | ![聊天](./screenshots/chat.png) |

| 商家菜品管理 | 管理员审店 |
|--------------|------------|
| ![菜品管理](./screenshots/merchant-foods.png) | ![商家审核](./screenshots/admin-merchants.png) |

移动端（窄屏会收起侧栏、单列排布）：

![移动端](./screenshots/mobile.png)
