<script setup lang="ts">
import { ref, watch } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { Shop } from '@element-plus/icons-vue';
import { acceptOrder, cancelOrder, completeOrder, listMerchantOrders } from '@/api/order';
import { errText } from '@/api/http';
import { DELIVERY_LABEL, formatDateTime, money, ORDER_STATUS_OPTIONS } from '@/lib/format';
import type { OrderSummaryVO, PageVO } from '@/types';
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

watch([status, page], () => void load(), { immediate: true });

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
      description="用户下单后会直接进入待接单；接单、完成或取消都在这里操作。"
    >
      <template #actions>
        <el-button @click="load">刷新</el-button>
        <el-button @click="$router.push('/merchant/foods')">菜品管理</el-button>
      </template>
    </PageHeader>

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
