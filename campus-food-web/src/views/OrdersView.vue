<script setup lang="ts">
import { ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { Shop } from '@element-plus/icons-vue';
import { listOrders } from '@/api/order';
import { errText } from '@/api/http';
import { DELIVERY_LABEL, formatDateTime, money, ORDER_STATUS_USER_OPTIONS } from '@/lib/format';
import type { OrderSummaryVO, PageVO } from '@/types';
import PageHeader from '@/components/PageHeader.vue';
import StatusTag from '@/components/StatusTag.vue';

const router = useRouter();

const status = ref('');
const page = ref(1);
const size = 8;
const data = ref<PageVO<OrderSummaryVO>>();
const loading = ref(true);
const error = ref<unknown>();

async function load() {
  loading.value = true;
  error.value = undefined;
  try {
    data.value = await listOrders({ status: status.value || undefined, page: page.value, size });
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
</script>

<template>
  <div class="page">
    <PageHeader
      eyebrow="MY ORDERS"
      title="我的订单"
      description="下单后可在这里查看接单、配送与完成进度。"
    >
      <template #actions>
        <el-button @click="router.push('/')">去逛逛</el-button>
      </template>
    </PageHeader>

    <div class="chips" style="margin-bottom: 18px">
      <button
        v-for="option in ORDER_STATUS_USER_OPTIONS"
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
        <el-empty description="还没有订单，去挑一份好吃的吧">
          <el-button type="primary" @click="router.push('/')">去发现美食</el-button>
        </el-empty>
      </div>

      <article v-for="order in data?.list ?? []" :key="order.orderId" class="order-card card">
        <div class="order-card__head">
          <div>
            <span class="order-card__no">订单号 {{ order.orderNo }}</span>
            <span class="order-card__time">{{ formatDateTime(order.createdAt) }}</span>
          </div>
          <StatusTag kind="order" :value="order.status" user-view />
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
          <el-button size="small" type="primary" plain @click="router.push(`/orders/${order.orderId}`)">
            查看详情
          </el-button>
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
