<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import * as echarts from 'echarts';
import { ElMessage, ElMessageBox, ElNotification } from 'element-plus';
import { Shop } from '@element-plus/icons-vue';
import {
  acceptOrder,
  cancelOrder,
  completeOrder,
  deliverOrder,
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
type Chart = ReturnType<typeof echarts.init>;
const categoryChartRef = ref<HTMLDivElement>();
const foodChartRef = ref<HTMLDivElement>();
let categoryChart: Chart | undefined;
let foodChart: Chart | undefined;
let resizeObserver: ResizeObserver | undefined;
const hideEmptyDays = ref(false);
const maxDailyOrders = computed(() =>
  Math.max(1, ...(stats.value?.daily ?? []).map((day) => day.orderCount ?? 0)),
);
const emptyDayCount = computed(
  () => (stats.value?.daily ?? []).filter((day) => (day.orderCount ?? 0) <= 0).length,
);
const visibleDaily = computed(() => {
  const rows = stats.value?.daily ?? [];
  return hideEmptyDays.value ? rows.filter((day) => (day.orderCount ?? 0) > 0) : rows;
});
const foodStats = computed(() => {
  const current = stats.value;
  const rows = current?.foods?.length ? current.foods : current?.topFoods ?? [];
  return rows.map((row) => ({
    foodId: row.foodId,
    foodName: row.foodName,
    categoryName: row.categoryName ?? '—',
    orderCount: row.orderCount ?? 0,
    quantity: row.quantity ?? 0,
    amount: row.amount ?? 0,
  }));
});
const totalQuantity = computed(() =>
  foodStats.value.reduce((sum, row) => sum + Number(row.quantity || 0), 0),
);
const avgOrderAmount = computed(() => {
  const count = stats.value?.orderCount ?? 0;
  return count > 0 ? (stats.value?.payAmount ?? 0) / count : 0;
});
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
    await nextTick();
    renderCharts();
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

function foodShare(quantity: number): string {
  if (!totalQuantity.value) return '—';
  return `${((quantity / totalQuantity.value) * 100).toFixed(1)}%`;
}

function foodAvgPrice(quantity: number, amount: number): number {
  return quantity > 0 ? amount / quantity : 0;
}

function resizeCharts() {
  categoryChart?.resize();
  foodChart?.resize();
}

function renderCharts() {
  const categories = stats.value?.categories ?? [];
  const foods = foodStats.value.slice(0, 8);

  if (categoryChartRef.value) {
    categoryChart = categoryChart ?? echarts.init(categoryChartRef.value);
    categoryChart.setOption(
      {
        tooltip: { trigger: 'item', formatter: '{b}<br/>销量 {c}（{d}%）' },
        legend: { type: 'scroll', bottom: 0 },
        series: [
          {
            name: '分类销量',
            type: 'pie',
            radius: ['42%', '68%'],
            center: ['50%', '43%'],
            label: { formatter: '{b}\n{d}%' },
            data: categories.map((row) => ({ name: row.categoryName, value: row.quantity })),
          },
        ],
      },
      true,
    );
  }

  if (foodChartRef.value) {
    foodChart = foodChart ?? echarts.init(foodChartRef.value);
    // 横向条形图从下往上画，先反转保证销量最高的排在最上面
    const ordered = [...foods].reverse();
    foodChart.setOption(
      {
        tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
        grid: { left: 96, right: 36, top: 10, bottom: 28 },
        xAxis: { type: 'value', minInterval: 1, name: '销量' },
        yAxis: {
          type: 'category',
          data: ordered.map((row) => row.foodName),
          axisLabel: { width: 84, overflow: 'truncate' },
        },
        series: [
          {
            name: '销量',
            type: 'bar',
            barMaxWidth: 18,
            data: ordered.map((row) => row.quantity),
            itemStyle: { color: '#f3a65a', borderRadius: [0, 4, 4, 0] },
            label: { show: true, position: 'right' },
          },
        ],
      },
      true,
    );
  }
}

watch([status, page], () => void load(), { immediate: true });

onMounted(() => {
  void loadStats();
  void pollPending();
  pollTimer = window.setInterval(() => void pollPending(), 20000);
  window.addEventListener('resize', resizeCharts);
  if (typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver(resizeCharts);
    [categoryChartRef, foodChartRef].forEach((chartRef) => {
      if (chartRef.value) resizeObserver?.observe(chartRef.value);
    });
  }
});

onBeforeUnmount(() => {
  if (pollTimer) window.clearInterval(pollTimer);
  window.removeEventListener('resize', resizeCharts);
  resizeObserver?.disconnect();
  categoryChart?.dispose();
  foodChart?.dispose();
});

function selectStatus(value: string) {
  status.value = value;
  page.value = 1;
}

async function act(order: OrderSummaryVO, action: 'accept' | 'cancel' | 'deliver' | 'complete') {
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
    if (action === 'deliver') await deliverOrder(order.orderId);
    if (action === 'complete') await completeOrder(order.orderId);
    ElMessage.success(
      action === 'accept'
        ? '已接单'
        : action === 'deliver'
          ? '已开始配送'
          : action === 'cancel'
            ? '订单已取消'
            : '订单已完成',
    );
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
      description="用户下单后进入待接单；接单后可开始配送，配送完成后再点完成订单。页面每 20 秒检查一次新订单。"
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
          <p>统计已支付、已接单、配送中、已完成订单</p>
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
          <span>菜品销量</span>
          <strong>{{ totalQuantity }}</strong>
        </div>
        <div class="stat-card">
          <span>平均客单价</span>
          <strong>{{ money(avgOrderAmount) }}</strong>
        </div>
        <div class="stat-card">
          <span>待接单</span>
          <strong>{{ pendingCount }}</strong>
        </div>
      </div>

      <div class="stats-grid">
        <section class="stats-block">
          <div class="stats-block__head">
            <h4>每日订单</h4>
            <label class="daily-toggle">
              <el-switch
                v-model="hideEmptyDays"
                size="small"
                aria-label="收起无订单日期"
              />
              <span>收起无订单日期</span>
            </label>
          </div>
          <div v-if="visibleDaily.length" class="daily-chart">
            <div v-for="day in visibleDaily" :key="day.statDate" class="daily-row">
              <span>{{ day.statDate.slice(5) }}</span>
              <div class="daily-bar"><i :style="{ width: dailyBarWidth(day.orderCount) }"></i></div>
              <em>{{ day.orderCount }} 单 · {{ money(day.payAmount) }}</em>
            </div>
          </div>
          <p v-else class="stat-empty">
            {{ hideEmptyDays && stats?.daily?.length ? '所选日期内没有订单' : '暂无数据' }}
          </p>
          <p v-if="hideEmptyDays && emptyDayCount" class="daily-hint">
            已收起 {{ emptyDayCount }} 天无订单日期
          </p>
        </section>

        <section class="stats-block">
          <h4>分类销量占比</h4>
          <div class="chart-wrap">
            <div ref="categoryChartRef" class="stats-chart" role="img" aria-label="分类销量饼状图" />
            <p v-if="!stats?.categories?.length" class="stat-empty chart-empty">暂无数据</p>
          </div>
        </section>

        <section class="stats-block stats-block--wide">
          <h4>菜品销量排行 TOP 8</h4>
          <div class="chart-wrap">
            <div ref="foodChartRef" class="stats-chart" role="img" aria-label="菜品销量条形图" />
            <p v-if="!foodStats.length" class="stat-empty chart-empty">暂无数据</p>
          </div>
        </section>
      </div>

      <section class="stats-block food-detail">
        <div class="food-detail__head">
          <h4>菜品销售明细</h4>
          <span>共 {{ foodStats.length }} 道菜 · 销量合计 {{ totalQuantity }} 份</span>
        </div>
        <div v-if="foodStats.length" class="stat-table-scroll">
          <table class="stat-table stat-table--foods">
            <thead>
              <tr>
                <th>排名</th>
                <th>菜品</th>
                <th>分类</th>
                <th>订单数</th>
                <th>销量</th>
                <th>销售额</th>
                <th>销量占比</th>
                <th>均价</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(item, index) in foodStats" :key="`${item.foodId ?? item.foodName}-${index}`">
                <td>{{ index + 1 }}</td>
                <td>{{ item.foodName }}</td>
                <td>{{ item.categoryName }}</td>
                <td>{{ item.orderCount }}</td>
                <td>{{ item.quantity }}</td>
                <td>{{ money(item.amount) }}</td>
                <td>{{ foodShare(item.quantity) }}</td>
                <td>{{ money(foodAvgPrice(item.quantity, item.amount)) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="stat-empty">暂无菜品销量数据</p>
      </section>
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
              :loading="actingId === order.orderId && actingAction === 'deliver'"
              @click="act(order, 'deliver')"
            >
              开始配送
            </el-button>
            <el-button
              v-if="order.status === 'DELIVERING'"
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
  grid-template-columns: repeat(5, minmax(0, 1fr));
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

.stats-block__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}

.stats-block__head h4 {
  margin-bottom: 0;
}

.daily-toggle {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--ink-3);
  font-size: 11px;
  cursor: pointer;
  user-select: none;
}

.stats-block--wide {
  grid-column: 1 / -1;
}

.chart-wrap {
  position: relative;
}

.stats-chart {
  width: 100%;
  height: 240px;
}

.chart-empty {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  pointer-events: none;
}

.food-detail {
  margin-top: 16px;
}

.food-detail__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}

.food-detail__head h4 {
  margin-bottom: 0;
}

.food-detail__head span {
  color: var(--ink-3);
  font-size: 11px;
}

.stat-table-scroll {
  overflow-x: auto;
}

.stat-table--foods {
  min-width: 680px;
}

.stat-table--foods th:nth-child(n + 4),
.stat-table--foods td:nth-child(n + 4) {
  text-align: right;
  white-space: nowrap;
}

.daily-chart {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-height: 240px;
  overflow-y: auto;
  padding-right: 4px;
  overscroll-behavior: contain;
  scrollbar-width: thin;
  scrollbar-color: #e3cdb7 transparent;
}

.daily-row {
  display: grid;
  grid-template-columns: 40px 1fr 112px;
  align-items: center;
  gap: 8px;
  flex: 0 0 auto;
  font-size: 11px;
  color: var(--ink-3);
}

.daily-row em {
  font-style: normal;
  text-align: right;
  white-space: nowrap;
}

.daily-hint {
  margin-top: 6px;
  color: var(--ink-3);
  font-size: 10.5px;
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
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
