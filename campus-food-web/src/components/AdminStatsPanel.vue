<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue';
import * as echarts from 'echarts';
import { ElMessage } from 'element-plus';
import { getStatsDashboard } from '@/api/admin';
import { exportStats } from '@/api/community';
import { errText } from '@/api/http';
import { money } from '@/lib/format';
import type { AdminStatsDashboardVO } from '@/types';

type Range = [string, string];
type Chart = ReturnType<typeof echarts.init>;

function localDate(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

function initialRange(): Range {
  const end = new Date();
  const start = new Date(end);
  start.setDate(end.getDate() - 6);
  return [localDate(start), localDate(end)];
}

const range = ref<Range>(initialRange());
const data = ref<AdminStatsDashboardVO>();
const loading = ref(false);
const exporting = ref(false);
const error = ref<unknown>();

const userChartRef = ref<HTMLDivElement>();
const orderChartRef = ref<HTMLDivElement>();
const categoryChartRef = ref<HTMLDivElement>();
let userChart: Chart | undefined;
let orderChart: Chart | undefined;
let categoryChart: Chart | undefined;
let resizeObserver: ResizeObserver | undefined;

function resizeCharts() {
  userChart?.resize();
  orderChart?.resize();
  categoryChart?.resize();
}

async function load() {
  if (!range.value?.[0] || !range.value?.[1]) return;
  loading.value = true;
  error.value = undefined;
  try {
    data.value = await getStatsDashboard({
      from: range.value[0],
      to: range.value[1],
    });
    await nextTick();
    renderCharts();
  } catch (err) {
    error.value = err;
  } finally {
    loading.value = false;
  }
}

function renderCharts() {
  const current = data.value;
  if (!current) return;

  if (userChartRef.value) {
    userChart = userChart ?? echarts.init(userChartRef.value);
    userChart.setOption(
      {
        tooltip: { trigger: 'axis' },
        legend: { data: ['新增用户', '活跃用户'], top: 0 },
        grid: { left: 36, right: 16, top: 36, bottom: 28 },
        xAxis: {
          type: 'category',
          boundaryGap: false,
          data: current.trend.map((row) => row.statDate.slice(5)),
        },
        yAxis: { type: 'value', minInterval: 1 },
        series: [
          {
            name: '新增用户',
            type: 'line',
            smooth: true,
            data: current.trend.map((row) => row.newUsers),
            areaStyle: { opacity: 0.08 },
          },
          {
            name: '活跃用户',
            type: 'line',
            smooth: true,
            data: current.trend.map((row) => row.activeUsers),
          },
        ],
      },
      true,
    );
  }

  if (orderChartRef.value) {
    orderChart = orderChart ?? echarts.init(orderChartRef.value);
    orderChart.setOption(
      {
        tooltip: { trigger: 'axis' },
        legend: { data: ['有效订单', '实付金额'], top: 0 },
        grid: { left: 40, right: 50, top: 36, bottom: 28 },
        xAxis: {
          type: 'category',
          data: current.trend.map((row) => row.statDate.slice(5)),
        },
        yAxis: [
          { type: 'value', minInterval: 1, name: '单' },
          { type: 'value', name: '元' },
        ],
        series: [
          {
            name: '有效订单',
            type: 'bar',
            barMaxWidth: 18,
            data: current.trend.map((row) => row.orderCount),
            itemStyle: { color: '#f3a65a', borderRadius: [4, 4, 0, 0] },
          },
          {
            name: '实付金额',
            type: 'line',
            smooth: true,
            yAxisIndex: 1,
            data: current.trend.map((row) => row.payAmount),
            itemStyle: { color: '#d95d39' },
          },
        ],
      },
      true,
    );
  }

  if (categoryChartRef.value) {
    categoryChart = categoryChart ?? echarts.init(categoryChartRef.value);
    categoryChart.setOption(
      {
        tooltip: { trigger: 'item' },
        legend: { bottom: 0 },
        series: [
          {
            name: '分类销量',
            type: 'pie',
            radius: ['38%', '64%'],
            center: ['50%', '44%'],
            data: current.categorySales.map((row) => ({
              name: row.categoryName,
              value: row.quantity,
            })),
          },
        ],
      },
      true,
    );
  }
}

async function download() {
  if (!range.value?.[0] || !range.value?.[1]) return;
  exporting.value = true;
  try {
    const blob = await exportStats(range.value[0], range.value[1]);
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `平台日统计_${range.value.join('_')}.csv`;
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    exporting.value = false;
  }
}

function retentionText(value: number | undefined): string {
  return `${((value ?? 0) * 100).toFixed(1)}%`;
}

onMounted(() => {
  void load();
  window.addEventListener('resize', resizeCharts);
  if (typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver(resizeCharts);
    [userChartRef, orderChartRef, categoryChartRef].forEach((chartRef) => {
      if (chartRef.value) resizeObserver?.observe(chartRef.value);
    });
  }
});

onBeforeUnmount(() => {
  window.removeEventListener('resize', resizeCharts);
  resizeObserver?.disconnect();
  userChart?.dispose();
  orderChart?.dispose();
  categoryChart?.dispose();
});
</script>

<template>
  <div class="admin-stats">
    <div class="admin-stats__head">
      <div>
        <h3>运营数据看板</h3>
        <p>数据来自用户、登录日志、订单与菜品明细的实时聚合</p>
      </div>
      <div class="admin-stats__tools">
        <el-date-picker
          v-model="range"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          :clearable="false"
          @change="load"
        />
        <el-button :loading="exporting" @click="download">导出 CSV</el-button>
      </div>
    </div>

    <el-alert v-if="error" :title="errText(error)" type="error" :closable="false" />

    <div v-loading="loading">
      <div v-if="data" class="overview-cards">
        <div class="overview-card">
          <span>累计用户</span>
          <strong>{{ data.overview.userCount }}</strong>
        </div>
        <div class="overview-card">
          <span>累计商家</span>
          <strong>{{ data.overview.merchantCount }}</strong>
        </div>
        <div class="overview-card">
          <span>累计订单</span>
          <strong>{{ data.overview.orderCount }}</strong>
        </div>
        <div class="overview-card">
          <span>累计实付</span>
          <strong>{{ money(data.overview.payAmount) }}</strong>
        </div>
      </div>

      <div v-if="data" class="kpi-cards">
        <div class="kpi-card">
          <span>区间新增用户</span>
          <strong>{{ data.newUsers }}</strong>
        </div>
        <div class="kpi-card">
          <span>区间活跃用户</span>
          <strong>{{ data.activeUsers }}</strong>
        </div>
        <div class="kpi-card">
          <span>新用户 7 日留存率</span>
          <strong>{{ retentionText(data.retentionRate) }}</strong>
          <small>{{ data.retainedCount }} / {{ data.cohortCount }} 人</small>
        </div>
        <div class="kpi-card">
          <span>区间有效订单</span>
          <strong>{{ data.rangeOrderCount }}</strong>
        </div>
        <div class="kpi-card">
          <span>区间实付金额</span>
          <strong>{{ money(data.rangePayAmount) }}</strong>
        </div>
      </div>

      <div class="chart-grid">
        <section class="chart-card">
          <h4>用户趋势</h4>
          <div ref="userChartRef" class="chart-box" />
        </section>
        <section class="chart-card">
          <h4>订单与实付趋势</h4>
          <div ref="orderChartRef" class="chart-box" />
        </section>
      </div>

      <div class="chart-grid">
        <section class="chart-card">
          <h4>分类销量占比</h4>
          <div class="chart-wrap">
            <div ref="categoryChartRef" class="chart-box" />
            <p v-if="data && !data.categorySales.length" class="chart-empty">暂无分类销量</p>
          </div>
        </section>
        <section class="chart-card">
          <h4>商家实付排行</h4>
          <el-table :data="data?.merchantRanking ?? []" empty-text="暂无商家数据" size="small">
            <el-table-column type="index" label="#" width="42" />
            <el-table-column prop="shopName" label="店铺" min-width="120" />
            <el-table-column prop="orderCount" label="订单" width="70" />
            <el-table-column label="实付" width="100">
              <template #default="{ row }">{{ money(row.payAmount) }}</template>
            </el-table-column>
          </el-table>
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped>
.admin-stats__head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.admin-stats__head h3 {
  font-size: 16px;
  font-weight: 750;
}

.admin-stats__head p {
  margin-top: 4px;
  color: var(--ink-3);
  font-size: 11px;
}

.admin-stats__tools {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.overview-cards {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
  margin-bottom: 12px;
}

.overview-card,
.kpi-card {
  display: flex;
  flex-direction: column;
  gap: 5px;
  padding: 12px 14px;
  border-radius: 12px;
  border: 1px solid var(--line);
  background: #fff;
}

.overview-card span,
.kpi-card span {
  color: var(--ink-3);
  font-size: 11px;
}

.overview-card strong {
  font-size: 20px;
  font-weight: 800;
}

.kpi-cards {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 10px;
  margin-bottom: 16px;
}

.kpi-card {
  background: #fff8ef;
  border-color: #f1e2d1;
}

.kpi-card strong {
  font-size: 19px;
  font-weight: 800;
  color: var(--ink);
}

.kpi-card small {
  color: var(--ink-3);
  font-size: 10px;
}

.chart-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
  margin-bottom: 14px;
}

.chart-card {
  padding: 14px;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: #fff;
}

.chart-card h4 {
  font-size: 13px;
  margin-bottom: 8px;
}

.chart-wrap {
  position: relative;
}

.chart-box {
  width: 100%;
  height: 250px;
}

.chart-empty {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--ink-3);
  font-size: 12px;
  pointer-events: none;
}

@media (max-width: 900px) {
  .overview-cards {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .kpi-cards {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .chart-grid {
    grid-template-columns: 1fr;
  }
}
</style>
