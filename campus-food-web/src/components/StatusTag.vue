<script setup lang="ts">
import { computed } from 'vue';

type Kind = 'order' | 'meal' | 'audit' | 'shop' | 'food' | 'role' | 'privacy';
type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger';

const props = withDefaults(
  defineProps<{ kind: Kind; value: string | number | null | undefined; userView?: boolean }>(),
  { userView: false },
);

const MAPS: Record<Kind, Record<string, { label: string; type: TagType }>> = {
  order: {
    PENDING_PAY: { label: '待支付', type: 'warning' },
    PAID: { label: '待接单', type: 'warning' },
    ACCEPTED: { label: '已接单', type: 'primary' },
    DELIVERING: { label: '配送中', type: 'primary' },
    COMPLETED: { label: '已完成', type: 'success' },
    CANCELLED: { label: '已取消', type: 'info' },
  },
  meal: {
    '0': { label: '报名中', type: 'success' },
    '1': { label: '已满员', type: 'warning' },
    '2': { label: '进行中', type: 'primary' },
    '3': { label: '已结束', type: 'info' },
    '4': { label: '已取消', type: 'danger' },
    '5': { label: '已截止', type: 'warning' },
  },
  audit: {
    '0': { label: '待审核', type: 'warning' },
    '1': { label: '已通过', type: 'success' },
    '2': { label: '已驳回', type: 'danger' },
    '3': { label: '已取消资格', type: 'info' },
  },
  shop: {
    '0': { label: '未开业', type: 'info' },
    '1': { label: '营业中', type: 'success' },
    '2': { label: '停业', type: 'warning' },
  },
  food: {
    '1': { label: '已上架', type: 'success' },
    '2': { label: '已下架', type: 'info' },
  },
  role: {
    '1': { label: '学生', type: 'primary' },
    '2': { label: '商家', type: 'warning' },
    '3': { label: '管理员', type: 'danger' },
  },
  privacy: {
    '0': { label: '仅自己', type: 'info' },
    '1': { label: '公开', type: 'success' },
  },
};

const USER_ORDER: Record<string, { label: string; type: TagType }> = {
  PAID: { label: '进行中', type: 'primary' },
  ACCEPTED: { label: '进行中', type: 'primary' },
};

const info = computed(() => {
  const key = String(props.value ?? '');
  if (props.kind === 'order' && props.userView && USER_ORDER[key]) return USER_ORDER[key];
  return MAPS[props.kind][key] ?? { label: key || '—', type: 'info' as TagType };
});
</script>

<template>
  <el-tag :type="info.type" effect="light" round size="small">{{ info.label }}</el-tag>
</template>
