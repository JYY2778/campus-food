<script setup lang="ts">
import { ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { Shop, Star, StarFilled } from '@element-plus/icons-vue';
import type { FoodItemVO } from '@/types';
import { addFavorite } from '@/api/user';
import { errText } from '@/api/http';
import { useAuthStore } from '@/stores/auth';
import { money } from '@/lib/format';
import CoverImage from './CoverImage.vue';

const props = withDefaults(
  defineProps<{
    food: FoodItemVO;
    showFavorite?: boolean;
  }>(),
  { showFavorite: true },
);

const auth = useAuthStore();
const router = useRouter();
const favorited = ref(false);
const busy = ref(false);

watch(
  () => props.food.id,
  () => {
    favorited.value = false;
  },
);

async function onFavorite() {
  if (!auth.user) {
    ElMessage.info('登录后才能收藏');
    router.push({ name: 'login', query: { redirect: `/food/${props.food.id}` } });
    return;
  }
  if (favorited.value || busy.value) return;
  busy.value = true;
  try {
    await addFavorite({ targetId: props.food.id, targetType: 1 });
    favorited.value = true;
    ElMessage.success('已加入收藏');
  } catch (error) {
    ElMessage.error(errText(error));
  } finally {
    busy.value = false;
  }
}
</script>

<template>
  <article class="food-card">
    <router-link :to="`/food/${food.id}`" class="food-card__link">
      <div class="food-card__media">
        <CoverImage :src="food.coverUrl" :alt="food.name" :seed="food.id" />
        <span v-if="food.recommendTag" class="food-card__tag">{{ food.recommendTag }}</span>
        <span v-if="food.status === 2" class="food-card__off">已下架</span>
        <div v-if="food.stock <= 0" class="food-card__soldout"><span>今日售罄</span></div>
      </div>
      <div class="food-card__body">
        <div class="food-card__title-row">
          <h3 class="food-card__name ellipsis">{{ food.name }}</h3>
          <span class="food-card__price">{{ money(food.price) }}</span>
        </div>
        <p class="food-card__shop">
          <el-icon :size="13"><Shop /></el-icon>
          <span class="ellipsis">{{ food.shopName }}{{ food.campusArea ? ` · ${food.campusArea}` : '' }}</span>
        </p>
        <div class="food-card__meta">
          <span class="food-card__score">
            <el-icon :size="13"><StarFilled /></el-icon>
            {{ food.avgScore ? food.avgScore.toFixed(1) : '暂无评分' }}
          </span>
          <span>月售 {{ food.salesCount }}</span>
          <span v-if="food.foodType" class="food-card__type">{{ food.foodType }}</span>
        </div>
      </div>
    </router-link>

    <button
      v-if="showFavorite"
      type="button"
      class="food-card__fav"
      :class="{ 'is-on': favorited }"
      :disabled="busy"
      :aria-label="favorited ? '已收藏' : '收藏'"
      :title="favorited ? '已收藏' : '收藏'"
      @click.prevent.stop="onFavorite"
    >
      <el-icon :size="17"><StarFilled v-if="favorited" /><Star v-else /></el-icon>
    </button>
  </article>
</template>
