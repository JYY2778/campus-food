<script setup lang="ts">
import ImageUpload from '@/components/ImageUpload.vue';
import ReviewActions from '@/components/ReviewActions.vue';
import { nextTick, onMounted, reactive, ref, watch } from 'vue';
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus';
import { Plus, Refresh } from '@element-plus/icons-vue';
import {
  deleteFood,
  getFoodReviews,
  getMyFoods,
  offshelfFood,
  onshelfFood,
  saveFood,
  updateFood,
} from '@/api/merchant';
import { getCategories } from '@/api/food';
import { errText } from '@/api/http';
import { formatDateTime, money, timeAgo } from '@/lib/format';
import type { FoodCategoryVO, FoodItemVO, FoodReviewVO, PageVO } from '@/types';
import PageHeader from '@/components/PageHeader.vue';
import StatusTag from '@/components/StatusTag.vue';
import CoverImage from '@/components/CoverImage.vue';

const status = ref('');
const page = ref(1);
const size = 10;
const data = ref<PageVO<FoodItemVO>>();
const loading = ref(true);
const error = ref<unknown>();

const categories = ref<FoodCategoryVO[]>([]);
const flatCategories = ref<{ id: number; label: string }[]>([]);

const formOpen = ref(false);
const editing = ref<FoodItemVO | null>(null);
const foodFormRef = ref<FormInstance>();
const saving = ref(false);

const form = reactive({
  name: '',
  price: 18,
  stock: 99,
  description: '',
  coverUrl: '',
  categoryId: undefined as number | undefined,
  tasteTags: '',
  ingredients: '',
});

const rules: FormRules = {
  name: [{ required: true, message: '填写菜品名称', trigger: 'blur' }],
  price: [
    { required: true, message: '填写价格', trigger: 'change' },
    { type: 'number', min: 0.01, message: '价格要大于 0', trigger: 'change' },
  ],
  stock: [{ required: true, message: '填写库存', trigger: 'change' }],
};

const reviewsOpen = ref(false);
const reviewsLoading = ref(false);
const reviews = ref<FoodReviewVO[]>([]);
const reviewsFood = ref<FoodItemVO | null>(null);

const actingId = ref<number | null>(null);
const actingAction = ref('');

async function load() {
  loading.value = true;
  error.value = undefined;
  try {
    data.value = await getMyFoods({
      status: status.value === '' ? undefined : Number(status.value),
      page: page.value,
      size,
    });
  } catch (err) {
    error.value = err;
  } finally {
    loading.value = false;
  }
}

watch([status, page], () => void load(), { immediate: true });

onMounted(async () => {
  try {
    const tree = await getCategories();
    categories.value = tree;
    const flat: { id: number; label: string }[] = [];
    for (const parent of tree) {
      flat.push({ id: parent.id, label: parent.name });
      for (const child of parent.children ?? []) {
        flat.push({ id: child.id, label: `${parent.name} / ${child.name}` });
      }
    }
    flatCategories.value = flat;
  } catch {
    /* 分类加载失败不影响菜品列表 */
  }
});

function selectStatus(value: string) {
  status.value = value;
  page.value = 1;
}

function openCreate() {
  editing.value = null;
  Object.assign(form, {
    name: '',
    price: 18,
    stock: 99,
    description: '',
    coverUrl: '',
    categoryId: undefined,
    tasteTags: '',
    ingredients: '',
  });
  formOpen.value = true;
  void nextTick(() => foodFormRef.value?.clearValidate());
}

function openEdit(food: FoodItemVO) {
  editing.value = food;
  Object.assign(form, {
    name: food.name,
    price: food.price,
    stock: food.stock,
    description: food.description ?? '',
    coverUrl: food.coverUrl ?? '',
    categoryId: food.categoryId ?? undefined,
    tasteTags: food.tasteTags ?? '',
    ingredients: food.ingredients ?? '',
  });
  formOpen.value = true;
  void nextTick(() => foodFormRef.value?.clearValidate());
}

