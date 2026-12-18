import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router';
import { useAuthStore } from '@/stores/auth';
import { homeForRole } from '@/lib/session';

declare module 'vue-router' {
  interface RouteMeta {
    title?: string;
    requiresAuth?: boolean;
    roles?: number[];
  }
}

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { title: '登录 / 注册' },
  },
  {
    path: '/',
    component: () => import('@/components/AppLayout.vue'),
    children: [
      {
        path: '',
        name: 'home',
        component: () => import('@/views/HomeView.vue'),
        meta: { title: '发现美食' },
      },
      {
        path: 'search',
        name: 'search',
        component: () => import('@/views/SearchView.vue'),
        meta: { title: '搜索美食' },
      },
      {
        path: 'food/:id',
        name: 'food-detail',
        component: () => import('@/views/FoodDetailView.vue'),
        meta: { title: '美食详情' },
      },
      {
        path: 'orders',
        name: 'orders',
        component: () => import('@/views/OrdersView.vue'),
        meta: { title: '我的订单', requiresAuth: true },
      },
      {
        path: 'cart',
        name: 'cart',
        component: () => import('@/views/CartView.vue'),
        meta: { title: '购物车', requiresAuth: true },
      },
      {
        path: 'orders/:id',
        name: 'order-detail',
        component: () => import('@/views/OrderDetailView.vue'),
        meta: { title: '订单详情', requiresAuth: true },
      },
      {
        path: 'me',
        name: 'me',
        component: () => import('@/views/ProfileView.vue'),
        meta: { title: '个人中心', requiresAuth: true },
      },
      {
        path: 'inbox',
        name: 'inbox',
        component: () => import('@/views/InboxView.vue'),
        meta: { title: '消息中心', requiresAuth: true },
      },
      { path: 'people/:id', component: () => import('@/views/PublicProfileView.vue'), meta: { title: '同学资料', requiresAuth: true } },
      {
        path: 'friends',
        name: 'friends',
        component: () => import('@/views/FriendsView.vue'),
        meta: { title: '好友与聊天', requiresAuth: true },
      },
      {
        path: 'chat/:sessionId',
        name: 'chat',
        component: () => import('@/views/ChatView.vue'),
        meta: { title: '聊天', requiresAuth: true },
      },
      {
        path: 'meals',
        name: 'meals',
        component: () => import('@/views/MealsView.vue'),
        meta: { title: '拼单约饭' },
      },
      {
        path: 'meals/:id',
        name: 'meal-detail',
        component: () => import('@/views/MealDetailView.vue'),
        meta: { title: '拼单详情' },
      },
      {
        path: 'merchants',
        name: 'merchants',
        component: () => import('@/views/MerchantsView.vue'),
        meta: { title: '校园店铺' },
      },
      {
        path: 'merchants/:id',
        name: 'merchant-detail',
        component: () => import('@/views/MerchantDetailView.vue'),
        meta: { title: '店铺详情' },
      },
      {
        path: 'merchant',
        name: 'merchant-shop',
        component: () => import('@/views/merchant/MerchantShopView.vue'),
        meta: { title: '商家工作台', requiresAuth: true },
      },
      {
        path: 'merchant/foods',
        name: 'merchant-foods',
        component: () => import('@/views/merchant/MerchantFoodsView.vue'),
        meta: { title: '菜品管理', requiresAuth: true, roles: [2] },
      },
      { path: 'merchant/campaigns', component: () => import('@/views/merchant/CampaignsView.vue'), meta: { title: '营销活动', requiresAuth: true, roles: [2] } },
      {
        path: 'merchant/orders',
        name: 'merchant-orders',
        component: () => import('@/views/merchant/MerchantOrdersView.vue'),
        meta: { title: '店铺订单', requiresAuth: true, roles: [2] },
      },
      {
        path: 'admin',
        redirect: '/admin/merchants',
      },
      {
        path: 'admin/merchants',
        name: 'admin-merchants',
        component: () => import('@/views/admin/AdminMerchantsView.vue'),
        meta: { title: '商家审核', requiresAuth: true, roles: [3] },
      },
      {
        path: 'admin/users',
        name: 'admin-users',
        component: () => import('@/views/admin/AdminUsersView.vue'),
        meta: { title: '用户管理', requiresAuth: true, roles: [3] },
      },
      {
        path: 'admin/more',
        name: 'admin-more',
        component: () => import('@/views/admin/AdminMoreView.vue'),
        meta: { title: '平台运营', requiresAuth: true, roles: [3] },
      },
    ],
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'not-found',
    component: () => import('@/views/NotFoundView.vue'),
    meta: { title: '页面不存在' },
  },
];

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 }),
});

router.beforeEach((to) => {
  const auth = useAuthStore();

  if (to.meta.requiresAuth && !auth.isLoggedIn) {
    return { name: 'login', query: { redirect: to.fullPath } };
  }

  if (to.meta.roles?.length && auth.user && !to.meta.roles.includes(auth.user.roleId)) {
    return homeForRole(auth.user.roleId);
  }

  if (to.name === 'login' && auth.user) {
    return homeForRole(auth.user.roleId);
  }

  return true;
});

router.afterEach((to) => {
  document.title = `${to.meta.title ?? '校园食光'} · 校园食光`;
});

export default router;
