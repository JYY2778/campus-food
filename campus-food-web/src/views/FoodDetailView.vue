<script setup lang="ts">
import ImageUpload from '@/components/ImageUpload.vue';
import ReviewActions from '@/components/ReviewActions.vue';
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import {
  ArrowLeft,
  ChatDotRound,
  CopyDocument,
  Shop,
  ShoppingCart,
  Star,
} from '@element-plus/icons-vue';
import { createReview, getFood, listReviews } from '@/api/food';
import { placeOrder } from '@/api/order';
import { addFavorite, removeFavorite, favoriteStatus } from '@/api/user';
import { errText } from '@/api/http';
import { useAuthStore } from '@/stores/auth';
import { useCartStore } from '@/stores/cart';
import { copyText } from '@/lib/clipboard';
import { formatDateTime, money, splitTags, timeAgo } from '@/lib/format';
import type { FoodItemVO, FoodReviewVO } from '@/types';
import CoverImage from '@/components/CoverImage.vue';
import StatusTag from '@/components/StatusTag.vue';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const cart = useCartStore();

const foodId = computed(() => Number(route.params.id));
const food = ref<FoodItemVO>();
const loading = ref(true);
const error = ref<unknown>();

const reviews = ref<FoodReviewVO[]>([]);
const reviewTotal = ref(0);
const reviewPage = ref(1);
const reviewSize = 5;
const reviewsLoading = ref(false);

const quantity = ref(1);
const deliveryType = ref<1 | 2>(1);
const address = ref('');
const remark = ref('');
const ordering = ref(false);
const favoriteBusy = ref(false);
const favorited = ref(false);
const favoriteChecking = ref(false);

const reviewScore = ref(5);
const reviewContent = ref('');
const reviewImages = ref<string[]>([]);
const reviewSubmitting = ref(false);

const total = computed(() => (food.value ? food.value.price * quantity.value : 0));
const tasteTags = computed(() => splitTags(food.value?.tasteTags));
const ingredients = computed(() => splitTags(food.value?.ingredients));

async function loadFood() {
  loading.value = true;
  error.value = undefined;
  try {
    food.value = await getFood(foodId.value);
    quantity.value = 1;
    reviewPage.value = 1;
    await loadFavorite();
    await loadReviews();
  } catch (err) {
    error.value = err;
  } finally {
    loading.value = false;
  }
}

async function loadReviews() {
  reviewsLoading.value = true;
  try {
    const data = await listReviews(foodId.value, { page: reviewPage.value, size: reviewSize });
    if (Array.isArray(data)) {
      reviews.value = data;
      reviewTotal.value = data.length;
    } else {
      reviews.value = data.list ?? [];
      reviewTotal.value = data.total ?? 0;
    }
  } catch {
    reviews.value = [];
    reviewTotal.value = 0;
  } finally {
    reviewsLoading.value = false;
  }
}

watch(foodId, () => void loadFood(), { immediate: true });
watch(reviewPage, () => void loadReviews());

function goLogin() {
  router.push({ name: 'login', query: { redirect: route.fullPath } });
}

async function submitOrder() {
  if (!food.value) return;
  if (!auth.user) {
    ElMessage.info('登录后才能下单');
    goLogin();
    return;
  }
  if (food.value.status !== 1) {
    ElMessage.warning('这道菜已下架，暂时不能下单');
    return;
  }
  if (food.value.stock <= 0) {
    ElMessage.warning('今日已售罄');
    return;
  }
  if (deliveryType.value === 2 && !address.value.trim()) {
    ElMessage.warning('配送到寝需要填写楼栋和房间号');
    return;
  }

  ordering.value = true;
  try {
    const token =
      typeof crypto !== 'undefined' && 'randomUUID' in crypto
        ? crypto.randomUUID()
        : `${Date.now()}-${Math.random().toString(16).slice(2)}`;
    const result = await placeOrder({
      items: [{ foodId: food.value.id, quantity: quantity.value }],
      deliveryType: deliveryType.value,
      deliveryAddress: deliveryType.value === 2 ? address.value.trim() : undefined,
      remark: remark.value.trim() || undefined,
      payChannel: 'MOCK',
      clientOrderToken: token,
    });
    ElMessage.success(`下单成功，订单号 ${result.orderNo}`);
    router.push({ name: 'order-detail', params: { id: result.orderId } });
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    ordering.value = false;
  }
}

