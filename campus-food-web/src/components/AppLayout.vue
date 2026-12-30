<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, onUnmounted, ref, watch, type Component as VueComponent } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElNotification } from 'element-plus';
import {
  ArrowDown,
  Bell,
  Bowl,
  Calendar,
  ChatDotRound,
  House,
  List,
  MagicStick,
  Management,
  Menu,
  Search,
  Shop,
  ShoppingCart,
  SwitchButton,
  Tickets,
  User,
} from '@element-plus/icons-vue';
import { getInboxUnreadCount } from '@/api/user';
import { listOrders } from '@/api/order';
import { ROLE, ROLE_LABEL, homeForRole } from '@/lib/session';
import { useAuthStore } from '@/stores/auth';
import { useCartStore } from '@/stores/cart';
import { getFriendRequests, getUnreadCount } from '@/api/social';
import type { ChatSocketMessage } from '@/types';

interface NavItem {
  to: string;
  label: string;
  icon: VueComponent;
  end?: boolean;
}

interface NavSection {
  title: string;
  items: NavItem[];
}

const DISCOVER: NavSection = {
  title: '逛逛',
  items: [
    { to: '/', label: '发现美食', icon: House, end: true },
    { to: '/search', label: '搜索美食', icon: Search },
    { to: '/meals', label: '拼单约饭', icon: Calendar },
    { to: '/merchants', label: '校园店铺', icon: Shop },
  ],
};

const PERSONAL: NavSection = {
  title: '我的',
  items: [
    { to: '/cart', label: '购物车', icon: ShoppingCart },
    { to: '/orders', label: '我的订单', icon: List },
    { to: '/inbox', label: '消息中心', icon: Bell },
    { to: '/friends', label: '好友与聊天', icon: ChatDotRound },
    { to: '/me', label: '个人中心', icon: User },
  ],
};

const MERCHANT_NAV: NavSection = {
  title: '商家工作台',
  items: [
    { to: '/merchant', label: '我的店铺', icon: Shop, end: true },
    { to: '/merchant/foods', label: '菜品管理', icon: Bowl },
    { to: '/merchant/campaigns', label: '营销活动', icon: Tickets },
    { to: '/merchant/orders', label: '店铺订单', icon: Tickets },
  ],
};

const STUDENT_MERCHANT: NavSection = {
  title: '商家',
  items: [{ to: '/merchant', label: '商家入驻', icon: Shop }],
};

const ADMIN_NAV: NavSection = {
  title: '平台管理',
  items: [
    { to: '/admin/merchants', label: '商家审核', icon: Management },
    { to: '/admin/users', label: '用户管理', icon: User },
    { to: '/admin/more', label: '平台运营', icon: MagicStick },
  ],
};

const TITLES: [string, string][] = [
  ['/search', '搜索美食'],
  ['/food', '美食详情'],
  ['/cart', '购物车'],
  ['/orders', '我的订单'],
  ['/inbox', '消息中心'],
  ['/friends', '好友与聊天'],
  ['/chat', '聊天'],
  ['/meals', '拼单约饭'],
  ['/merchants', '校园店铺'],
  ['/me', '个人中心'],
  ['/merchant/foods', '菜品管理'],
  ['/merchant/orders', '店铺订单'],
  ['/merchant', '商家工作台'],
  ['/admin/merchants', '商家审核'],
  ['/admin/users', '用户管理'],
  ['/admin/more', '平台管理'],
];

function currentTitle(pathname: string): string {
  if (pathname === '/') return '发现美食';
  const matched = TITLES.filter(([prefix]) => pathname.startsWith(prefix)).sort(
    (a, b) => b[0].length - a[0].length,
  )[0];
  return matched?.[1] ?? '校园食光';
}

const auth = useAuthStore();
const cart = useCartStore();
const router = useRouter();
const route = useRoute();

const drawerOpen = ref(false);
const keyword = ref('');
const unreadCount = ref(0);
let inboxTimer: number | undefined;

const avatarFailed = ref(false);

watch(
  () => auth.user?.avatarUrl,
  () => {
    avatarFailed.value = false;
  },
);

/* 好友与聊天未读角标：WebSocket 实时更新，每 25 秒轮询作为兜底；进入会话后由事件立即刷新 */
const unread = ref(0);
let unreadTimer: number | undefined;

