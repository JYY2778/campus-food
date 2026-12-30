<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { ArrowLeft, Clock, Food, Location, User } from '@element-plus/icons-vue';
import {
  cancelMealActivity,
  getMealActivity,
  getMealFeedback,
  getMealMembers,
  joinMealActivity,
  quitMealActivity,
  removeMealMember,
  submitMealFeedback,
} from '@/api/meal';
import { errText } from '@/api/http';
import { useAuthStore } from '@/stores/auth';
import { formatDateTime } from '@/lib/format';
import type { MealActivityMemberVO, MealActivityVO, MealFeedbackVO } from '@/types';
import StatusTag from '@/components/StatusTag.vue';

const auth = useAuthStore();
const route = useRoute();
const router = useRouter();

const activityId = computed(() => Number(route.params.id));
const meal = ref<MealActivityVO>();
const loading = ref(true);
const error = ref<unknown>();
const busy = ref(false);

const members = ref<MealActivityMemberVO[]>([]);
const feedback = ref<MealFeedbackVO[]>([]);
const feedbackError = ref<unknown>();

const memberList = computed(() =>
  members.value.length ? members.value : (meal.value?.members ?? []),
);
const percent = computed(() => {
  const value = meal.value;
  if (!value || !value.maxMembers) return 0;
  return Math.min(100, Math.round((value.currentMembers / value.maxMembers) * 100));
});
const canJoin = computed(
  () =>
    Boolean(meal.value && auth.user && !meal.value.isCreator && !meal.value.joined) &&
    meal.value?.status === 0,
);
const canQuit = computed(
  () =>
    Boolean(meal.value && !meal.value.isCreator && meal.value.joined) &&
    [0, 1, 5].includes(meal.value?.status ?? -1),
);
const canCancel = computed(
  () => Boolean(meal.value?.isCreator) && [0, 1, 5].includes(meal.value?.status ?? -1),
);
const cancelled = computed(() => meal.value?.status === 4);
const closed = computed(() => meal.value?.status === 5);
const canManageMembers = computed(
  () => Boolean(meal.value?.isCreator) && [0, 1, 2, 5].includes(meal.value?.status ?? -1),
);
const progressHint = computed(() => {
  const value = meal.value;
  if (!value) return '';
  if (closed.value) return '报名已截止';
  if (value.maxMembers - value.currentMembers <= 0) return '已满员';
  return `还差 ${value.maxMembers - value.currentMembers} 人`;
});
const canReadFeedback = computed(
  () => Boolean(auth.user && meal.value?.joined) && [2, 3].includes(meal.value?.status ?? -1),
);
const canFeedback = computed(() => canReadFeedback.value && [2, 3].includes(meal.value?.status ?? -1));

async function loadMembers() {
  try {
    members.value = await getMealMembers(activityId.value);
  } catch {
    members.value = meal.value?.members ?? [];
  }
}

async function loadFeedback() {
  feedbackError.value = undefined;
  try {
    feedback.value = await getMealFeedback(activityId.value);
  } catch (err) {
    feedbackError.value = err;
    feedback.value = [];
  }
}

async function loadMeal() {
  loading.value = true;
  error.value = undefined;
  try {
    meal.value = await getMealActivity(activityId.value);
    members.value = [];
    feedback.value = [];
    feedbackError.value = undefined;
    await Promise.all([
      auth.user && meal.value.isCreator ? loadMembers() : undefined,
      canReadFeedback.value ? loadFeedback() : undefined,
    ]);
  } catch (err) {
    error.value = err;
  } finally {
    loading.value = false;
  }
}

watch(activityId, () => void loadMeal(), { immediate: true });

function goLogin() {
  router.push({ name: 'login', query: { redirect: route.fullPath } });
}

async function join() {
  if (!auth.user) {
    goLogin();
    return;
  }
  busy.value = true;
  try {
    await joinMealActivity(activityId.value);
    ElMessage.success('报名成功，记得准时赴约');
    await loadMeal();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    busy.value = false;
  }
}

