<script setup lang="ts">
import { computed } from 'vue';
import { useRoute } from 'vue-router';
import { publicProfile } from '@/api/community';
import { errText } from '@/api/http';
import { useAsyncData } from '@/lib/useAsyncData';
import PageHeader from '@/components/PageHeader.vue';
const route = useRoute();
const id = computed(() => Number(route.params.id));
const { data, loading, error, reload } = useAsyncData(() => publicProfile(id.value), [id]);
</script>
<template>
  <div class="page">
    <PageHeader title="同学资料" />
    <section class="card card--pad" v-loading="loading">
      <el-empty v-if="error" :description="errText(error)"
        ><el-button @click="reload">重新加载</el-button></el-empty
      >
      <template v-if="data"
        ><el-avatar :src="data.avatarUrl">{{ data.nickname.slice(0, 1) }}</el-avatar>
        <h2>{{ data.nickname }}</h2>
        <p>{{ [data.school, data.major].filter(Boolean).join(' · ') }}</p>
        <p>{{ data.bio || '这位同学还没有填写简介。' }}</p></template
      >
    </section>
  </div>
</template>