/** 待处理的好友申请数：并入「好友与聊天」角标，并在有新增时弹出提示 */
const friendRequestCount = ref(0);
let friendRequestTimer: number | undefined;
let lastFriendRequestCount = -1;
const friendBadgeCount = computed(() => unread.value + friendRequestCount.value);

async function refreshFriendRequests(notify = false) {
  if (!auth.user) {
    friendRequestCount.value = 0;
    lastFriendRequestCount = -1;
    return;
  }
  try {
    const list = await getFriendRequests();
    const count = list.length;
    if (notify && lastFriendRequestCount >= 0 && count > lastFriendRequestCount) {
      ElNotification({
        title: '新的好友申请',
        message: `你有 ${count} 条好友申请待处理，点击前往查看。`,
        type: 'info',
        onClick: () => {
          void router.push({ path: '/friends', query: { tab: 'requests' } });
        },
      });
    }
    friendRequestCount.value = count;
    lastFriendRequestCount = count;
  } catch {
    /* 好友申请角标失败不打扰页面 */
  }
}

function onFriendRequestsChanged() {
  void refreshFriendRequests();
}

async function refreshUnread() {
  if (!auth.user) {
    unread.value = 0;
    return;
  }
  try {
    unread.value = await getUnreadCount();
  } catch {
    /* 未读角标失败不打扰用户 */
  }
}

/* ---------------- WebSocket 实时通知 ---------------- */
let notificationSocket: WebSocket | null = null;
let notificationReconnectTimer: number | undefined;
let notificationHeartbeatTimer: number | undefined;
let notificationRetry = 0;

function stopNotificationHeartbeat() {
  if (notificationHeartbeatTimer) {
    window.clearInterval(notificationHeartbeatTimer);
    notificationHeartbeatTimer = undefined;
  }
}

function disconnectNotificationSocket() {
  if (notificationReconnectTimer) {
    window.clearTimeout(notificationReconnectTimer);
    notificationReconnectTimer = undefined;
  }
  stopNotificationHeartbeat();
  const socket = notificationSocket;
  notificationSocket = null;
  if (socket) {
    socket.onopen = null;
    socket.onmessage = null;
    socket.onerror = null;
    socket.onclose = null;
    try {
      socket.close();
    } catch {
      // 连接已断开时忽略
    }
  }
}

function scheduleNotificationReconnect() {
  if (notificationReconnectTimer || !auth.user?.token) return;
  const delay = Math.min(30000, 1000 * 2 ** Math.min(notificationRetry, 5));
  notificationRetry += 1;
  notificationReconnectTimer = window.setTimeout(() => {
    notificationReconnectTimer = undefined;
    connectNotificationSocket();
  }, delay);
}

function startNotificationHeartbeat() {
  stopNotificationHeartbeat();
  notificationHeartbeatTimer = window.setInterval(() => {
    if (notificationSocket?.readyState === WebSocket.OPEN) {
      notificationSocket.send(JSON.stringify({ type: 'PING' }));
    }
  }, 25000);
}

function openChatFromMessage(message: ChatSocketMessage) {
  const query: Record<string, string> = {};
  if (message.sessionType === 2) {
    query.sessionType = '2';
  } else if (message.fromNickname) {
    query.peerName = message.fromNickname;
  }
  void router.push({ name: 'chat', params: { sessionId: message.sessionId }, query });
}

function handleSocketMessage(raw: string) {
  let data: Record<string, unknown>;
  try {
    data = JSON.parse(raw) as Record<string, unknown>;
  } catch {
    return;
  }
  const type = String(data.type ?? '');
  if (type === 'CHAT_MESSAGE') {
    const message = data as unknown as ChatSocketMessage;
    const inCurrentChat =
      route.name === 'chat' && Number(route.params.sessionId) === Number(message.sessionId);
    window.dispatchEvent(new CustomEvent('campus:chat-message', { detail: message }));
    void refreshUnread();
    if (!inCurrentChat) {
      const name = message.fromNickname || '好友';
      const text = String(message.content ?? '').trim();
      const preview = message.msgType === 'IMAGE'
        ? '[图片]'
        : text.length > 40
          ? `${text.slice(0, 40)}…`
          : text;
      ElNotification({
        title: '收到新消息',
        message: `${name}${preview ? `：${preview}` : ' 发来一条新消息'}`,
        type: 'info',
        onClick: () => openChatFromMessage(message),
      });
    }
    return;
  }
  if (type === 'FRIEND_REQUEST') {
    const from = String(data.fromNickname ?? '同学');
    const note = String(data.message ?? '').trim();
    ElNotification({
      title: '新的好友申请',
      message: `「${from}」请求添加你为好友${note ? `：${note}` : ''}`,
      type: 'info',
      onClick: () => {
        void router.push({ path: '/friends', query: { tab: 'requests' } });
      },
    });
    void refreshFriendRequests();
    void loadUnreadCount();
    return;
  }
  if (type === 'FRIEND_REQUEST_RESULT') {
    ElNotification({
      title: String(data.title ?? '好友申请有新进展'),
      message: String(data.content ?? ''),
      type: data.accepted ? 'success' : 'info',
      onClick: () => {
        void router.push('/inbox');
      },
    });
    void loadUnreadCount();
  }
}

