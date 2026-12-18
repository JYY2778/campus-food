<script setup lang="ts">
import { ref } from 'vue';
import { friendPosts } from '@/api/community';
import { useAsyncData } from '@/lib/useAsyncData';
import { errText } from '@/api/http';
import { formatDateTime, timeAgo } from '@/lib/format';
const page = ref(1);
const { data, loading, error, reload } = useAsyncData(() => friendPosts(page.value), [page]);
</script>
<template>
  <section class="card card--pad" v-loading="loading">
    <div v-if="error" class="empty-card">
      <el-empty :description="errText(error)">
        <el-button type="primary" @click="reload">重新加载</el-button>
      </el-empty>
    </div>
    <div v-else-if="data?.list.length" class="feed-list">
      <article v-for="post in data.list" :key="post.feedId" class="feed-item">
        <div class="feed-item__head">
          <div class="feed-author">
            <el-avatar :size="38" :src="post.avatarUrl || undefined">{{ post.nickname.slice(0, 1) }}</el-avatar>
            <div class="feed-author__meta">
              <router-link class="feed-author__name" :to="`/people/${post.userId}`">
                {{ post.nickname }}
              </router-link>
              <span class="feed-item__time">{{ timeAgo(post.createdAt) }}</span>
            </div>
          </div>
          <span class="feed-item__time">{{ formatDateTime(post.createdAt) }}</span>
        </div>
        <p class="feed-item__content">{{ post.content }}</p>
        <div v-if="post.images?.length" class="feed-images">
          <el-image
            v-for="(url, i) in post.images"
            :key="i"
            :src="url"
            :preview-src-list="post.images"
            :initial-index="i"
            preview-teleported
            fit="cover"
          />
        </div>
      </article>
    </div>
    <el-empty v-else-if="!loading" description="好友还没有公开动态" />
    <el-pagination
      v-if="data && data.total > 10"
      v-model:current-page="page"
      :total="data.total"
      layout="prev, pager, next"
      style="margin-top: 14px"
    />
  </section>
</template>

<style scoped>
.feed-author {
  display: flex;
  align-items: center;
  gap: 10px;
}

.feed-author .avatar-initial {
  width: 38px;
  height: 38px;
  font-size: 14px;
}

.feed-author__meta {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.feed-author__name {
  font-size: 13.5px;
  font-weight: 650;
  color: var(--ink);
}

.feed-author__name:hover {
  color: var(--brand-600);
}

.feed-images :deep(.el-image) {
  aspect-ratio: 1;
  width: 100%;
  height: 100%;
  border-radius: 10px;
  overflow: hidden;
}
</style>