async function quit() {
  try {
    await ElMessageBox.confirm('确定退出这个拼单吗？', '退出拼单', {
      type: 'warning',
      confirmButtonText: '退出',
      cancelButtonText: '再看看',
    });
  } catch {
    return;
  }
  busy.value = true;
  try {
    await quitMealActivity(activityId.value);
    ElMessage.success('已退出拼单');
    await loadMeal();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    busy.value = false;
  }
}

async function cancelActivity() {
  let reason = '';
  try {
    const result = await ElMessageBox.prompt(
      '取消后活动会保留只读页面，原因会展示给查看者；取消不可恢复。',
      '取消拼单',
      {
        type: 'warning',
        confirmButtonText: '确认取消',
        cancelButtonText: '不取消',
        inputPlaceholder: '如：人数不够（选填）',
        inputValue: '',
      },
    );
    reason = result.value ?? '';
  } catch {
    return;
  }
  busy.value = true;
  try {
    await cancelMealActivity(activityId.value, { reason: reason.trim() || undefined });
    ElMessage.success('活动已取消');
    await loadMeal();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    busy.value = false;
  }
}

async function removeMember(member: MealActivityMemberVO) {
  try {
    await ElMessageBox.confirm(`确定把「${member.nickname}」移出活动吗？`, '移出成员', {
      type: 'warning',
      confirmButtonText: '移出',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }
  busy.value = true;
  try {
    await removeMealMember(activityId.value, member.userId);
    ElMessage.success('已移出成员');
    await loadMeal();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    busy.value = false;
  }
}

/* ------------------------------ 反馈 ------------------------------ */

const feedbackOpen = ref(false);
const feedbackSending = ref(false);
const feedbackForm = reactive({ toUserId: 0, score: 5, content: '' });

const feedbackTargets = computed(() =>
  memberList.value.filter((item) => item.userId !== auth.user?.id && item.status === 1),
);

function openFeedback() {
  if (!auth.user) {
    goLogin();
    return;
  }
  if (!canFeedback.value) {
    ElMessage.info('活动结束后就可以写反馈了');
    return;
  }
  feedbackForm.toUserId = 0;
  feedbackForm.score = 5;
  feedbackForm.content = '';
  feedbackOpen.value = true;
}

async function sendFeedback() {
  if (!meal.value) return;
  feedbackSending.value = true;
  try {
    await submitMealFeedback(activityId.value, {
      toUserId: feedbackForm.toUserId || undefined,
      score: feedbackForm.score,
      content: feedbackForm.content.trim() || undefined,
    });
    ElMessage.success('反馈已提交');
    feedbackOpen.value = false;
    await loadFeedback();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    feedbackSending.value = false;
  }
}
</script>

<template>
  <div class="page">
    <button type="button" class="back-link" @click="router.push('/meals')">
      <el-icon><ArrowLeft /></el-icon>
      拼单约饭
    </button>

    <div v-if="loading" class="card loading-block">
      <span class="spinner" />
      正在加载拼单…
    </div>

    <div v-else-if="error" class="card empty-card">
      <el-empty :description="errText(error)">
        <el-button type="primary" @click="loadMeal">重新加载</el-button>
        <el-button @click="router.push('/meals')">回拼单列表</el-button>
      </el-empty>
    </div>

    <template v-else-if="meal">
      <div class="meal-detail">
        <div class="meal-detail__main">
          <section class="card card--pad">
            <div class="meal-detail__head">
              <StatusTag kind="meal" :value="meal.status" />
              <span>{{ meal.creatorNickname }} 发起</span>
              <el-tag v-if="meal.isCreator" type="warning" effect="plain" round size="small">
                我是发起人
              </el-tag>
              <el-tag v-else-if="meal.joined" type="success" effect="plain" round size="small">
                已报名
              </el-tag>
            </div>

            <h1 class="meal-detail__title">{{ meal.title }}</h1>

            <div class="meal-detail__meta">
              <div class="meal-meta-item">
                <el-icon><Clock /></el-icon>
                <div>
                  <small>开饭时间</small>
                  <strong>{{ formatDateTime(meal.meetTime) }}</strong>
                </div>
              </div>
              <div class="meal-meta-item">
                <el-icon><Location /></el-icon>
                <div>
                  <small>集合地点</small>
                  <strong>{{ meal.meetPlace }}</strong>
                </div>
              </div>
              <div class="meal-meta-item">
                <el-icon><User /></el-icon>
                <div>
                  <small>人数</small>
                  <strong>{{ meal.currentMembers }} / {{ meal.maxMembers }} 人</strong>
                </div>
              </div>
              <div class="meal-meta-item">
                <el-icon><Clock /></el-icon>
                <div>
                  <small>报名截止</small>
                  <strong>{{ meal.signupDeadline ? formatDateTime(meal.signupDeadline) : '不限' }}</strong>
                </div>
              </div>
              <div v-if="meal.foodType" class="meal-meta-item">
                <el-icon><Food /></el-icon>
                <div>
                  <small>美食类型</small>
                  <strong>{{ meal.foodType }}</strong>
                </div>
              </div>
              <div v-if="meal.relatedFoodId" class="meal-meta-item">
                <el-icon><Food /></el-icon>
                <div>
                  <small>关联美食</small>
                  <router-link :to="`/food/${meal.relatedFoodId}`">
                    <strong>{{ meal.relatedFoodName || `#${meal.relatedFoodId}` }}</strong>
                  </router-link>
                </div>
              </div>
            </div>

            <p v-if="meal.description" class="meal-detail__desc">{{ meal.description }}</p>

            <div class="meal-detail__progress">
              <div class="meal-detail__progress-head">
                <span>已报名 {{ meal.currentMembers }} 人</span>
                <strong>{{ progressHint }}</strong>
              </div>
              <div class="progress">
                <span class="progress__bar" :style="{ width: `${percent}%` }" />
              </div>
            </div>

            <el-alert
              v-if="cancelled"
              type="info"
              :closable="false"
              show-icon
              title="这个活动已经取消了"
              style="margin-top: 16px"
            >
              <p v-if="meal.cancelReason">原因：{{ meal.cancelReason }}</p>
              <p v-if="meal.cancelledAt">取消时间：{{ formatDateTime(meal.cancelledAt) }}</p>
              <p>活动已取消，报名、退出与评价均不可用。</p>
            </el-alert>
            <el-alert
              v-else-if="meal.status === 1 && !meal.joined"
              type="warning"
              :closable="false"
              show-icon
              title="人数已满，等有人退出再试试"
              style="margin-top: 16px"
            />
            <el-alert
              v-else-if="closed"
              type="warning"
              :closable="false"
              show-icon
              :title="meal.joined ? '报名已截止，请准时赴约' : '报名已截止，不再接受新报名'"
              style="margin-top: 16px"
            >
              <p v-if="meal.isCreator">你仍可以调整成员名单或取消活动。</p>
              <p v-else-if="meal.joined">如需退出，仍可在开饭前退出拼单。</p>
              <p v-else>报名截止时间已过，可以查看活动详情或关注其他拼单。</p>
            </el-alert>

            <div class="meal-detail__actions">
              <el-button
                v-if="!auth.user && meal.status === 0"
                type="primary"
                size="large"
                @click="goLogin"
              >
                登录后报名
              </el-button>
              <el-button
                v-if="canJoin"
                type="primary"
                size="large"
                :loading="busy"
                @click="join"
              >
                报名参加
              </el-button>
              <el-button
                v-if="canQuit"
                type="warning"
                size="large"
                plain
                :loading="busy"
                @click="quit"
              >
                退出拼单
              </el-button>
              <el-button
                v-if="canCancel"
                type="danger"
                size="large"
                plain
                :loading="busy"
                @click="cancelActivity"
              >
                取消活动
              </el-button>
              <el-button v-if="canFeedback" type="primary" plain size="large" @click="openFeedback">
                写活动反馈
              </el-button>
            </div>
          </section>
        </div>

        <aside>
          <div class="card card--pad side-card">
            <h3>参与成员（{{ meal.currentMembers }}/{{ meal.maxMembers }}）</h3>
            <div v-if="!memberList.length" class="muted" style="font-size: 12px">
              成员名单仅发起人和参与者可见，或还没有人报名。
            </div>
            <div v-else class="member-list">
              <div v-for="member in memberList" :key="member.userId" class="member-row">
                <el-avatar :size="34" :src="member.avatarUrl || undefined" class="member-row__avatar">
                  {{ member.nickname.slice(0, 1) }}
                </el-avatar>
                <div class="member-row__body">
                  <strong>{{ member.nickname }}</strong>
                  <span>
                    {{ member.role === 1 ? '发起人' : '成员' }} ·
                    {{ member.status === 1 ? '已报名' : member.status === 2 ? '已退出' : '被移除' }}
                  </span>
                </div>
                <el-button
                  v-if="canManageMembers && member.userId !== auth.user?.id && member.status === 1"
                  text
                  type="danger"
                  size="small"
                  :disabled="busy"
                  @click="removeMember(member)"
                >
                  移出
                </el-button>
              </div>
            </div>
          </div>

          <div class="card card--pad side-card" style="margin-top: 16px">
            <h3>约饭小提示</h3>
            <p class="muted" style="font-size: 12px; line-height: 1.8">
              报名后请按时到集合地点；发起人可以移出成员、取消活动。活动结束后别忘了互相评价。
            </p>
          </div>
        </aside>
      </div>

      <section v-if="!cancelled" class="card card--pad feedback-section">
        <div class="section-head" style="margin-bottom: 14px">
          <div>
            <span class="section-head__eyebrow">FEEDBACK</span>
            <h2>活动反馈</h2>
            <p>参加过活动的人可以评价这次拼单，或单独评价某位同学</p>
          </div>
          <el-button type="primary" plain :disabled="!canFeedback" @click="openFeedback">
            写反馈
          </el-button>
        </div>

        <div v-if="!canReadFeedback || feedbackError" class="muted" style="font-size: 12.5px">
          只有参加过活动的人可以查看反馈。
        </div>
        <el-empty v-else-if="!feedback.length" description="还没有反馈，活动结束后来说两句吧" :image-size="72" />
        <div v-else class="feedback-list">
          <div v-for="item in feedback" :key="item.feedbackId" class="feedback-item">
            <div class="feedback-item__head">
              <strong>{{ item.fromNickname }}</strong>
              <el-rate :model-value="item.score" disabled size="small" />
              <span>{{ formatDateTime(item.createdAt) }}</span>
            </div>
            <p>{{ item.content || '只打了分，没留文字。' }}</p>
            <span v-if="item.toUserId" class="muted" style="font-size: 10.5px">
              评价对象：用户 #{{ item.toUserId }}
            </span>
          </div>
        </div>
      </section>
    </template>

    <el-dialog v-model="feedbackOpen" title="活动反馈" width="440px">
      <el-form label-position="top">
        <el-form-item label="评价对象">
          <el-select v-model="feedbackForm.toUserId" style="width: 100%">
            <el-option :value="0" label="评价这次活动" />
            <el-option
              v-for="member in feedbackTargets"
              :key="member.userId"
              :value="member.userId"
              :label="member.nickname"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="评分">
          <el-rate v-model="feedbackForm.score" />
        </el-form-item>
        <el-form-item label="说两句">
          <el-input
            v-model="feedbackForm.content"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="这次拼单怎么样？"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="feedbackOpen = false">取消</el-button>
        <el-button type="primary" :loading="feedbackSending" @click="sendFeedback">提交反馈</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.feedback-section {
  margin-top: 20px;
}
</style>