function connectNotificationSocket() {
  const token = auth.user?.token;
  if (!token || typeof WebSocket === 'undefined') return;
  if (
    notificationSocket &&
    (notificationSocket.readyState === WebSocket.OPEN ||
      notificationSocket.readyState === WebSocket.CONNECTING)
  ) {
    return;
  }
  const scheme = window.location.protocol === 'https:' ? 'wss' : 'ws';
  const socket = new WebSocket(
    `${scheme}://${window.location.host}/api/ws/notifications?token=${encodeURIComponent(token)}`,
  );
  notificationSocket = socket;
  socket.onopen = () => {
    if (notificationSocket !== socket) return;
    notificationRetry = 0;
    startNotificationHeartbeat();
    void refreshUnread();
    void refreshFriendRequests();
  };
  socket.onmessage = (event) => {
    if (notificationSocket !== socket) return;
    handleSocketMessage(String(event.data));
  };
  socket.onerror = () => {
    if (notificationSocket === socket) {
      socket.close();
    }
  };
  socket.onclose = () => {
    if (notificationSocket !== socket) return;
    notificationSocket = null;
    stopNotificationHeartbeat();
    scheduleNotificationReconnect();
  };
}

watch(
  () => auth.user?.id,
  (userId) => {
    if (unreadTimer) {
      window.clearInterval(unreadTimer);
      unreadTimer = undefined;
    }
    if (friendRequestTimer) {
      window.clearInterval(friendRequestTimer);
      friendRequestTimer = undefined;
    }
    disconnectNotificationSocket();
    if (userId == null) {
      unread.value = 0;
      friendRequestCount.value = 0;
      lastFriendRequestCount = -1;
      return;
    }
    notificationRetry = 0;
    connectNotificationSocket();
    void refreshUnread();
    void refreshFriendRequests();
    unreadTimer = window.setInterval(() => void refreshUnread(), 25000);
    friendRequestTimer = window.setInterval(() => void refreshFriendRequests(true), 30000);
  },
  { immediate: true },
);

onMounted(() => {
  window.addEventListener('campus:chat-read', refreshUnread);
  window.addEventListener('campus:friend-requests-changed', onFriendRequestsChanged);
});
onUnmounted(() => {
  window.removeEventListener('campus:chat-read', refreshUnread);
  window.removeEventListener('campus:friend-requests-changed', onFriendRequestsChanged);
  disconnectNotificationSocket();
  if (unreadTimer) window.clearInterval(unreadTimer);
  if (friendRequestTimer) window.clearInterval(friendRequestTimer);
});

const navSections = computed<NavSection[]>(() => {
  const sections: NavSection[] = [DISCOVER];
  if (!auth.user) return sections;
  sections.push(PERSONAL);
  if (auth.user.roleId === ROLE.MERCHANT) sections.push(MERCHANT_NAV);
  if (auth.user.roleId === ROLE.STUDENT) sections.push(STUDENT_MERCHANT);
  if (auth.user.roleId === ROLE.ADMIN) sections.push(ADMIN_NAV);
  return sections;
});

const title = computed(() => currentTitle(route.path));
const initial = computed(() => (auth.user?.nickname ?? '同学').trim().slice(0, 1));
const workspaceLabel = computed(() =>
  auth.user?.roleId === ROLE.ADMIN ? '管理后台' : '商家工作台',
);

watch(
  () => route.fullPath,
  () => {
    drawerOpen.value = false;
    void loadOngoingOrderCount();
  },
);

watch(
  () => route.query.keyword,
  (value) => {
    if (route.name === 'search') keyword.value = typeof value === 'string' ? value : '';
  },
  { immediate: true },
);