async function addToCart() {
  if (!food.value) return;
  if (!auth.user) {
    ElMessage.info('登录后才能加入购物车');
    goLogin();
    return;
  }
  if (food.value.status !== 1) {
    ElMessage.warning('这道菜已下架');
    return;
  }
  if (food.value.stock <= 0) {
    ElMessage.warning('今日已售罄');
    return;
  }
  if (deliveryType.value === 2 && !address.value.trim()) {
    ElMessage.warning('配送到寝需要填写楼栋和房间号');
    return;
  }
  try {
    const total = await cart.add(food.value.id, quantity.value);
    ElMessage.success(`已加入购物车，共 ${total} 份`);
  } catch (error) {
    ElMessage.error(errText(error));
  }
}

async function submitReview() {
  if (!auth.user) {
    ElMessage.info('登录后才能评价');
    goLogin();
    return;
  }
  reviewSubmitting.value = true;
  try {
    await createReview(foodId.value, {
      score: reviewScore.value,
      images: reviewImages.value,
      content: reviewContent.value.trim() || undefined,
    });
    ElMessage.success('评价已发布');
    reviewContent.value = '';
    reviewImages.value = [];
    reviewScore.value = 5;
    reviewPage.value = 1;
    await loadReviews();
    if (food.value) {
      const detail = await getFood(foodId.value).catch(() => null);
      if (detail) food.value = detail;
    }
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    reviewSubmitting.value = false;
  }
}

async function loadFavorite() {
  if (!auth.user) {
    favorited.value = false;
    return;
  }
  favoriteChecking.value = true;
  try {
    favorited.value = await favoriteStatus(1, foodId.value);
  } catch {
    favorited.value = false;
  } finally {
    favoriteChecking.value = false;
  }
}

async function favorite() {
  if (!food.value) return;
  if (!auth.user) {
    ElMessage.info('登录后才能收藏');
    goLogin();
    return;
  }
  if (favoriteBusy.value || favoriteChecking.value) return;
  favoriteBusy.value = true;
  try {
    if (favorited.value) {
      await removeFavorite({ targetId: food.value.id, targetType: 1 });
      ElMessage.success('已取消收藏');
    } else {
      await addFavorite({ targetId: food.value.id, targetType: 1 });
      ElMessage.success('已加入收藏');
    }
    await loadFavorite();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    favoriteBusy.value = false;
  }
}

async function share() {
  const ok = await copyText(window.location.href);
  if (ok) ElMessage.success('详情链接已复制，去粘贴给同学吧');
  else ElMessage.warning('复制失败，可以手动复制浏览器地址栏链接');
}

function invite() {
  if (!food.value) return;
  router.push({
    name: 'meals',
    query: {
      create: '1',
      foodId: String(food.value.id),
      foodName: food.value.name,
      merchantId: String(food.value.merchantId),
    },
  });
}
</script>

