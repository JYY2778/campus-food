<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { Search } from '@element-plus/icons-vue';
import { searchFoods } from '@/api/food';
import { errText } from '@/api/http';
import type { FoodItemVO, PageVO } from '@/types';
import FoodCard from '@/components/FoodCard.vue';
import PageHeader from '@/components/PageHeader.vue';

const route = useRoute();
const router = useRouter();

const queryKeyword = computed(() =>
  typeof route.query.keyword === 'string' ? route.query.keyword.trim() : '',
);
const input = ref(queryKeyword.value);
const page = ref(1);
// 每页 6 条：当前演示库搜索「面」有 7 条，可完整演示翻页与换词后回到第 1 页。
const size = 6;

const result = ref<PageVO<FoodItemVO>>();
const loading = ref(false);
const error = ref<unknown>();
let seq = 0;

const hotTags = ['盖饭', '面', '咖啡', '甜品', '粥', '沙拉'];

function load() {
  const ticket = ++seq;
  if (!queryKeyword.value) {
    result.value = undefined;
    loading.value = false;
    error.value = undefined;
    return;
  }
  loading.value = true;
  error.value = undefined;
  searchFoods({ keyword: queryKeyword.value, page: page.value, size })
    .then((data) => {
      if (ticket === seq) result.value = data;
    })
    .catch((err) => {
      if (ticket === seq) error.value = err;
    })
    .finally(() => {
      if (ticket === seq) loading.value = false;
    });
}

watch(
  [queryKeyword, page],
  ([keyword], [prevKeyword]) => {
    if (keyword !== prevKeyword) input.value = keyword;
    if (prevKeyword !== undefined && keyword !== prevKeyword && page.value !== 1) {
      page.value = 1;
      return;
    }
    void load();
  },
  { immediate: true },
);

function submit() {
  const value = input.value.trim();
  if (!value) {
    ElMessage.info('先输入想找的美食或店铺');
    return;
  }
  if (value === queryKeyword.value) {
    page.value = 1;
    void load();
    return;
  }
  router.push({ name: 'search', query: { keyword: value } });
}

function useTag(tag: string) {
  input.value = tag;
  if (tag === queryKeyword.value) {
    page.value = 1;
    void load();
    return;
  }
  router.push({ name: 'search', query: { keyword: tag } });
}
</script>

<template>
  <div class="page">
    <PageHeader
      eyebrow="SEARCH"
      title="搜索美食"
      description="按美食名称、店铺名称模糊搜索；搜不到就换个关键词，或者回首页按分类逛。"
    />

    <section class="search-hero card">
      <form class="search-hero__form" @submit.prevent="submit">
        <el-input
          v-model="input"
          size="large"
          placeholder="想吃点什么？搜美食名或店名"
          :prefix-icon="Search"
          clearable
        />
        <el-button type="primary" size="large" @click="submit">搜索</el-button>
      </form>
      <div class="search-hero__hint">
        热门：
        <button v-for="tag in hotTags" :key="tag" type="button" class="text-link" @click="useTag(tag)">
          {{ tag }}
        </button>
      </div>
    </section>

    <template v-if="queryKeyword">
      <div class="result-bar">
        <span>
          关键词「<strong>{{ queryKeyword }}</strong>」，共
          <strong>{{ result?.total ?? 0 }}</strong> 个结果
        </span>
        <router-link to="/" class="text-link">回首页按分类逛</router-link>
      </div>

      <div v-loading="loading" class="search-results">
        <div v-if="error" class="card empty-card">
          <el-empty :description="errText(error)">
            <el-button type="primary" @click="load">重新搜索</el-button>
          </el-empty>
        </div>
        <el-empty
          v-else-if="!loading && !(result?.list.length)"
          description="没搜到相关美食，试试别的关键词"
        >
          <div class="chips" style="justify-content: center">
            <button v-for="tag in hotTags" :key="tag" type="button" class="chip chip--sm" @click="useTag(tag)">
              {{ tag }}
            </button>
          </div>
        </el-empty>
        <div v-else class="food-grid">
          <FoodCard v-for="food in result?.list ?? []" :key="food.id" :food="food" />
        </div>
      </div>

      <el-pagination
        v-if="(result?.total ?? 0) > size"
        v-model:current-page="page"
        background
        layout="prev, pager, next, total"
        :total="result?.total ?? 0"
        :page-size="size"
      />
    </template>

    <div v-else class="card empty-card">
      <el-empty description="输入关键词开始搜索，比如「盖饭」「咖啡」">
        <div class="chips" style="justify-content: center">
          <button v-for="tag in hotTags" :key="tag" type="button" class="chip chip--sm" @click="useTag(tag)">
            {{ tag }}
          </button>
        </div>
      </el-empty>
    </div>
  </div>
</template>

<style scoped>
.search-results {
  min-height: 220px;
}

.search-hero__hint .text-link {
  margin-right: 10px;
  font-weight: 500;
  font-size: 12px;
}
</style>