function isActive(item: NavItem): boolean {
  if (item.end) return route.path === item.to;
  return route.path === item.to || route.path.startsWith(`${item.to}/`);
}

function handleSearch() {
  const value = keyword.value.trim();
  router.push({ name: 'search', query: value ? { keyword: value } : {} });
}

async function loadUnreadCount() {
  if (!auth.user) {
    unreadCount.value = 0;
    return;
  }
  try {
    unreadCount.value = await getInboxUnreadCount();
  } catch {
    // 顶栏未读数失败不打断页面
  }
}

watch(
  () => auth.user?.id,
  () => {
    void loadUnreadCount();
  },
  { immediate: true },
);

onMounted(() => {
  inboxTimer = window.setInterval(() => void loadUnreadCount(), 30000);
  window.addEventListener('campus:inbox-read', loadUnreadCount);
});

onBeforeUnmount(() => {
  window.removeEventListener('campus:inbox-read', loadUnreadCount);
  if (inboxTimer) window.clearInterval(inboxTimer);
  if (ordersTimer) window.clearInterval(ordersTimer);
});

const ongoingOrderCount = ref(0);
let ordersTimer: number | undefined;

/** 侧边栏“我的订单”角标：只统计进行中（待接单 + 已接单）的订单。 */
async function loadOngoingOrderCount() {
  if (!auth.user) {
    ongoingOrderCount.value = 0;
    return;
  }
  try {
    const data = await listOrders({ status: 'ONGOING', page: 1, size: 1 });
    ongoingOrderCount.value = data.total ?? 0;
  } catch {
    // 订单角标失败不打扰页面
  }
}

watch(
  () => auth.user?.id,
  (userId) => {
    if (ordersTimer) {
      window.clearInterval(ordersTimer);
      ordersTimer = undefined;
    }
    if (userId == null) {
      ongoingOrderCount.value = 0;
      return;
    }
    void loadOngoingOrderCount();
    ordersTimer = window.setInterval(() => void loadOngoingOrderCount(), 30000);
  },
  { immediate: true },
);

function handleCommand(command: string) {
  if (command === 'logout') {
    auth.signOut();
    ElMessage.info('已退出登录');
    router.push({ name: 'login' });
    return;
  }
  if (command === 'profile') router.push({ name: 'me' });
  if (command === 'orders') router.push({ name: 'orders' });
  if (command === 'workspace' && auth.user) router.push(homeForRole(auth.user.roleId));
}
</script>

