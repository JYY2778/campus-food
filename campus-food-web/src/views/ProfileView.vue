<script setup lang="ts">
import ImageUpload from '@/components/ImageUpload.vue';
import { computed, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus';
import { Delete, Picture, Plus, Refresh } from '@element-plus/icons-vue';
import {
  addFeed,
  deleteFeed,
  getProfile,
  getReminders,
  listFavorites,
  listFeeds,
  removeFavorite,
  updateProfile,
  updateReminder,
} from '@/api/user';
import { errText } from '@/api/http';
import { useAuthStore } from '@/stores/auth';
import {
  formatDate,
  formatDateTime,
  money,
  splitTags,
  timeAgo,
} from '@/lib/format';
import type {
  FavoritiesVO,
  FeedVO,
  PageVO,
  RemindVO,
  UpdateProfileDTO,
  UserProfileVO,
} from '@/types';
import PageHeader from '@/components/PageHeader.vue';
import StatusTag from '@/components/StatusTag.vue';
import CoverImage from '@/components/CoverImage.vue';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();

const allowedTabs = ['profile', 'favorites', 'feeds', 'reminders'];
const tab = ref(
  typeof route.query.tab === 'string' && allowedTabs.includes(route.query.tab)
    ? route.query.tab
    : 'profile',
);

watch(tab, (value) => {
  if (route.query.tab !== value) router.replace({ query: { ...route.query, tab: value } });
});
watch(
  () => route.query.tab,
  (value) => {
    if (typeof value === 'string' && allowedTabs.includes(value) && value !== tab.value) {
      tab.value = value;
    }
  },
);

/* ------------------------------ 资料 ------------------------------ */

interface ProfileForm {
  nickname: string;
  gender: number;
  avatarUrl: string;
  school: string;
  major: string;
  bio: string;
  tasteTags: string;
  dislikeIngredients: string;
  privacyFeed: number;
  privacyAddFriend: number;
}

const profile = ref<UserProfileVO>();
const profileLoading = ref(true);
const savingProfile = ref(false);
const profileFormRef = ref<FormInstance>();

const form = reactive<ProfileForm>({
  nickname: '',
  gender: 0,
  avatarUrl: '',
  school: '',
  major: '',
  bio: '',
  tasteTags: '',
  dislikeIngredients: '',
  privacyFeed: 1,
  privacyAddFriend: 1,
});
const avatarPreviewFailed = ref(false);

watch(
  () => form.avatarUrl,
  () => {
    avatarPreviewFailed.value = false;
  },
);

const profileRules: FormRules = {
  nickname: [
    { required: true, message: '昵称不能为空', trigger: 'blur' },
    { min: 2, max: 20, message: '昵称 2-20 个字', trigger: 'blur' },
  ],
};

const initial = computed(() => (profile.value?.nickname ?? auth.user?.nickname ?? '同学').slice(0, 1));
const tasteTagList = computed(() => splitTags(profile.value?.tasteTags));
const dislikeList = computed(() => splitTags(profile.value?.dislikeIngredients));

const privacyFeedOn = computed({
  get: () => form.privacyFeed === 1,
  set: (value: boolean) => {
    form.privacyFeed = value ? 1 : 0;
  },
});
const privacyFriendOn = computed({
  get: () => form.privacyAddFriend === 1,
  set: (value: boolean) => {
    form.privacyAddFriend = value ? 1 : 0;
  },
});

function fillProfile(value: UserProfileVO) {
  profile.value = value;
  Object.assign(form, {
    nickname: value.nickname ?? '',
    gender: value.gender ?? 0,
    avatarUrl: value.avatarUrl ?? '',
    school: value.school ?? '',
    major: value.major ?? '',
    bio: value.bio ?? '',
    tasteTags: value.tasteTags ?? '',
    dislikeIngredients: value.dislikeIngredients ?? '',
    privacyFeed: value.privacyFeed ?? 1,
    privacyAddFriend: value.privacyAddFriend ?? 1,
  });
}

async function loadProfile() {
  profileLoading.value = true;
  try {
    fillProfile(await getProfile());
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    profileLoading.value = false;
  }
}

async function saveProfile() {
  const valid = await profileFormRef.value?.validate().catch(() => false);
  if (!valid) return;
  savingProfile.value = true;
  try {
    const payload: UpdateProfileDTO = {
      nickname: form.nickname.trim(),
      gender: form.gender,
      avatarUrl: form.avatarUrl.trim() || undefined,
      school: form.school.trim() || undefined,
      major: form.major.trim() || undefined,
      bio: form.bio.trim() || undefined,
      tasteTags: form.tasteTags.trim() || undefined,
      dislikeIngredients: form.dislikeIngredients.trim() || undefined,
      privacyFeed: form.privacyFeed,
      privacyAddFriend: form.privacyAddFriend,
    };
    const updated = await updateProfile(payload);
    fillProfile(updated);
    auth.patchUser({ nickname: updated.nickname, avatarUrl: updated.avatarUrl });
    ElMessage.success('资料已保存');
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    savingProfile.value = false;
  }
}

/* ------------------------------ 收藏 ------------------------------ */

const favType = ref<0 | 1 | 2>(0);
const favTypes: { value: 0 | 1 | 2; label: string }[] = [
  { value: 0, label: '全部' },
  { value: 1, label: '美食' },
  { value: 2, label: '店铺' },
];
const favPage = ref(1);
const favSize = 6;
const favorites = ref<PageVO<FavoritiesVO>>();
const favLoading = ref(true);
const favError = ref<unknown>();

async function loadFavorites() {
  favLoading.value = true;
  favError.value = undefined;
  try {
    favorites.value = await listFavorites({
      targetType: favType.value === 0 ? undefined : (favType.value as 1 | 2),
      page: favPage.value,
      size: favSize,
    });
  } catch (err) {
    favError.value = err;
  } finally {
    favLoading.value = false;
  }
}

watch([favType, favPage], () => void loadFavorites(), { immediate: true });

function selectFavType(value: 0 | 1 | 2) {
  favType.value = value;
  favPage.value = 1;
}

function favoriteLink(item: FavoritiesVO) {
  return item.targetType === 1 ? `/food/${item.targetId}` : `/merchants/${item.targetId}`;
}

async function removeFavoriteItem(item: FavoritiesVO) {
  try {
    await ElMessageBox.confirm(`确定取消收藏「${item.title}」吗？`, '取消收藏', {
      type: 'warning',
      confirmButtonText: '取消收藏',
      cancelButtonText: '再想想',
    });
  } catch {
    return;
  }
  try {
    await removeFavorite({ targetId: item.targetId, targetType: item.targetType });
    ElMessage.success('已取消收藏');
    if (favorites.value?.list.length === 1 && favPage.value > 1) favPage.value -= 1;
    else await loadFavorites();
  } catch (err) {
    ElMessage.error(errText(err));
  }
}

/* ------------------------------ 动态 ------------------------------ */

const feeds = ref<PageVO<FeedVO>>();
const feedPage = ref(1);
const feedSize = 5;
const feedLoading = ref(true);
const feedError = ref<unknown>();
const feedContent = ref('');
const feedImages = ref<string[]>(['']);
const feedPrivacy = ref(1);
const publishing = ref(false);

async function loadFeeds() {
  feedLoading.value = true;
  feedError.value = undefined;
  try {
    feeds.value = await listFeeds({ page: feedPage.value, size: feedSize });
  } catch (err) {
    feedError.value = err;
  } finally {
    feedLoading.value = false;
  }
}

watch(feedPage, () => void loadFeeds(), { immediate: true });

function addImageInput() {
  if (feedImages.value.length >= 9) {
    ElMessage.info('最多 9 张图片');
    return;
  }
  feedImages.value.push('');
}

function removeImageInput(index: number) {
  feedImages.value.splice(index, 1);
  if (feedImages.value.length === 0) feedImages.value.push('');
}

async function publishFeed() {
  const content = feedContent.value.trim();
  if (!content) {
    ElMessage.warning('写点什么再发布吧');
    return;
  }
  if (content.length > 1000) {
    ElMessage.warning('动态内容不能超过 1000 字');
    return;
  }
  const images = feedImages.value.map((url) => url.trim()).filter(Boolean);
  if (images.length > 9) {
    ElMessage.warning('最多 9 张图片');
    return;
  }

  publishing.value = true;
  try {
    await addFeed({ content, images: images.length ? images : undefined, privacy: feedPrivacy.value });
    ElMessage.success('动态已发布，审核通过后会展示');
    feedContent.value = '';
    feedImages.value = [''];
    feedPrivacy.value = 1;
    feedPage.value = 1;
    await loadFeeds();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    publishing.value = false;
  }
}

async function removeFeed(item: FeedVO) {
  try {
    await ElMessageBox.confirm('删除后无法恢复，确定删除这条动态吗？', '删除动态', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }
  try {
    await deleteFeed(item.feedId);
    ElMessage.success('动态已删除');
    if (feeds.value?.list.length === 1 && feedPage.value > 1) feedPage.value -= 1;
    else await loadFeeds();
  } catch (err) {
    ElMessage.error(errText(err));
  }
}

/* ------------------------------ 提醒 ------------------------------ */

const reminders = ref<RemindVO[]>([]);
const remindersLoading = ref(true);
const savingReminder = ref<string | null>(null);

const reminderDesc: Record<string, string> = {
  CAMPAIGN: '店铺优惠、活动上新时，站内消息提醒你。',
  FRIEND_FEED: '好友发布美食动态时提醒你，别错过。',
  ORDER: '商家接单、订单完成等状态变化提醒。',
};

async function loadReminders() {
  remindersLoading.value = true;
  try {
    reminders.value = await getReminders();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    remindersLoading.value = false;
  }
}

async function toggleReminder(item: RemindVO, value: string | number | boolean) {
  const enabled = Boolean(value);
  savingReminder.value = item.remindType;
  try {
    const updated = await updateReminder({
      remindType: item.remindType as 'CAMPAIGN' | 'FRIEND_FEED' | 'ORDER',
      enabled,
    });
    item.enabled = updated.enabled;
    ElMessage.success('提醒设置已更新');
  } catch (err) {
    ElMessage.error(errText(err));
    await loadReminders();
  } finally {
    savingReminder.value = null;
  }
}

function refreshAll() {
  void loadProfile();
  void loadFavorites();
  void loadFeeds();
  void loadReminders();
  ElMessage.info('已刷新');
}

loadProfile();
loadReminders();
</script>

<template>
  <div class="page">
    <PageHeader
      eyebrow="PROFILE"
      title="我的主页"
      description="资料、收藏、动态和提醒都在这里；口味标签会参与个性化推荐打分。"
    >
      <template #actions>
        <el-button :icon="Refresh" @click="refreshAll">刷新</el-button>
      </template>
    </PageHeader>

    <el-tabs v-model="tab" class="page-tabs">
      <el-tab-pane label="个人资料" name="profile">
        <div v-loading="profileLoading" class="card card--pad">
          <div v-if="profile" class="profile-summary">
            <div class="profile-summary__avatar">
              <img
                v-if="form.avatarUrl.trim() && !avatarPreviewFailed"
                :src="form.avatarUrl.trim()"
                alt="头像预览"
                @error="avatarPreviewFailed = true"
              />
              <template v-else>{{ initial }}</template>
            </div>
            <div class="profile-summary__main">
              <h2>{{ profile.nickname }}</h2>
              <p>{{ profile.phone || profile.email || '未绑定手机号 / 邮箱' }}</p>
              <div class="profile-summary__tags">
                <StatusTag kind="role" :value="profile.roleId" />
                <el-tag
                  :type="profile.status === 1 ? 'success' : 'info'"
                  effect="light"
                  round
                  size="small"
                >
                  {{ profile.status === 1 ? '账号正常' : '账号已禁用' }}
                </el-tag>
                <el-tag v-if="profile.school" type="info" effect="plain" round size="small">
                  {{ profile.school }}
                </el-tag>
                <el-tag v-for="tag in tasteTagList" :key="tag" type="warning" effect="plain" round size="small">
                  {{ tag }}
                </el-tag>
              </div>
            </div>
            <div class="profile-summary__id">ID {{ profile.id }}</div>
          </div>

          <el-form
            ref="profileFormRef"
            :model="form"
            :rules="profileRules"
            label-position="top"
            class="form-grid"
          >
            <el-form-item label="昵称" prop="nickname">
              <el-input v-model="form.nickname" maxlength="20" show-word-limit />
            </el-form-item>
            <el-form-item label="性别">
              <el-radio-group v-model="form.gender">
                <el-radio :value="0">保密</el-radio>
                <el-radio :value="1">男</el-radio>
                <el-radio :value="2">女</el-radio>
              </el-radio-group>
            </el-form-item>
            <el-form-item label="学校">
              <el-input v-model="form.school" maxlength="40" placeholder="如：某某大学" />
            </el-form-item>
            <el-form-item label="专业">
              <el-input v-model="form.major" maxlength="40" placeholder="如：软件工程" />
            </el-form-item>
            <el-form-item label="头像链接" class="span-2">
              <el-input v-model="form.avatarUrl" placeholder="https://…（可填图片地址或 /uploads/ 路径）" />
              <ImageUpload biz-type="AVATAR" @uploaded="form.avatarUrl = $event" />
            </el-form-item>
            <el-form-item label="口味标签" class="span-2">
              <el-input v-model="form.tasteTags" placeholder="逗号分隔，如：辣,咸鲜,重口" />
              <span class="field-tip">会与美食的 tasteTags 匹配，参与推荐打分</span>
            </el-form-item>
            <el-form-item label="忌口 / 不吃的食材" class="span-2">
              <el-input v-model="form.dislikeIngredients" placeholder="逗号分隔，如：香菜,折耳根" />
            </el-form-item>
            <el-form-item label="个人简介" class="span-2">
              <el-input
                v-model="form.bio"
                type="textarea"
                :rows="3"
                maxlength="200"
                show-word-limit
                placeholder="介绍一下自己的吃货属性"
              />
            </el-form-item>

            <el-form-item label="隐私设置" class="span-2">
              <div class="privacy-list">
                <div class="privacy-row">
                  <div>
                    <strong>公开我的动态</strong>
                    <span>关闭后动态仅自己可见</span>
                  </div>
                  <el-switch v-model="privacyFeedOn" />
                </div>
                <div class="privacy-row">
                  <div>
                    <strong>允许陌生人添加好友</strong>
                    <span>关闭后只能收到好友推荐</span>
                  </div>
                  <el-switch v-model="privacyFriendOn" />
                </div>
              </div>
            </el-form-item>
          </el-form>

          <div class="form-actions">
            <el-button @click="profile && fillProfile(profile)">还原</el-button>
            <el-button type="primary" :loading="savingProfile" @click="saveProfile">保存资料</el-button>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="我的收藏" name="favorites">
        <div class="filter-bar">
          <div class="chips">
            <button
              v-for="item in favTypes"
              :key="item.value"
              type="button"
              class="chip"
              :class="{ 'is-active': favType === item.value }"
              @click="selectFavType(item.value)"
            >
              {{ item.label }}
            </button>
          </div>
          <span class="filter-bar__hint">共 {{ favorites?.total ?? 0 }} 个收藏</span>
        </div>

        <div v-loading="favLoading" class="favorites-wrap">
          <div v-if="favError" class="card empty-card">
            <el-empty :description="errText(favError)">
              <el-button type="primary" @click="loadFavorites">重新加载</el-button>
            </el-empty>
          </div>
          <el-empty
            v-else-if="!favLoading && !(favorites?.list.length)"
            description="还没有收藏，去美食详情页点个星吧"
          >
            <el-button type="primary" @click="router.push('/')">去发现美食</el-button>
          </el-empty>
          <div v-else class="fav-grid">
            <article v-for="item in favorites?.list ?? []" :key="item.favoriteId" class="fav-card">
              <router-link :to="favoriteLink(item)" class="fav-card__cover">
                <CoverImage :src="item.coverUrl" :alt="item.title" :seed="item.targetId" />
              </router-link>
              <div class="fav-card__body">
                <router-link :to="favoriteLink(item)">
                  <h3 class="ellipsis">{{ item.title }}</h3>
                </router-link>
                <span class="fav-card__sub ellipsis">
                  {{ item.subTitle || (item.targetType === 1 ? '美食' : '店铺') }}
                </span>
                <div class="fav-card__meta">
                  <span v-if="item.price !== null" class="fav-card__price">{{ money(item.price) }}</span>
                  <span v-if="item.avgScore">评分 {{ item.avgScore }}</span>
                  <span>{{ formatDate(item.createdAt) }}</span>
                </div>
              </div>
              <div class="fav-card__actions">
                <el-button text type="danger" size="small" @click="removeFavoriteItem(item)">
                  取消收藏
                </el-button>
              </div>
            </article>
          </div>
        </div>

        <el-pagination
          v-if="(favorites?.total ?? 0) > favSize"
          v-model:current-page="favPage"
          background
          layout="prev, pager, next, total"
          :total="favorites?.total ?? 0"
          :page-size="favSize"
        />
      </el-tab-pane>

      <el-tab-pane label="我的动态" name="feeds">
        <div class="feed-composer">
          <el-input
            v-model="feedContent"
            type="textarea"
            :rows="3"
            maxlength="1000"
            show-word-limit
            placeholder="今天吃了什么？拍张照、写两句，分享给同学。"
          />
          <div class="feed-images-input">
            <div v-for="(_, index) in feedImages" :key="index" class="feed-images-input__row">
              <el-image
                v-if="feedImages[index]"
                :src="feedImages[index]"
                fit="cover"
                class="feed-images-input__thumb"
                :preview-src-list="[feedImages[index]]"
                preview-teleported
              >
                <template #error>
                  <div class="feed-images-input__thumb--bad">!</div>
                </template>
              </el-image>
              <div v-else class="feed-images-input__thumb feed-images-input__thumb--empty">
                <el-icon><Picture /></el-icon>
              </div>
              <el-input
                v-model="feedImages[index]"
                size="small"
                placeholder="图片链接 https://…（选填）"
              />
              <ImageUpload biz-type="FEED" @uploaded="feedImages[index] = $event" />
              <el-button text :icon="Delete" @click="removeImageInput(index)" />
            </div>
            <div>
              <el-button
                text
                type="primary"
                :icon="Plus"
                :disabled="feedImages.length >= 9"
                @click="addImageInput"
              >
                添加图片链接（最多 9 张）
              </el-button>
            </div>
          </div>
          <div class="feed-composer__foot">
            <el-select v-model="feedPrivacy" style="width: 150px">
              <el-option :value="1" label="公开" />
              <el-option :value="0" label="仅自己" />
            </el-select>
            <el-button type="primary" :loading="publishing" @click="publishFeed">发布动态</el-button>
          </div>
        </div>

        <div v-loading="feedLoading" class="feed-list">
          <div v-if="feedError" class="card empty-card">
            <el-empty :description="errText(feedError)">
              <el-button type="primary" @click="loadFeeds">重新加载</el-button>
            </el-empty>
          </div>
          <el-empty v-else-if="!feedLoading && !(feeds?.list.length)" description="还没发过动态，分享今天吃到的美食吧" />
          <article v-for="feed in feeds?.list ?? []" :key="feed.feedId" class="feed-item">
            <div class="feed-item__head">
              <div class="feed-item__meta">
                <StatusTag kind="privacy" :value="feed.privacy" />
                <span class="feed-item__time">{{ timeAgo(feed.createdAt) }}</span>
              </div>
              <el-button text type="danger" size="small" :icon="Delete" @click="removeFeed(feed)">
                删除
              </el-button>
            </div>
            <p class="feed-item__content">{{ feed.content }}</p>
            <div v-if="feed.images?.length" class="feed-images">
              <CoverImage
                v-for="(image, index) in feed.images"
                :key="`${feed.feedId}-${index}`"
                :src="image"
                :alt="`动态图片 ${index + 1}`"
                :seed="`${feed.feedId}-${index}`"
                :preview-src-list="feed.images"
                :preview-index="index"
              />
            </div>
            <div class="feed-item__foot">
              <span>喜欢 {{ feed.likeCount }}</span>
              <span>评论 {{ feed.commentCount }}</span>
              <span class="spacer" />
              <span>{{ formatDateTime(feed.createdAt) }}</span>
            </div>
          </article>
        </div>

        <el-pagination
          v-if="(feeds?.total ?? 0) > feedSize"
          v-model:current-page="feedPage"
          background
          layout="prev, pager, next, total"
          :total="feeds?.total ?? 0"
          :page-size="feedSize"
        />
      </el-tab-pane>

      <el-tab-pane label="提醒设置" name="reminders">
        <div v-loading="remindersLoading" class="card card--pad">
          <div class="reminder-list">
            <div v-for="item in reminders" :key="item.remindType" class="reminder-row">
              <div class="reminder-row__main">
                <h3>{{ item.label }}</h3>
                <p>{{ reminderDesc[item.remindType] ?? '站内消息提醒' }}</p>
              </div>
              <el-switch
                :model-value="item.enabled"
                :loading="savingReminder === item.remindType"
                @change="toggleReminder(item, $event)"
              />
            </div>
          </div>
          <el-alert
            v-if="!remindersLoading && !reminders.length"
            type="info"
            :closable="false"
            title="暂时没有可配置的提醒"
          />
        </div>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<style scoped>
.profile-summary__avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: inherit;
}

.field-tip {
  display: block;
  margin-top: 4px;
  font-size: 11px;
  color: var(--ink-3);
}

.privacy-list {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.privacy-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 10px 14px;
  border-radius: 10px;
  background: #fbf8f2;
}

.privacy-row strong {
  display: block;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--ink-2);
}

.privacy-row span {
  display: block;
  margin-top: 1px;
  font-size: 10.5px;
  color: var(--ink-3);
}

.favorites-wrap {
  min-height: 180px;
}

.feed-item__meta {
  display: flex;
  align-items: center;
  gap: 8px;
}

.feed-composer__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 12px;
}
</style>
