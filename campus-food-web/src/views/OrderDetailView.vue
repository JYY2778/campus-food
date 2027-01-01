<script setup lang="ts">
import { computed } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ArrowLeft } from '@element-plus/icons-vue';
import { getOrder } from '@/api/order';
import { errText } from '@/api/http';
import { useAsyncData } from '@/lib/useAsyncData';
import { DELIVERY_LABEL, formatDateTime, money } from '@/lib/format';
import StatusTag from '@/components/StatusTag.vue';

const route = useRoute();
const router = useRouter();

const orderId = computed(() => Number(route.params.id));
const { data: order, loading, error, reload } = useAsyncData(
  () => getOrder(orderId.value),
  [orderId],
);

const timeline = computed(() => {
  const value = order.value;
  if (!value) return [] as { label: string; time?: string; type: 'primary' | 'success' | 'warning' | 'info' | 'danger' }[];
  const events: {
    label: string;
    time?: string;
    type: 'primary' | 'success' | 'warning' | 'info' | 'danger';
  }[] = [
    { label: '提交订单', time: formatDateTime(value.createdAt), type: 'primary' },
  ];
  if (value.paidAt) events.push({ label: '支付成功', time: formatDateTime(value.paidAt), type: 'success' });
  if (value.acceptedAt) events.push({ label: '商家已接单', time: formatDateTime(value.acceptedAt), type: 'success' });
  if (value.status === 'DELIVERING') events.push({ label: '商家开始配送', type: 'primary' });
  if (value.completedAt) events.push({ label: '订单已完成', time: formatDateTime(value.completedAt), type: 'success' });
  if (value.cancelledAt) events.push({ label: '订单已取消', time: formatDateTime(value.cancelledAt), type: 'danger' });
  return events;
});
</script>

<template>
  <div class="page">
    <button type="button" class="back-link" @click="router.push('/orders')">
      <el-icon><ArrowLeft /></el-icon>
      我的订单
    </button>

    <div v-if="loading" class="card loading-block">
      <span class="spinner" />
      正在加载订单…
    </div>

    <div v-else-if="error" class="card empty-card">
      <el-empty :description="errText(error)">
        <el-button type="primary" @click="reload">重新加载</el-button>
        <el-button @click="router.push('/orders')">回订单列表</el-button>
      </el-empty>
    </div>

    <div v-else-if="order" class="order-detail">
      <section class="card card--pad">
        <div class="order-detail__head">
          <div>
            <h2>订单 {{ order.orderNo }}</h2>
            <p>下单时间 {{ formatDateTime(order.createdAt) }}</p>
          </div>
          <StatusTag kind="order" :value="order.status" user-view />
        </div>

        <el-alert
          v-if="order.status === 'CANCELLED'"
          type="info"
          show-icon
          :closable="false"
          title="订单已取消"
          :description="order.cancelReason || '商家取消了这一单'"
          style="margin-bottom: 18px"
        />
        <el-alert
          v-if="order.status === 'DELIVERING'"
          type="success"
          show-icon
          :closable="false"
          title="订单配送中"
          description="商家已开始配送，请留意配送通知。"
          style="margin-bottom: 18px"
        />

        <el-descriptions :column="2" border>
          <el-descriptions-item label="店铺">{{ order.shopName }}</el-descriptions-item>
          <el-descriptions-item label="取餐方式">
            {{ DELIVERY_LABEL[order.deliveryType] ?? '—' }}
          </el-descriptions-item>
          <el-descriptions-item label="配送地址" :span="2">
            {{ order.deliveryAddress || '到店自提，无需配送' }}
          </el-descriptions-item>
          <el-descriptions-item label="备注" :span="2">
            {{ order.remark || '无' }}
          </el-descriptions-item>
          <el-descriptions-item label="订单状态" :span="2">
            <StatusTag kind="order" :value="order.status" user-view />
          </el-descriptions-item>
        </el-descriptions>

        <div class="order-detail__items">
          <h3>菜品明细</h3>
          <el-table :data="order.items" size="small">
            <el-table-column prop="foodName" label="菜品" min-width="180" />
            <el-table-column label="单价" width="100">
              <template #default="{ row }">{{ money(row.unitPrice) }}</template>
            </el-table-column>
            <el-table-column prop="quantity" label="数量" width="80" align="center" />
            <el-table-column label="小计" width="110" align="right">
              <template #default="{ row }">{{ money(row.amount) }}</template>
            </el-table-column>
          </el-table>

          <div class="order-total">
            <span>商品合计 {{ money(order.totalAmount) }}<template v-if="order.totalAmount > order.payAmount"> · 已减 {{ money(order.totalAmount - order.payAmount) }}</template> · 实付</span>
            <strong>{{ money(order.payAmount) }}</strong>
          </div>
        </div>
      </section>

      <aside class="card card--pad timeline-card">
        <h3>订单进度</h3>
        <el-timeline>
          <el-timeline-item
            v-for="(event, index) in timeline"
            :key="event.label"
            :timestamp="event.time"
            :type="event.type"
            :hollow="index !== timeline.length - 1"
          >
            {{ event.label }}
          </el-timeline-item>
        </el-timeline>
      </aside>
    </div>
  </div>
</template>