<template>
  <div class="app-shell">
    <aside class="sidebar" :class="{ 'is-open': drawerOpen }">
      <router-link to="/" class="brand" @click="drawerOpen = false">
        <span class="brand__mark" aria-hidden="true">🍜</span>
        <span class="brand__text">
          <strong>校园食光</strong>
          <small>美食 · 拼单 · 社交</small>
        </span>
      </router-link>

      <nav class="sidebar__nav">
        <div v-for="section in navSections" :key="section.title" class="nav-section">
          <span class="nav-section__title">{{ section.title }}</span>
          <router-link
            v-for="item in section.items"
            :key="item.to"
            :to="item.to"
            class="nav-item"
            :class="{ 'is-active': isActive(item) }"
          >
            <el-icon :size="19"><component :is="item.icon" /></el-icon>
            <span>{{ item.label }}</span>
            <span v-if="item.to === '/cart' && cart.count" class="nav-badge">
              {{ cart.count > 99 ? '99+' : cart.count }}
            </span>
            <span
              v-if="item.to === '/friends' && friendBadgeCount"
              class="nav-badge"
              :title="`${unread} 条聊天未读 · ${friendRequestCount} 条好友申请`"
            >
              {{ friendBadgeCount > 99 ? '99+' : friendBadgeCount }}
            </span>
            <span v-if="item.to === '/inbox' && unreadCount" class="nav-badge">
              {{ unreadCount > 99 ? '99+' : unreadCount }}
            </span>
            <span v-if="item.to === '/orders' && ongoingOrderCount" class="nav-badge">
              {{ ongoingOrderCount > 99 ? '99+' : ongoingOrderCount }}
            </span>
          </router-link>
        </div>
      </nav>

      <div class="sidebar__footer">
        <div v-if="auth.user" class="sidebar-user">
          <img
            v-if="auth.user.avatarUrl && !avatarFailed"
            class="avatar-photo"
            :src="auth.user.avatarUrl"
            alt=""
            :style="{ width: '38px', height: '38px' }"
            @error="avatarFailed = true"
          />
          <span v-else class="avatar-initial" :style="{ width: '38px', height: '38px', fontSize: '15px' }">
            {{ initial }}
          </span>
          <div class="sidebar-user__meta">
            <strong class="ellipsis">{{ auth.user.nickname }}</strong>
            <span>{{ ROLE_LABEL[auth.user.roleId] ?? '用户' }}</span>
          </div>
          <el-tooltip content="退出登录" placement="top">
            <button type="button" class="icon-btn" @click="handleCommand('logout')">
              <el-icon :size="18"><SwitchButton /></el-icon>
            </button>
          </el-tooltip>
        </div>
        <div v-else class="sidebar-guest">
          <p>登录后可以收藏、下单、发起拼单</p>
          <router-link to="/login" class="btn btn--primary btn--block" @click="drawerOpen = false">
            登录 / 注册
          </router-link>
        </div>
      </div>
    </aside>

    <button
      v-if="drawerOpen"
      type="button"
      class="sidebar-scrim"
      aria-label="关闭菜单"
      @click="drawerOpen = false"
    />

    <div class="app-main">
      <header class="topbar">
        <button type="button" class="icon-btn topbar__menu" aria-label="打开菜单" @click="drawerOpen = true">
          <el-icon :size="20"><Menu /></el-icon>
        </button>

        <span class="topbar__title">{{ title }}</span>

        <form class="topbar-search" @submit.prevent="handleSearch">
          <el-icon :size="17"><Search /></el-icon>
          <input v-model="keyword" placeholder="搜美食、店铺，比如「盖饭」" aria-label="搜索美食" />
          <button type="submit">搜索</button>
        </form>

        <div class="topbar__right">
          <router-link
            v-if="auth.user"
            to="/inbox"
            class="icon-btn topbar-bell"
            aria-label="消息中心"
            title="消息中心"
          >
            <el-badge :value="unreadCount" :hidden="!unreadCount" :max="99">
              <el-icon :size="18"><Bell /></el-icon>
            </el-badge>
          </router-link>
          <el-dropdown v-if="auth.user" trigger="click" @command="handleCommand">
            <button type="button" class="topbar-user">
              <img
                v-if="auth.user.avatarUrl && !avatarFailed"
                class="avatar-photo"
                :src="auth.user.avatarUrl"
                alt=""
                :style="{ width: '30px', height: '30px' }"
                @error="avatarFailed = true"
              />
              <span v-else class="avatar-initial" :style="{ width: '30px', height: '30px', fontSize: '13px' }">
                {{ initial }}
              </span>
              <span class="topbar-user__name">{{ auth.user.nickname }}</span>
              <el-icon :size="12"><ArrowDown /></el-icon>
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile">个人中心</el-dropdown-item>
                <el-dropdown-item command="orders">我的订单</el-dropdown-item>
                <el-dropdown-item
                  v-if="auth.user.roleId === ROLE.MERCHANT || auth.user.roleId === ROLE.ADMIN"
                  command="workspace"
                  divided
                >
                  {{ workspaceLabel }}
                </el-dropdown-item>
                <el-dropdown-item command="logout" divided>
                  <el-icon><SwitchButton /></el-icon>
                  退出登录
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <router-link v-else to="/login" class="btn btn--primary btn--sm">登录 / 注册</router-link>
        </div>
      </header>

      <main class="app-content">
        <router-view v-slot="{ Component }">
          <transition name="page" mode="out-in">
            <component :is="Component" />
          </transition>
        </router-view>
      </main>

      <footer class="app-footer">
        <span>校园食光 · 校园美食智能推荐与社交平台</span>
        <span class="app-footer__dot">·</span>
        <span>课程设计 Web 前端</span>
      </footer>
    </div>
  </div>
</template>

<style scoped>
.avatar-photo {
  flex: none;
  display: block;
  border-radius: 50%;
  object-fit: cover;
  background: var(--brand-soft);
}

.nav-badge {
  margin-left: auto;
  min-width: 20px;
  padding: 0 6px;
  border-radius: 99px;
  background: var(--brand);
  color: #fff;
  font-size: 11px;
  line-height: 20px;
  text-align: center;
  font-weight: 600;
}
</style>
