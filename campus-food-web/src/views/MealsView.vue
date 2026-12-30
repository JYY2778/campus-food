<script setup lang="ts">
import { nextTick, onMounted, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
import { Clock, Location, Plus } from '@element-plus/icons-vue';
import { createMealActivity, listMealActivities } from '@/api/meal';
import { listMerchants } from '@/api/merchant';
import { getCategories } from '@/api/food';
import { errText } from '@/api/http';
import { useAuthStore } from '@/stores/auth';
import { formatDateTime, formatMonthDayTime } from '@/lib/format';
import type { FoodCategoryVO, MealActivityVO, PageVO } from '@/types';
import PageHeader from '@/components/PageHeader.vue';
import StatusTag from '@/components/StatusTag.vue';

const auth = useAuthStore();
const router = useRouter();
const route = useRoute();

const scope = ref<'all' | 'mine' | 'joined'>('all');
const status = ref('all');
const foodType = ref('');
const page = ref(1);
const size = 8;

const data = ref<PageVO<MealActivityVO>>();
const loading = ref(true);
const error = ref<unknown>();

const statusOptions = [
  { value: 'all', label: '全部状态' },
  { value: '0', label: '报名中' },
  { value: '1', label: '已满员' },
  { value: '5', label: '已截止' },
  { value: '2', label: '进行中' },
  { value: '3', label: '已结束' },
  { value: '4', label: '已取消' },
];

async function load() {
  loading.value = true;
  error.value = undefined;
  try {
    data.value = await listMealActivities({
      status: status.value === 'all' ? undefined : Number(status.value),
      foodType: foodType.value.trim() || undefined,
      mine: scope.value === 'mine' ? true : undefined,
      joined: scope.value === 'joined' ? true : undefined,
      page: page.value,
      size,
    });
  } catch (err) {
    error.value = err;
  } finally {
    loading.value = false;
  }
}

watch([scope, status, page], () => void load(), { immediate: true });

function selectScope(value: 'all' | 'mine' | 'joined') {
  if (value !== 'all' && !auth.user) {
    ElMessage.info('登录后才能查看自己的拼单');
    router.push({ name: 'login', query: { redirect: route.fullPath } });
    return;
  }
  scope.value = value;
  page.value = 1;
}

function applyFilter() {
  if (page.value === 1) void load();
  else page.value = 1;
}

function percent(meal: MealActivityVO) {
  if (!meal.maxMembers) return 0;
  return Math.min(100, Math.round((meal.currentMembers / meal.maxMembers) * 100));
}

/* ------------------------------ 发起拼单 ------------------------------ */

const createOpen = ref(false);
const creating = ref(false);
const createFormRef = ref<FormInstance>();
const linkedFoodName = ref('');

const createForm = reactive({
  title: '',
  meetTime: '',
  meetPlace: '',
  foodType: '',
  maxMembers: 4,
  description: '',
  signupDeadline: '',
  relatedFoodId: undefined as number | undefined,
  relatedMerchantId: undefined as number | undefined,
});

const createRules: FormRules = {
  title: [
    { required: true, message: '给拼单起个名字', trigger: 'blur' },
    { max: 30, message: '最多 30 个字', trigger: 'blur' },
  ],
  meetTime: [{ required: true, message: '选择开饭时间', trigger: 'change' }],
  meetPlace: [{ required: true, message: '选择集合地点', trigger: 'change' }],
  maxMembers: [{ required: true, message: '设置人数上限', trigger: 'change' }],
};

const placeGroups = ref<{ area: string; places: string[] }[]>([]);
const foodTypeOptions = ref<string[]>([]);
const optionsLoading = ref(false);

async function loadCreateOptions() {
  optionsLoading.value = true;
  try {
    const [merchants, categories] = await Promise.all([listMerchants(), getCategories()]);
    const byArea = new Map<string, Set<string>>();
    for (const merchant of merchants) {
      if (!merchant.address) continue;
      const area = merchant.campusArea || '校园内';
      if (!byArea.has(area)) byArea.set(area, new Set());
      byArea.get(area)!.add(merchant.address);
    }
    placeGroups.value = [...byArea.entries()].map(([area, places]) => ({ area, places: [...places] }));
    const names = new Set<string>();
    const walk = (list: FoodCategoryVO[]) => {
      for (const category of list) {
        names.add(category.name);
        if (category.children?.length) walk(category.children);
      }
    };
    walk(categories);
    foodTypeOptions.value = [...names];
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    optionsLoading.value = false;
  }
}

function resetCreateForm() {
  createForm.title = '';
  createForm.meetTime = '';
  createForm.meetPlace = '';
  createForm.foodType = '';
  createForm.maxMembers = 4;
  createForm.description = '';
  createForm.signupDeadline = '';
  createForm.relatedFoodId = undefined;
  createForm.relatedMerchantId = undefined;
  linkedFoodName.value = '';
}

function openCreate() {
  if (!auth.user) {
    ElMessage.info('登录后才能发起拼单');
    router.push({ name: 'login', query: { redirect: route.fullPath } });
    return;
  }
  resetCreateForm();
  void loadCreateOptions();

  const foodId = Number(route.query.foodId);
  const merchantId = Number(route.query.merchantId);
  if (Number.isInteger(foodId) && foodId > 0) {
    createForm.relatedFoodId = foodId;
    linkedFoodName.value = typeof route.query.foodName === 'string' ? route.query.foodName : '';
    createForm.title = linkedFoodName.value ? `一起拼「${linkedFoodName.value}」` : '一起拼个饭';
  }
  if (Number.isInteger(merchantId) && merchantId > 0) createForm.relatedMerchantId = merchantId;

  createOpen.value = true;
  void nextTick(() => createFormRef.value?.clearValidate());
}

function clearRelated() {
  createForm.relatedFoodId = undefined;
  createForm.relatedMerchantId = undefined;
  linkedFoodName.value = '';
}

async function submitCreate() {
  const valid = await createFormRef.value?.validate().catch(() => false);
  if (!valid) return;
  if (createForm.signupDeadline && new Date(createForm.signupDeadline) >= new Date(createForm.meetTime)) {
    ElMessage.warning('报名截止时间要早于开饭时间');
    return;
  }
  if (createForm.maxMembers < 2 || createForm.maxMembers > 50) {
    ElMessage.warning('人数上限要在 2-50 之间');
    return;
  }

  creating.value = true;
  try {
    const result = await createMealActivity({
      title: createForm.title.trim(),
      meetTime: new Date(createForm.meetTime).toISOString(),
      meetPlace: createForm.meetPlace.trim(),
      foodType: createForm.foodType.trim() || undefined,
      relatedFoodId: createForm.relatedFoodId,
      relatedMerchantId: createForm.relatedMerchantId,
      maxMembers: createForm.maxMembers,
      description: createForm.description.trim() || undefined,
      signupDeadline: createForm.signupDeadline
        ? new Date(createForm.signupDeadline).toISOString()
        : undefined,
    });
    ElMessage.success('拼单发布成功，等同学来报名吧');
    createOpen.value = false;
    router.push({ name: 'meal-detail', params: { id: result.activityId } });
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    creating.value = false;
  }
}

onMounted(() => {
  if (route.query.create === '1') openCreate();
});
</script>

<template>
  <div class="page">
    <PageHeader
      eyebrow="MEAL TOGETHER"
      title="拼单约饭"
      description="发起一顿饭，等人来拼；报名、退出、成员管理都在详情里。"
    >
      <template #actions>
        <el-button type="primary" :icon="Plus" @click="openCreate">发起拼单</el-button>
      </template>
    </PageHeader>

    <div class="filter-bar">
      <div class="chips">
        <button
          type="button"
          class="chip"
          :class="{ 'is-active': scope === 'all' }"
          @click="selectScope('all')"
        >
          全部活动
        </button>
        <button
          type="button"
          class="chip"
          :class="{ 'is-active': scope === 'mine' }"
          @click="selectScope('mine')"
        >
          我发起的
        </button>
        <button
          type="button"
          class="chip"
          :class="{ 'is-active': scope === 'joined' }"
          @click="selectScope('joined')"
        >
          我参加的
        </button>
      </div>

      <div class="filter-bar__right">
        <el-select v-model="status" style="width: 132px">
          <el-option
            v-for="option in statusOptions"
            :key="option.value"
            :value="option.value"
            :label="option.label"
          />
        </el-select>
        <el-input
          v-model="foodType"
          placeholder="美食类型，如 中餐"
          clearable
          style="width: 170px"
          @keyup.enter="applyFilter"
          @clear="applyFilter"
        />
        <el-button @click="applyFilter">筛选</el-button>
      </div>
    </div>

    <div v-loading="loading" class="meal-grid-wrap">
      <div v-if="error" class="card empty-card">
        <el-empty :description="errText(error)">
          <el-button type="primary" @click="load">重新加载</el-button>
        </el-empty>
      </div>

      <div v-else-if="!loading && !(data?.list.length)" class="card empty-card">
        <el-empty description="这个条件下还没有拼单，发起一个吧">
          <el-button type="primary" @click="openCreate">发起拼单</el-button>
        </el-empty>
      </div>

      <div v-else class="meal-grid">
        <article v-for="meal in data?.list ?? []" :key="meal.activityId" class="meal-card card">
          <div class="meal-card__top">
            <StatusTag kind="meal" :value="meal.status" />
            <span class="meal-card__time">{{ formatMonthDayTime(meal.meetTime) }}</span>
          </div>

          <h3 class="meal-card__title">{{ meal.title }}</h3>

          <p class="meal-card__meta">
            <el-icon><Location /></el-icon>
            {{ meal.meetPlace }}
          </p>
          <p class="meal-card__meta">
            <el-icon><Clock /></el-icon>
            {{ formatDateTime(meal.meetTime) }} 开饭
            <template v-if="meal.foodType"> · {{ meal.foodType }}</template>
          </p>

          <p class="meal-card__desc ellipsis-2">
            {{ meal.description || '发起人还没写说明，点进去看看详情。' }}
          </p>

          <div class="meal-card__progress">
            <div class="progress">
              <span class="progress__bar" :style="{ width: `${percent(meal)}%` }" />
            </div>
            <span>{{ meal.currentMembers }}/{{ meal.maxMembers }} 人</span>
          </div>

          <div class="meal-card__foot">
            <span class="meal-card__creator">
              {{ meal.creatorNickname }} 发起
              <el-tag v-if="meal.joined" type="success" effect="plain" round size="small" style="margin-left: 6px">
                已报名
              </el-tag>
              <el-tag v-if="meal.relatedFoodName" type="warning" effect="plain" round size="small" style="margin-left: 6px">
                {{ meal.relatedFoodName }}
              </el-tag>
            </span>
            <el-button size="small" @click="router.push(`/meals/${meal.activityId}`)">
              查看详情
            </el-button>
          </div>
        </article>
      </div>
    </div>

    <el-pagination
      v-if="(data?.total ?? 0) > size"
      v-model:current-page="page"
      background
      layout="prev, pager, next, total"
      :total="data?.total ?? 0"
      :page-size="size"
    />

    <el-dialog v-model="createOpen" title="发起拼单约饭" width="580px" @closed="resetCreateForm">
      <div v-if="createForm.relatedFoodId" class="linked-food">
        <el-tag type="warning" effect="light" round>
          关联美食：{{ linkedFoodName || `#${createForm.relatedFoodId}` }}
        </el-tag>
        <el-button text size="small" @click="clearRelated">取消关联</el-button>
      </div>

      <el-form
        ref="createFormRef"
        :model="createForm"
        :rules="createRules"
        label-position="top"
        class="form-grid"
      >
        <el-form-item label="活动名称" prop="title" class="span-2">
          <el-input v-model="createForm.title" maxlength="30" show-word-limit placeholder="如：今晚黄焖鸡拼单" />
        </el-form-item>
        <el-form-item label="开饭时间" prop="meetTime">
          <el-date-picker
            v-model="createForm.meetTime"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            format="YYYY-MM-DD HH:mm"
            placeholder="选择时间"
          />
        </el-form-item>
        <el-form-item label="集合地点" prop="meetPlace">
          <el-select
            v-model="createForm.meetPlace"
            placeholder="选择集合地点"
            :loading="optionsLoading"
            style="width: 100%"
          >
            <el-option-group v-for="group in placeGroups" :key="group.area" :label="group.area">
              <el-option v-for="place in group.places" :key="place" :label="place" :value="place" />
            </el-option-group>
          </el-select>
        </el-form-item>
        <el-form-item label="人数上限" prop="maxMembers">
          <el-input-number v-model="createForm.maxMembers" :min="2" :max="50" />
        </el-form-item>
        <el-form-item label="美食类型">
          <el-select
            v-model="createForm.foodType"
            placeholder="选填"
            clearable
            :loading="optionsLoading"
            style="width: 100%"
          >
            <el-option v-for="type in foodTypeOptions" :key="type" :label="type" :value="type" />
          </el-select>
        </el-form-item>
        <el-form-item label="报名截止" class="span-2">
          <el-date-picker
            v-model="createForm.signupDeadline"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            format="YYYY-MM-DD HH:mm"
            placeholder="选填，需早于开饭时间"
          />
        </el-form-item>
        <el-form-item label="活动说明" class="span-2">
          <el-input
            v-model="createForm.description"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="差几个人、AA 还是请客、想吃什么…"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="createOpen = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="submitCreate">发布拼单</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.meal-grid-wrap {
  min-height: 200px;
}

.linked-food {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
  padding: 10px 12px;
  border-radius: 10px;
  background: #fdf6ee;
  border: 1px dashed #f0d8c2;
}
</style>
