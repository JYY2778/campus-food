<script setup lang="ts">
import CampusNews from '@/components/CampusNews.vue';
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { ArrowRight, Food, Search } from '@element-plus/icons-vue';
import { getCategories, getRecommend, listFoods } from '@/api/food';
import { errText } from '@/api/http';
import { useAuthStore } from '@/stores/auth';
import { money } from '@/lib/format';
import type { FoodCategoryVO, FoodItemVO, FoodRecommendVO, PageVO } from '@/types';
import FoodCard from '@/components/FoodCard.vue';
import CoverImage from '@/components/CoverImage.vue';

const auth = useAuthStore();
const router = useRouter();
const route = useRoute();

const keyword = ref('');
const categories = ref<FoodCategoryVO[]>([]);
const activeParentId = ref<number | undefined>(undefined);
const categoryId = ref<number | undefined>(undefined);
const campusArea = ref(typeof route.query.area === 'string' ? route.query.area : '');
const page = ref(1);
const size = 12;

const foods = ref<PageVO<FoodItemVO>>();
const loading = ref(true);
const error = ref<unknown>();

const recommends = ref<FoodRecommendVO[]>([]);

const areas = ['全部', '本部', '南区', '北区', '东区', '西区'];
const quickTags = ['黄焖鸡', '麻辣烫', '咖啡', '甜品'];

const activeCategory = computed(() =>
  categories.value.find((category) => category.id === activeParentId.value),
);
const children = computed(() => activeCategory.value?.children ?? []);

async function loadFoods() {
  loading.value = true;
  error.value = undefined;
  try {
    foods.value = await listFoods({
      categoryId: categoryId.value,
      campusArea: campusArea.value || undefined,
      page: page.value,
      size,
    });
  } catch (err) {
    error.value = err;
  } finally {
    loading.value = false;
  }
}

watch([categoryId, campusArea, page], () => void loadFoods(), { immediate: true });

watch(
  () => route.query.area,
  (value) => {
    if (typeof value === 'string' && value !== campusArea.value) {
      campusArea.value = value;
      page.value = 1;
    }
  },
);

onMounted(async () => {
  try {
    categories.value = await getCategories();
  } catch (err) {
    ElMessage.error(errText(err));
  }
  if (auth.isLoggedIn) {
    try {
      recommends.value = await getRecommend(8);
    } catch {
      recommends.value = [];
    }
  }
});

function selectParent(id?: number) {
  activeParentId.value = id;
  categoryId.value = id;
  page.value = 1;
}

function selectChild(id: number) {
  categoryId.value = id;
  page.value = 1;
}

function selectAllChildren() {
  categoryId.value = activeParentId.value;
  page.value = 1;
}

function selectArea(area: string) {
  campusArea.value = area === '全部' ? '' : area;
  page.value = 1;
}

function submitSearch() {
  const value = keyword.value.trim();
  if (!value) {
    ElMessage.info('输入关键词再搜，比如「黄焖鸡」');
    return;
  }
  router.push({ name: 'search', query: { keyword: value } });
}

function quickSearch(tag: string) {
  router.push({ name: 'search', query: { keyword: tag } });
}
</script>

