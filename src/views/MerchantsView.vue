<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { Location, Search } from '@element-plus/icons-vue';
import { listMerchants } from '@/api/merchant';
import { errText } from '@/api/http';
import type { Merchant } from '@/types';
import PageHeader from '@/components/PageHeader.vue';
import CoverImage from '@/components/CoverImage.vue';
import StatusTag from '@/components/StatusTag.vue';

const merchants = ref<Merchant[]>([]);
const loading = ref(true);
const error = ref<unknown>();
const keyword = ref('');

const filtered = computed(() => {
  const value = keyword.value.trim();
  if (!value) return merchants.value;
  return merchants.value.filter((merchant) => {
    const text = `${merchant.shopName} ${merchant.campusArea ?? ''} ${merchant.address ?? ''} ${merchant.description ?? ''}`;
    return text.includes(value);
  });
});

async function load() {
  loading.value = true;
  error.value = undefined;
  try {
    merchants.value = await listMerchants();
  } catch (err) {
    error.value = err;
  } finally {
    loading.value = false;
  }
}

onMounted(() => void load());
</script>

<template>
  <div class="page">
    <PageHeader
      eyebrow="SHOPS"
      title="校园店铺"
      description="只展示审核通过且正在营业的店铺。选一家，看看它在哪个食堂或商圈。"
    />

    <div class="filter-bar">
      <el-input
        v-model="keyword"
        :prefix-icon="Search"
        placeholder="搜索店铺名称、区域、地址"
        clearable
        style="max-width: 320px"
      />
      <span class="filter-bar__hint">共 {{ filtered.length }} 家营业中</span>
    </div>

    <div v-loading="loading" class="merchant-wrap">
      <div v-if="error" class="card empty-card">
        <el-empty :description="errText(error)">
          <el-button type="primary" @click="load">重新加载</el-button>
        </el-empty>
      </div>

      <el-empty v-else-if="!loading && !filtered.length" description="暂时没有营业中的店铺" />

      <div v-else class="merchant-grid">
        <router-link
          v-for="merchant in filtered"
          :key="merchant.id"
          :to="`/merchants/${merchant.id}`"
          class="merchant-card card"
        >
          <div class="merchant-card__logo">
            <CoverImage :src="merchant.logoUrl" :alt="merchant.shopName" :seed="merchant.id" />
          </div>
          <div class="merchant-card__body">
            <h3 class="ellipsis">{{ merchant.shopName }}</h3>
            <p class="merchant-card__loc">
              <el-icon><Location /></el-icon>
              {{ merchant.campusArea || '校园内' }}
              <template v-if="merchant.address"> · {{ merchant.address }}</template>
            </p>
            <p class="merchant-card__desc ellipsis-2">
              {{ merchant.description || '这家店还没有写介绍。' }}
            </p>
            <div style="margin-top: 10px">
              <StatusTag kind="shop" :value="merchant.status" />
            </div>
          </div>
        </router-link>
      </div>
    </div>
  </div>
</template>

<style scoped>
.merchant-wrap {
  min-height: 200px;
}
</style>
