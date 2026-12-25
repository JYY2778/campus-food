<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { ElMessage, ElMessageBox, ElNotification } from 'element-plus';
import { Shop } from '@element-plus/icons-vue';
import {
  acceptOrder,
  cancelOrder,
  completeOrder,
  getMerchantOrderStats,
  listMerchantOrders,
} from '@/api/order';
import { errText } from '@/api/http';
import { DELIVERY_LABEL, formatDateTime, money, ORDER_STATUS_OPTIONS } from '@/lib/format';
import type { MerchantOrderStatsVO, OrderSummaryVO, PageVO } from '@/types';
import PageHeader from '@/components/PageHeader.vue';
import StatusTag from '@/components/StatusTag.vue';

const status = ref('');
const page = ref(1);
const size = 8;
const data = ref<PageVO<OrderSummaryVO>>();
const loading = ref(true);
const error = ref<unknown>();

const actingId = ref<number | null>(null);
const actingAction = ref('');
const stats = ref<MerchantOrderStatsVO>();
const statsLoading = ref(false);
const pendingCount = ref(0);
const range = ref<[string, string]>(initialRange());
const maxDailyOrders = computed(() =>
  Math.max(1, ...(stats.value?.daily ?? []).map((day) => day.orderCount ?? 0)),
);
let pollTimer: number | undefined;
let lastPending = -1;