async function submit() {
  const valid = await foodFormRef.value?.validate().catch(() => false);
  if (!valid) return;

  const payload = {
    name: form.name.trim(),
    price: Number(form.price),
    stock: Number(form.stock),
    description: form.description.trim() || undefined,
    coverUrl: form.coverUrl.trim() || undefined,
    categoryId: form.categoryId,
    tasteTags: form.tasteTags.trim(),
    ingredients: form.ingredients.trim(),
  };

  saving.value = true;
  try {
    if (editing.value) {
      await updateFood(editing.value.id, payload);
      ElMessage.success('菜品已更新');
    } else {
      await saveFood(payload);
      ElMessage.success('菜品已创建并上架');
    }
    formOpen.value = false;
    await load();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    saving.value = false;
  }
}

async function toggleShelf(food: FoodItemVO) {
  const nextStatus = food.status === 1 ? 2 : 1;
  if (nextStatus === 2) {
    try {
      await ElMessageBox.confirm('下架后用户端就看不到这道菜了，记录会保留。', '下架菜品', {
        type: 'warning',
        confirmButtonText: '下架',
        cancelButtonText: '取消',
      });
    } catch {
      return;
    }
  }
  actingId.value = food.id;
  actingAction.value = nextStatus === 1 ? 'on' : 'off';
  try {
    if (nextStatus === 1) await onshelfFood(food.id);
    else await offshelfFood(food.id);
    ElMessage.success(nextStatus === 1 ? '已上架' : '已下架');
    await load();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    actingId.value = null;
    actingAction.value = '';
  }
}

