<script setup lang="ts">
import { ref } from 'vue';
import { friendPosts } from '@/api/community';
import { useAsyncData } from '@/lib/useAsyncData';
import { errText } from '@/api/http';
const page = ref(1);
const { data, loading, error, reload } = useAsyncData(() => friendPosts(page.value), [page]);
</script>
<template>
  <section class="card card--pad" v-loading="loading">
    <el-alert v-if="error" :title="errText(error)" type="error" /><el-button v-if="error" @click="reload"
      >重试</el-button
    >
    <article v-for="post in data?.list" :key="post.feedId">
      <router-link :to="'/people/' + post.userId">{{ post.nickname }}</router-link
      ><small> · {{ post.createdAt.replace('T', ' ') }}</small>
      <p>{{ post.content }}</p>
      <el-image
        v-for="(url, i) in post.images"
        :key="i"
        :src="url"
        :preview-src-list="post.images"
        :initial-index="i"
        fit="cover"
        style="height: 80px; width: 80px"
      />
    </article>
    <el-empty v-if="!loading && !error && !data?.list.length" description="好友还没有公开动态" />
    <el-pagination
      v-if="data && data.total > 10"
      v-model:current-page="page"
      :total="data.total"
      layout="prev, pager, next"
    />
  </section>
</template>