<template>
  <div class="page">
    <button type="button" class="back-link" @click="router.back()">
      <el-icon><ArrowLeft /></el-icon>
      返回
    </button>

    <div v-if="loading" class="card loading-block">
      <span class="spinner" />
      正在端上来…
    </div>

    <div v-else-if="error" class="card empty-card">
      <el-empty :description="errText(error)">
        <el-button type="primary" @click="loadFood">重新加载</el-button>
      </el-empty>
    </div>

    <div v-else-if="food" class="food-detail">
      <div class="food-detail__main">
        <section class="food-hero card">
          <div class="food-hero__media">
            <CoverImage :src="food.coverUrl" :alt="food.name" :seed="food.id" />
          </div>
          <div class="food-hero__info">
            <div class="food-hero__badges">
              <StatusTag kind="food" :value="food.status" />
              <el-tag v-if="food.recommendTag" type="warning" effect="light" round size="small">
                {{ food.recommendTag }}
              </el-tag>
              <el-tag v-if="food.campusArea" type="info" effect="plain" round size="small">
                {{ food.campusArea }}
              </el-tag>
            </div>

            <h1 class="food-hero__title">{{ food.name }}</h1>
            <p class="food-hero__shop">
              <el-icon><Shop /></el-icon>
              <router-link :to="`/merchants/${food.merchantId}`">{{ food.shopName }}</router-link>
              <span v-if="food.campusArea">· {{ food.campusArea }}</span>
            </p>

            <div class="food-hero__stats">
              <div class="food-hero__stat">
                <strong>{{ food.avgScore ? food.avgScore.toFixed(1) : '—' }}<small> / 5</small></strong>
                <span>综合评分</span>
              </div>
              <div class="food-hero__stat">
                <strong>{{ food.reviewCount }}</strong>
                <span>条评价</span>
              </div>
              <div class="food-hero__stat">
                <strong>{{ food.salesCount }}</strong>
                <span>月售</span>
              </div>
              <div class="food-hero__stat">
                <strong>{{ food.stock }}</strong>
                <span>库存</span>
              </div>
            </div>

            <div v-if="tasteTags.length" class="food-hero__tags">
              <span v-for="tag in tasteTags" :key="tag" class="tag-pill tag-pill--brand"># {{ tag }}</span>
            </div>

            <p class="food-hero__desc">
              {{ food.description || '店家还没有写介绍，先点一份尝尝看。' }}
            </p>

            <div v-if="ingredients.length" class="food-hero__tags">
              <span v-for="item in ingredients" :key="item" class="tag-pill">主料 · {{ item }}</span>
            </div>
          </div>
        </section>

        <section class="reviews card">
          <div class="reviews__head">
            <h2>同学评价 <span class="muted" style="font-size: 13px">({{ reviewTotal }})</span></h2>
            <div class="reviews__avg">
              <strong>{{ food.avgScore ? food.avgScore.toFixed(1) : '—' }}</strong>
              <el-rate :model-value="food.avgScore ?? 0" disabled size="small" />
            </div>
          </div>

          <div v-if="auth.isLoggedIn" class="review-form">
            <div class="review-form__top">
              <span>吃过就来说两句，帮同学避避雷</span>
              <el-rate v-model="reviewScore" />
            </div>
            <el-input
              v-model="reviewContent"
              type="textarea"
              :rows="3"
              maxlength="500"
              show-word-limit
              placeholder="味道、分量、价格、排队情况…（选填）"
            />
            <div>
              <ImageUpload v-if="reviewImages.length < 9" biz-type="REVIEW" @uploaded="reviewImages.push($event)" />
              <div v-for="(url,i) in reviewImages" :key="url"><el-image :src="url" :preview-src-list="reviewImages" :initial-index="i" preview-teleported fit="cover" style="width:64px;height:64px"/><el-button link @click="reviewImages.splice(i,1)">移除</el-button></div>
            </div>
            <el-button type="primary" :loading="reviewSubmitting" @click="submitReview">
              发布评价
            </el-button>
          </div>
          <div v-else class="review-form review-form--guest">
            <span class="muted">登录后可以给这道菜打分、写评价</span>
            <el-button type="primary" plain size="small" @click="goLogin">去登录</el-button>
          </div>

          <div v-loading="reviewsLoading" class="review-list">
            <div v-if="!reviews.length" class="review-empty">还没有人评价，来当第一个吧。</div>
            <article v-for="review in reviews" :key="review.id" class="review-item">
              <el-avatar :size="38" :src="review.avatarUrl || undefined" class="review-avatar">
                {{ review.nickname.slice(0, 1) }}
              </el-avatar>
              <div class="review-item__body">
                <div class="review-item__head">
                  <span class="review-item__name">{{ review.nickname }}</span>
                  <span class="review-item__time">{{ timeAgo(review.createdAt) }}</span>
                </div>
                <el-rate class="review-item__rate" :model-value="review.score" disabled size="small" />
                <p class="review-item__content">
                  {{ review.content || '只打了分，没留文字。' }}
                </p>
                <el-image v-for="(url,i) in review.images" :key="i" :src="url" :preview-src-list="review.images" :initial-index="i" preview-teleported fit="cover" style="width:72px;height:72px" />
                <div class="review-item__foot">
                  <ReviewActions :food-id="foodId" :id="review.id" :count="review.likeCount" @count="review.likeCount = $event" />
                  <span>{{ formatDateTime(review.createdAt) }}</span>
                </div>
              </div>
            </article>

            <el-pagination
              v-if="reviewTotal > reviewSize"
              v-model:current-page="reviewPage"
              small
              background
              layout="prev, pager, next"
              :total="reviewTotal"
              :page-size="reviewSize"
            />
          </div>
        </section>
      </div>

      <aside class="food-detail__aside">
        <div class="order-panel card">
          <div class="order-panel__price">
            <small>单价</small>
            <strong>{{ money(food.price) }}</strong>
            <span>库存 {{ food.stock }}</span>
          </div>

          <div class="order-panel__row">
            <label>数量</label>
            <el-input-number
              v-model="quantity"
              :min="1"
              :max="Math.max(1, food.stock)"
              :disabled="food.stock <= 0"
            />
          </div>

          <div class="order-panel__stack">
            <label>取餐方式</label>
            <el-radio-group v-model="deliveryType">
              <el-radio-button :value="1">到店自提</el-radio-button>
              <el-radio-button :value="2">配送到寝</el-radio-button>
            </el-radio-group>
          </div>

          <div v-if="deliveryType === 2" class="order-panel__stack">
            <label>配送地址</label>
            <el-input v-model="address" placeholder="如：3 栋 502" maxlength="60" />
          </div>

          <div class="order-panel__stack">
            <label>备注</label>
            <el-input
              v-model="remark"
              type="textarea"
              :rows="2"
              maxlength="100"
              placeholder="少放辣、不要香菜…（选填）"
            />
          </div>

          <div class="order-panel__total">
            <span>商品合计（下单时自动采用最优惠的折扣或满减）</span>
            <strong>{{ money(total) }}</strong>
          </div>

          <div class="order-panel__cta">
            <el-button
              size="large"
              class="order-panel__cart"
              :icon="ShoppingCart"
              :disabled="food.stock <= 0 || food.status !== 1"
              @click="addToCart"
            >
              加入购物车
            </el-button>
            <el-button
              type="primary"
              size="large"
              class="order-panel__submit"
              :loading="ordering"
              :disabled="food.stock <= 0 || food.status !== 1"
              @click="submitOrder"
            >
              {{ food.stock <= 0 ? '今日售罄' : food.status !== 1 ? '已下架' : '立即下单' }}
            </el-button>
          </div>

          <div class="order-panel__actions">
            <el-button :icon="Star" :loading="favoriteBusy || favoriteChecking" @click="favorite">
              {{ favorited ? '取消收藏' : '收藏' }}
            </el-button>
            <el-button :icon="CopyDocument" @click="share">分享</el-button>
            <el-button :icon="ChatDotRound" @click="invite">约饭</el-button>
          </div>

          <p class="order-panel__tip">
            支付成功后订单进入「待接单」，可在「我的订单」查看进度。
          </p>
        </div>

        <div class="shop-mini card">
          <div class="shop-mini__logo">
            <CoverImage :src="null" :alt="food.shopName" :seed="food.merchantId" />
          </div>
          <div class="shop-mini__body">
            <h4>{{ food.shopName }}</h4>
            <p>{{ food.campusArea || '校园内' }} · {{ food.foodType || '美食' }}</p>
          </div>
          <el-button link type="primary" @click="router.push(`/merchants/${food.merchantId}`)">
            进店
          </el-button>
        </div>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.review-form--guest {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.review-list {
  min-height: 120px;
}

.review-empty {
  padding: 26px 0;
  text-align: center;
  font-size: 12.5px;
  color: var(--ink-3);
}

.order-panel__tip {
  margin-top: 12px;
  font-size: 10.5px;
  line-height: 1.7;
  color: var(--ink-3);
}
</style>