async function remove(food: FoodItemVO) {
  try {
    await ElMessageBox.confirm(`删除「${food.name}」后无法恢复，确定继续吗？`, '删除菜品', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }
  actingId.value = food.id;
  actingAction.value = 'delete';
  try {
    await deleteFood(food.id);
    ElMessage.success('菜品已删除');
    if (data.value?.list.length === 1 && page.value > 1) page.value -= 1;
    else await load();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    actingId.value = null;
    actingAction.value = '';
  }
}

async function openReviews(food: FoodItemVO) {
  reviewsFood.value = food;
  reviewsOpen.value = true;
  reviewsLoading.value = true;
  try {
    const result = await getFoodReviews(food.id, { page: 1, size: 20 });
    reviews.value = Array.isArray(result) ? result : (result.list ?? []);
  } catch (err) {
    ElMessage.error(errText(err));
    reviews.value = [];
  } finally {
    reviewsLoading.value = false;
  }
}
</script>

<template>
  <div class="page">
    <PageHeader
      eyebrow="MENU"
      title="菜品管理"
      description="新增、编辑、上下架都在这儿；下架后用户端不展示，但记录和评价会保留。"
    >
      <template #actions>
        <el-button :icon="Refresh" @click="load">刷新</el-button>
        <el-button type="primary" :icon="Plus" @click="openCreate">新增菜品</el-button>
      </template>
    </PageHeader>

    <div class="filter-bar">
      <div class="chips">
        <button
          v-for="item in [
            { value: '', label: '全部菜品' },
            { value: '1', label: '已上架' },
            { value: '2', label: '已下架' },
          ]"
          :key="item.value"
          type="button"
          class="chip"
          :class="{ 'is-active': status === item.value }"
          @click="selectStatus(item.value)"
        >
          {{ item.label }}
        </button>
      </div>
      <span class="filter-bar__hint">共 {{ data?.total ?? 0 }} 道菜</span>
    </div>

    <div v-if="error" class="card empty-card">
      <el-empty :description="errText(error)">
        <el-button type="primary" @click="load">重新加载</el-button>
        <el-button @click="$router.push('/merchant')">回店铺概览</el-button>
      </el-empty>
    </div>

    <div v-else v-loading="loading" class="table-card card">
      <el-table :data="data?.list ?? []" style="width: 100%">
        <el-table-column label="菜品" min-width="260">
          <template #default="{ row }">
            <div class="table-food">
              <div class="table-food__cover">
                <CoverImage :src="row.coverUrl" :alt="row.name" :seed="row.id" />
              </div>
              <div class="table-food__body">
                <strong>{{ row.name }}</strong>
                <span>{{ row.description || '暂无描述' }}</span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="价格" width="100">
          <template #default="{ row }">
            <span style="font-weight: 700; color: var(--brand-600)">{{ money(row.price) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="stock" label="库存" width="80" align="center" />
        <el-table-column label="状态" width="96">
          <template #default="{ row }">
            <StatusTag kind="food" :value="row.status" />
          </template>
        </el-table-column>
        <el-table-column label="销量 / 评分" width="120">
          <template #default="{ row }">
            {{ row.salesCount }} / {{ row.avgScore ? row.avgScore.toFixed(1) : '—' }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="250" fixed="right">
          <template #default="{ row }">
            <div class="table-actions">
              <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
              <el-button
                link
                :type="row.status === 1 ? 'warning' : 'success'"
                size="small"
                :loading="actingId === row.id && actingAction !== 'delete'"
                @click="toggleShelf(row)"
              >
                {{ row.status === 1 ? '下架' : '上架' }}
              </el-button>
              <el-button link type="primary" size="small" @click="openReviews(row)">评价</el-button>
              <el-button
                link
                type="danger"
                size="small"
                :loading="actingId === row.id && actingAction === 'delete'"
                @click="remove(row)"
              >
                删除
              </el-button>
            </div>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="还没有菜品，先加一道招牌菜吧">
            <el-button type="primary" @click="openCreate">新增菜品</el-button>
          </el-empty>
        </template>
      </el-table>
    </div>

    <el-pagination
      v-if="(data?.total ?? 0) > size"
      v-model:current-page="page"
      background
      layout="prev, pager, next, total"
      :total="data?.total ?? 0"
      :page-size="size"
    />

    <el-dialog
      v-model="formOpen"
      :title="editing ? '编辑菜品' : '新增菜品'"
      width="640px"
    >
      <el-form ref="foodFormRef" :model="form" :rules="rules" label-position="top" class="form-grid">
        <el-form-item label="菜品名称" prop="name" class="span-2">
          <el-input v-model="form.name" maxlength="30" show-word-limit placeholder="如：黄焖鸡" />
        </el-form-item>
        <el-form-item label="价格（元）" prop="price">
              <el-input-number v-model="form.price" :min="0.01" :max="9999" :precision="2" :step="0.01" />
        </el-form-item>
        <el-form-item label="库存" prop="stock">
          <el-input-number v-model="form.stock" :min="0" :max="99999" />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="form.categoryId" placeholder="选择分类（选填）" clearable style="width: 100%">
            <el-option
              v-for="category in flatCategories"
              :key="category.id"
              :value="category.id"
              :label="category.label"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="推荐标签">
          <el-input v-model="form.tasteTags" maxlength="30" placeholder="如：辣、招牌" />
        </el-form-item>
        <el-form-item label="封面图片链接" class="span-2">
          <el-input v-model="form.coverUrl" placeholder="https://…（选填，支持 /uploads/ 路径）" />
          <ImageUpload biz-type="FOOD" @uploaded="form.coverUrl = $event" />
        </el-form-item>
        <el-form-item label="主要食材" class="span-2">
          <el-input v-model="form.ingredients" maxlength="60" placeholder="逗号分隔，如：鸡肉,土豆" />
        </el-form-item>
        <el-form-item label="菜品描述" class="span-2">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="口味、分量、做法…"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="formOpen = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">
          {{ editing ? '保存修改' : '创建菜品' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="reviewsOpen"
      :title="reviewsFood ? `${reviewsFood.name} · 评价` : '评价'"
      width="560px"
    >
      <div v-loading="reviewsLoading" style="min-height: 120px">
        <el-empty v-if="!reviewsLoading && !reviews.length" description="这道菜还没有评价" :image-size="72" />
        <div v-for="review in reviews" :key="review.id" class="review-item" style="padding: 12px 0">
          <span class="avatar-initial" style="width: 34px; height: 34px; font-size: 13px">
            {{ review.nickname.slice(0, 1) }}
          </span>
          <div class="review-item__body">
            <div class="review-item__head">
              <span class="review-item__name">{{ review.nickname }}</span>
              <span class="review-item__time">{{ timeAgo(review.createdAt) }}</span>
            </div>
            <el-rate :model-value="review.score" disabled size="small" />
            <p class="review-item__content">{{ review.content || '只打了分。' }}</p>
            <div class="review-item__foot">
              <ReviewActions merchant v-if="reviewsFood" :food-id="reviewsFood.id" :id="review.id" :count="review.likeCount" @count="review.likeCount = $event" />
              <span>{{ formatDateTime(review.createdAt) }}</span>
            </div>
          </div>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.pagination {
  margin-top: 18px;
}
</style>