function localDate(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

function initialRange(): [string, string] {
  const end = new Date();
  const start = new Date(end);
  start.setDate(end.getDate() - 6);
  return [localDate(start), localDate(end)];
}

async function load() {
  loading.value = true;
  error.value = undefined;
  try {
    data.value = await listMerchantOrders({
      status: status.value || undefined,
      page: page.value,
      size,
    });
  } catch (err) {
    error.value = err;
  } finally {
    loading.value = false;
  }
}

async function loadStats() {
  if (!range.value?.[0] || !range.value?.[1]) return;
  statsLoading.value = true;
  try {
    stats.value = await getMerchantOrderStats({
      from: range.value[0],
      to: range.value[1],
    });
    pendingCount.value = stats.value?.pendingCount ?? pendingCount.value;
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    statsLoading.value = false;
  }
}

async function pollPending() {
  try {
    const result = await listMerchantOrders({ status: 'PAID', page: 1, size: 1 });
    const count = result.total ?? 0;
    pendingCount.value = count;
    if (lastPending >= 0 && count > lastPending) {
      ElNotification({
        title: '有新订单',
        message: `当前有 ${count} 个待接单订单，请及时处理。`,
        type: 'warning',
      });
      void load();
      void loadStats();
    }
    lastPending = count;
  } catch {
    // 轮询失败不打断页面
  }
}

function refreshAll() {
  void load();
  void loadStats();
  void pollPending();
}

function dailyBarWidth(count: number): string {
  return `${Math.round(((count ?? 0) / maxDailyOrders.value) * 100)}%`;
}

watch([status, page], () => void load(), { immediate: true });

onMounted(() => {
  void loadStats();
  void pollPending();
  pollTimer = window.setInterval(() => void pollPending(), 20000);
});

onBeforeUnmount(() => {
  if (pollTimer) window.clearInterval(pollTimer);
});

function selectStatus(value: string) {
  status.value = value;
  page.value = 1;
}

async function act(order: OrderSummaryVO, action: 'accept' | 'cancel' | 'complete') {
  let cancelReason = '';
  if (action === 'cancel') {
    try {
      const result = await ElMessageBox.prompt(`取消后库存将回补，确定取消订单 ${order.orderNo} 吗？`, '取消订单', {
        type: 'warning',
        confirmButtonText: '确认取消',
        cancelButtonText: '再想想',
        inputType: 'textarea',
        inputPlaceholder: '请填写取消原因（必填，最多 255 字）',
        inputValidator: (value: string) => {
          const text = (value ?? '').trim();
          if (!text) return '请填写取消原因';
          if (text.length > 255) return '取消原因不能超过 255 字';
          return true;
        },
      });
      cancelReason = (result.value ?? '').trim();
    } catch {
      return;
    }
  }

  actingId.value = order.orderId;
  actingAction.value = action;
  try {
    if (action === 'accept') await acceptOrder(order.orderId);
    if (action === 'cancel') await cancelOrder(order.orderId, cancelReason);
    if (action === 'complete') await completeOrder(order.orderId);
    ElMessage.success(action === 'accept' ? '已接单' : action === 'cancel' ? '订单已取消' : '订单已完成');
    await load();
    void loadStats();
    void pollPending();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    actingId.value = null;
    actingAction.value = '';
  }
}
</script>

<template>
  <div class="page">
    <PageHeader
      eyebrow="ORDERS"
      title="店铺订单"
      description="用户下单后会直接进入待接单；接单、完成或取消都在这里操作。页面每 20 秒检查一次新订单。"
    >
      <template #actions>
        <el-button @click="refreshAll">刷新</el-button>
        <el-button @click="$router.push('/merchant/foods')">菜品管理</el-button>
      </template>
    </PageHeader>

    <div v-loading="statsLoading" class="merchant-stats card card--pad">
      <div class="merchant-stats__head">
        <div>
          <h3>经营数据</h3>
          <p>统计已支付、已接单、已完成订单</p>
        </div>
        <el-date-picker
          v-model="range"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          :clearable="false"
          @change="loadStats"
        />
      </div>

      <div class="stats-cards">
        <div class="stat-card">
          <span>有效订单</span>
          <strong>{{ stats?.orderCount ?? 0 }}</strong>
        </div>
        <div class="stat-card">
          <span>实付总额</span>
          <strong>{{ money(stats?.payAmount ?? 0) }}</strong>
        </div>
        <div class="stat-card">
          <span>待接单</span>
          <strong>{{ pendingCount }}</strong>
        </div>
      </div>

      <div class="stats-grid">
        <section class="stats-block">
          <h4>每日订单</h4>
          <div v-if="stats?.daily?.length" class="daily-chart">
            <div v-for="day in stats.daily" :key="day.statDate" class="daily-row">
              <span>{{ day.statDate.slice(5) }}</span>
              <div class="daily-bar"><i :style="{ width: dailyBarWidth(day.orderCount) }"></i></div>
              <em>{{ day.orderCount }} 单</em>
            </div>
          </div>
          <p v-else class="stat-empty">暂无数据</p>
        </section>

        <section class="stats-block">
          <h4>分类销量</h4>
          <table v-if="stats?.categories?.length" class="stat-table">
            <thead>
              <tr>
                <th>分类</th>
                <th>销量</th>
                <th>金额</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in stats.categories" :key="item.categoryName">
                <td>{{ item.categoryName }}</td>
                <td>{{ item.quantity }}</td>
                <td>{{ money(item.amount) }}</td>
              </tr>
            </tbody>
          </table>
          <p v-else class="stat-empty">暂无数据</p>
        </section>

        <section class="stats-block">
          <h4>热销菜品</h4>
          <table v-if="stats?.topFoods?.length" class="stat-table">
            <thead>
              <tr>
                <th>菜品</th>
                <th>销量</th>
                <th>金额</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in stats.topFoods" :key="item.foodName">
                <td>{{ item.foodName }}</td>
                <td>{{ item.quantity }}</td>
                <td>{{ money(item.amount) }}</td>
              </tr>
            </tbody>
          </table>
          <p v-else class="stat-empty">暂无数据</p>
        </section>
      </div>
    </div>

    <div class="chips" style="margin-bottom: 18px">
      <button
        v-for="option in ORDER_STATUS_OPTIONS"
        :key="option.value"
        type="button"
        class="chip"
        :class="{ 'is-active': status === option.value }"
        @click="selectStatus(option.value)"
      >
        {{ option.label }}
      </button>
    </div>

    <div v-loading="loading" class="order-list">
      <div v-if="error" class="card empty-card">
        <el-empty :description="errText(error)">
          <el-button type="primary" @click="load">重新加载</el-button>
        </el-empty>
      </div>

      <div v-else-if="!loading && !(data?.list.length)" class="card empty-card">
        <el-empty description="暂时没有这个状态的订单" />
      </div>

      <article v-for="order in data?.list ?? []" :key="order.orderId" class="order-card card">
        <div class="order-card__head">
          <div>
            <span class="order-card__no">订单号 {{ order.orderNo }}</span>
            <span class="order-card__time">{{ formatDateTime(order.createdAt) }}</span>
          </div>
          <StatusTag kind="order" :value="order.status" />
        </div>
        <div class="order-card__body">
          <div class="order-card__shop">
            <el-icon><Shop /></el-icon>
            {{ order.shopName }}
            <span class="order-card__delivery">
              {{ DELIVERY_LABEL[order.deliveryType] ?? '—' }}
            </span>
          </div>
          <div class="order-card__amount">
            <small>实付</small>
            <strong>{{ money(order.payAmount) }}</strong>
          </div>
        </div>
        <div class="order-card__foot">
          <span>下单于 {{ formatDateTime(order.createdAt) }}</span>
          <div class="order-card__actions">
            <el-button
              v-if="order.status === 'PAID'"
              size="small"
              type="primary"
              :loading="actingId === order.orderId && actingAction === 'accept'"
              @click="act(order, 'accept')"
            >
              接单
            </el-button>
            <el-button
              v-if="order.status === 'ACCEPTED'"
              size="small"
              type="primary"
              :loading="actingId === order.orderId && actingAction === 'complete'"
              @click="act(order, 'complete')"
            >
              完成订单
            </el-button>
            <el-button
              v-if="order.status === 'PAID'"
              size="small"
              type="danger"
              plain
              :loading="actingId === order.orderId && actingAction === 'cancel'"
              @click="act(order, 'cancel')"
            >
              取消订单
            </el-button>
            <span v-if="order.status === 'COMPLETED'" class="muted" style="font-size: 11px">
              已完成
            </span>
            <span v-if="order.status === 'CANCELLED'" class="muted" style="font-size: 11px">
              已取消
            </span>
          </div>
        </div>
      </article>
    </div>

    <el-pagination
      v-if="(data?.total ?? 0) > size"
      v-model:current-page="page"
      background
      layout="prev, pager, next, total"
      :total="data?.total ?? 0"
      :page-size="size"
    />
  </div>
</template>

<style scoped>
.merchant-stats {
  margin-bottom: 18px;
}

.merchant-stats__head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.merchant-stats__head h3 {
  font-size: 15px;
  font-weight: 750;
}

.merchant-stats__head p {
  margin-top: 4px;
  color: var(--ink-3);
  font-size: 11px;
}

.stats-cards {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}

.stat-card {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 12px 14px;
  border-radius: 12px;
  background: #fff8ef;
  border: 1px solid #f1e2d1;
}

.stat-card span {
  color: var(--ink-3);
  font-size: 11px;
}

.stat-card strong {
  font-size: 19px;
  font-weight: 800;
  color: var(--ink);
}

.stats-grid {
  display: grid;
  grid-template-columns: 1.2fr 1fr;
  gap: 16px;
  margin-top: 16px;
}

.stats-block h4 {
  font-size: 12px;
  margin-bottom: 8px;
}

.daily-chart {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.daily-row {
  display: grid;
  grid-template-columns: 40px 1fr 48px;
  align-items: center;
  gap: 8px;
  font-size: 11px;
  color: var(--ink-3);
}

.daily-row em {
  font-style: normal;
  text-align: right;
}

.daily-bar {
  height: 8px;
  border-radius: 999px;
  background: #f1ece5;
  overflow: hidden;
}

.daily-bar i {
  display: block;
  height: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, #f3a65a, #e8693f);
}

.stat-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 11px;
}

.stat-table th,
.stat-table td {
  padding: 6px 4px;
  border-bottom: 1px solid var(--line);
  text-align: left;
}

.stat-table th {
  color: var(--ink-3);
  font-weight: 600;
}

.stat-empty {
  color: var(--ink-3);
  font-size: 11px;
}

@media (max-width: 760px) {
  .stats-grid {
    grid-template-columns: 1fr;
  }

  .stats-cards {
    grid-template-columns: 1fr;
  }
}
</style>
