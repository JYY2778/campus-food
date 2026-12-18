<script setup lang="ts">
import { banners, campaigns, notices, type Banner, type Campaign } from '@/api/community';
import { useAsyncData } from '@/lib/useAsyncData';
import { errText } from '@/api/http';
import CoverImage from './CoverImage.vue';
const bannerList = useAsyncData(banners);
const offers = useAsyncData(campaigns);
const news = useAsyncData(notices);
function ruleText(item: Campaign): string {
  try {
    const rule = JSON.parse(item.ruleJson);
    const threshold = Number(rule.threshold ?? rule.full);
    const reduce = Number(rule.reduce);
    if (threshold > 0 && reduce > 0) return `满${threshold}元减${reduce}元`;
    const discount = Number(rule.discount);
    if (discount > 0 && discount <= 1) return `全场${Number((discount * 10).toFixed(2))}折`;
  } catch {
    /* 规则解析失败时不展示该行 */
  }
  return '';
}
function link(item: Banner) {
  if (item.linkType === 'FOOD' && item.linkId) return '/food/' + item.linkId;
  if (item.linkType === 'MERCHANT' && item.linkId) return '/merchants/' + item.linkId;
  return item.linkType === 'URL' && /^https?:\/\//i.test(item.linkUrl || '') ? item.linkUrl : undefined;
}
</script>
<template>
  <section v-if="bannerList.data.value?.length" class="section">
    <el-carousel height="180px" arrow="hover">
      <el-carousel-item v-for="item in bannerList.data.value" :key="item.id"
        ><a :href="link(item)" class="banner"
          ><CoverImage :src="item.imageUrl" :alt="item.title" /><strong>{{ item.title }}</strong></a
        ></el-carousel-item
      >
    </el-carousel>
  </section>
  <section class="section card card--pad">
    <el-alert v-if="bannerList.error.value" type="error" :title="errText(bannerList.error.value)" />
    <el-tabs
      ><el-tab-pane label="平台公告"
        ><el-alert v-if="news.error.value" :title="errText(news.error.value)" type="error" />
        <article v-for="item in news.data.value" :key="item.id">
          <h3>{{ item.title }}</h3>
          <p>{{ item.content }}</p>
        </article>
        <p v-if="!news.loading.value && !news.error.value && !news.data.value?.length" class="muted">
          暂无已发布公告
        </p></el-tab-pane
      >
      <el-tab-pane label="校园优惠"
        ><el-alert v-if="offers.error.value" :title="errText(offers.error.value)" type="error" />
        <article v-for="item in offers.data.value" :key="item.id">
          <h3>{{ item.title }}</h3>
          <p>{{ item.shopName }} · 截至 {{ item.endAt.replace('T', ' ') }}</p>
          <p v-if="ruleText(item)">{{ ruleText(item) }}</p>
        </article>
        <p v-if="!offers.loading.value && !offers.error.value && !offers.data.value?.length" class="muted">
          暂无进行中的优惠
        </p></el-tab-pane
      ></el-tabs
    >
  </section>
</template>
<style scoped>
.banner {
  position: relative;
  display: block;
  height: 100%;
}
.banner strong {
  position: absolute;
  left: 16px;
  bottom: 12px;
  background: white;
  border-radius: 6px;
  padding: 4px 12px;
}
.banner :deep(.cover-image) {
  height: 100%;
  width: 100%;
}
</style>