<template>
  <div class="page">
    <section class="hero">
      <div class="hero__content">
        <span class="hero__eyebrow">🍜 CAMPUS FOOD · 校园美食</span>
        <h1 class="hero__title">今天，<em>吃点好的</em></h1>
        <p class="hero__sub">
          食堂窗口、周边小店、深夜甜品 —— 按分类和区域找，看看同学的真实评分，再决定这一顿吃什么。
        </p>
        <form class="hero__search" @submit.prevent="submitSearch">
          <el-icon :size="18"><Search /></el-icon>
          <input v-model="keyword" placeholder="搜美食、店铺，比如「黄焖鸡」" aria-label="搜索美食" />
          <button type="submit">搜一搜</button>
        </form>
        <div class="hero__quick">
          <span>大家都在搜</span>
          <button v-for="tag in quickTags" :key="tag" type="button" @click="quickSearch(tag)">
            {{ tag }}
          </button>
        </div>
      </div>

      <div class="hero__art" aria-hidden="true">
        <div class="hero__dish hero__dish--1">
          <span>🍜</span>
          <small>一食堂 · 黄焖鸡</small>
        </div>
        <div class="hero__dish hero__dish--2">
          <span>🧋</span>
          <small>南门 · 奶茶</small>
        </div>
        <div class="hero__dish hero__dish--3">
          <span>🍰</span>
          <small>西区 · 甜品</small>
        </div>
      </div>
    </section>

    <CampusNews />
    <section v-if="auth.isLoggedIn && recommends.length" class="section">
      <div class="section-head">
        <div>
          <span class="section-head__eyebrow">FOR YOU</span>
          <h2>为你推荐</h2>
          <p>结合你的浏览、评价和口味偏好算出来的，不强制口味也能看</p>
        </div>
        <span class="filter-bar__hint">共 {{ recommends.length }} 道</span>
      </div>
      <div class="recommend-row">
        <router-link
          v-for="item in recommends"
          :key="item.food.id"
          :to="`/food/${item.food.id}`"
          class="rec-card"
        >
          <div class="rec-card__cover">
            <CoverImage :src="item.food.coverUrl" :alt="item.food.name" :seed="item.food.id" />
          </div>
          <div class="rec-card__body">
            <span class="rec-card__tag">{{ item.recommendTags || '猜你喜欢' }}</span>
            <div>
              <h3 class="rec-card__name ellipsis">{{ item.food.name }}</h3>
              <p class="rec-card__shop">{{ item.food.shopName }}</p>
            </div>
            <div class="rec-card__foot">
              <span class="rec-card__price">{{ money(item.food.price) }}</span>
              <span class="rec-card__score">匹配 {{ Math.round(item.score * 100) }}%</span>
            </div>
          </div>
        </router-link>
      </div>
    </section>

    <section class="section">
      <div class="section-head">
        <div>
          <span class="section-head__eyebrow">EXPLORE</span>
          <h2>按分类逛一逛</h2>
          <p>中餐、西餐、小吃、饮品，总有一口合你胃口</p>
        </div>
        <router-link to="/search" class="text-link">
          去搜索 <el-icon :size="12"><ArrowRight /></el-icon>
        </router-link>
      </div>

      <div class="chips">
        <button
          type="button"
          class="chip"
          :class="{ 'is-active': activeParentId === undefined }"
          @click="selectParent(undefined)"
        >
          全部
        </button>
        <button
          v-for="category in categories"
          :key="category.id"
          type="button"
          class="chip"
          :class="{ 'is-active': activeParentId === category.id }"
          @click="selectParent(category.id)"
        >
          {{ category.name }}
        </button>
      </div>

      <div v-if="children.length" class="sub-chips">
        <button
          type="button"
          class="chip chip--sm chip--soft"
          :class="{ 'is-active': categoryId === activeParentId }"
          @click="selectAllChildren()"
        >
          全部{{ activeCategory?.name }}
        </button>
        <button
          v-for="child in children"
          :key="child.id"
          type="button"
          class="chip chip--sm chip--soft"
          :class="{ 'is-active': categoryId === child.id }"
          @click="selectChild(child.id)"
        >
          {{ child.name }}
        </button>
      </div>
    </section>

    <section class="section">
      <div class="filter-bar">
        <div class="chips">
          <button
            v-for="area in areas"
            :key="area"
            type="button"
            class="chip chip--soft"
            :class="{ 'is-active': (area === '全部' && !campusArea) || campusArea === area }"
            @click="selectArea(area)"
          >
            <el-icon v-if="area !== '全部'" :size="12"><Food /></el-icon>
            {{ area }}
          </button>
          <button
            v-if="campusArea && !areas.includes(campusArea)"
            type="button"
            class="chip chip--soft is-active"
            @click="selectArea('全部')"
          >
            {{ campusArea }} ×
          </button>
        </div>
        <span class="filter-bar__hint">
          共 <strong>{{ foods?.total ?? 0 }}</strong> 道美食
        </span>
      </div>

      <div v-loading="loading" class="home-list">
        <div v-if="error" class="card empty-card">
          <el-empty :description="errText(error)">
            <el-button type="primary" @click="loadFoods">重新加载</el-button>
          </el-empty>
        </div>
        <el-empty
          v-else-if="!loading && !(foods?.list.length)"
          description="这个分类下还没有上架的美食，换个分类看看？"
        />
        <div v-else class="food-grid">
          <FoodCard v-for="food in foods?.list ?? []" :key="food.id" :food="food" />
        </div>
      </div>

      <el-pagination
        v-if="(foods?.total ?? 0) > size"
        v-model:current-page="page"
        background
        layout="prev, pager, next, total"
        :total="foods?.total ?? 0"
        :page-size="size"
      />
    </section>
  </div>
</template>

<style scoped>
.home-list {
  min-height: 200px;
}

.filter-bar__hint strong {
  color: var(--ink);
  font-weight: 700;
}
</style>
