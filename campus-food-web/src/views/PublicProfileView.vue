<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { ChatDotRound, Connection, EditPen, Refresh, UserFilled } from '@element-plus/icons-vue';
import { publicFeeds, publicProfile } from '@/api/community';
import { errText } from '@/api/http';
import { getFriends, createSession, sendFriendRequest } from '@/api/social';
import { getProfile } from '@/api/user';
import { useAsyncData } from '@/lib/useAsyncData';
import { useAuthStore } from '@/stores/auth';
import { formatDate, formatDateTime, splitTags, timeAgo } from '@/lib/format';
import type { UserProfileVO } from '@/types';
import PageHeader from '@/components/PageHeader.vue';
import StatusTag from '@/components/StatusTag.vue';
import CoverImage from '@/components/CoverImage.vue';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();

const id = computed(() => Number(route.params.id));
const { data, loading, error, reload } = useAsyncData(() => publicProfile(id.value), [id]);

const isSelf = computed(() => Boolean(data.value && auth.user?.id === data.value.id));
const initial = computed(() => (data.value?.nickname ?? '同学').slice(0, 1));
const schoolLine = computed(() =>
  [data.value?.school, data.value?.major].filter(Boolean).join(' · '),
);
const tasteTags = computed(() => splitTags(data.value?.tasteTags));
const dislikeTags = computed(() => splitTags(data.value?.dislikeIngredients));
const feedClosed = computed(() => !isSelf.value && data.value?.privacyFeed === 0);

/* ------------------------------ 好友关系 ------------------------------ */

const friendIds = ref<Set<number>>(new Set());
const requestSent = ref(false);
const sendingRequest = ref(false);
const openingChat = ref(false);
const myProfile = ref<UserProfileVO>();

const isFriend = computed(() => friendIds.value.has(id.value));
const commonTastes = computed(() => {
  const mine = new Set(splitTags(myProfile.value?.tasteTags));
  return tasteTags.value.filter((tag) => mine.has(tag));
});

async function loadRelation() {
  try {
    const friends = await getFriends();
    friendIds.value = new Set(friends.map((friend) => friend.id));
  } catch {
    friendIds.value = new Set();
  }
  if (!isSelf.value) {
    try {
      myProfile.value = await getProfile();
    } catch {
      myProfile.value = undefined;
    }
  }
}

async function addFriend() {
  if (!data.value) return;
  let message = '';
  try {
    const result = await ElMessageBox.prompt('给对方捎句话，通过率更高哦（选填）', `加「${data.value.nickname}」为好友`, {
      confirmButtonText: '发送申请',
      cancelButtonText: '取消',
      inputPlaceholder: '比如：看你也爱吃辣，一起拼个黄焖鸡？',
      inputValue: '',
      inputValidator: (value: string) => value.length <= 100 || '留言最多 100 字',
    });
    message = (result.value ?? '').trim();
  } catch {
    return;
  }
  sendingRequest.value = true;
  try {
    await sendFriendRequest({ toUserId: id.value, message: message || undefined });
    requestSent.value = true;
    ElMessage.success('好友申请已发送，等对方通过吧');
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    sendingRequest.value = false;
  }
}

async function openChat() {
  if (!data.value) return;
  openingChat.value = true;
  try {
    const session = await createSession({ peerUserId: id.value, sessionType: 1 });
    router.push({
      name: 'chat',
      params: { sessionId: session.sessionId },
      query: { peerName: data.value.nickname, peerAvatar: data.value.avatarUrl ?? '' },
    });
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    openingChat.value = false;
  }
}

/* ------------------------------ TA 的动态 ------------------------------ */

const feedPage = ref(1);
const feedSize = 5;
const {
  data: feeds,
  loading: feedsLoading,
  error: feedsError,
  reload: reloadFeeds,
} = useAsyncData(() => publicFeeds(id.value, feedPage.value, feedSize), [id, feedPage]);

watch(id, () => {
  feedPage.value = 1;
  requestSent.value = false;
  void loadRelation();
});

function refreshAll() {
  void reload();
  void reloadFeeds();
  void loadRelation();
}

loadRelation();
</script>

<template>
  <div class="page">
    <PageHeader
      eyebrow="PEOPLE"
      title="同学资料"
      description="看看这位同学的口味和动态，合拍就加个好友约饭吧。"
    >
      <template #actions>
        <el-button :icon="Refresh" @click="refreshAll">刷新</el-button>
      </template>
    </PageHeader>

    <section class="card card--pad" v-loading="loading">
      <el-empty v-if="error" :description="errText(error)">
        <el-button type="primary" @click="reload">重新加载</el-button>
      </el-empty>

      <template v-if="data">
        <div class="people-hero">
          <el-avatar :size="84" :src="data.avatarUrl || undefined" class="people-hero__avatar">
            {{ initial }}
          </el-avatar>
          <div class="people-hero__main">
            <div class="people-hero__name">
              <h2>{{ data.nickname }}</h2>
              <el-tag v-if="data.gender === 1" type="primary" effect="plain" round size="small">男生</el-tag>
              <el-tag v-else-if="data.gender === 2" type="danger" effect="plain" round size="small">女生</el-tag>
              <el-tag v-if="isFriend" type="success" effect="light" round size="small">已是好友</el-tag>
              <el-tag v-if="isSelf" type="info" effect="plain" round size="small">这是我自己</el-tag>
            </div>
            <p class="people-hero__school">{{ schoolLine || '这位同学还没填写学校和专业' }}</p>
            <p class="people-hero__meta">
              <span>ID {{ data.id }}</span>
              <span v-if="data.createdAt">{{ formatDate(data.createdAt) }} 加入校园食光</span>
            </p>
            <p class="people-hero__bio">{{ data.bio || '这位同学还没有填写简介。' }}</p>
          </div>
          <div class="people-hero__actions">
            <el-button
              v-if="isSelf"
              type="primary"
              :icon="EditPen"
              @click="router.push({ name: 'me', query: { tab: 'profile' } })"
            >
              编辑我的资料
            </el-button>
            <el-button
              v-else-if="isFriend"
              type="primary"
              :icon="ChatDotRound"
              :loading="openingChat"
              @click="openChat"
            >
              发消息
            </el-button>
            <el-button
              v-else
              type="primary"
              :icon="requestSent ? UserFilled : Connection"
              :loading="sendingRequest"
              :disabled="requestSent"
              @click="addFriend"
            >
              {{ requestSent ? '申请已发送' : '加为好友' }}
            </el-button>
          </div>
        </div>

        <div class="people-tastes">
          <div class="people-tastes__block">
            <div class="people-tastes__head">
              <h3>口味偏好</h3>
              <span v-if="commonTastes.length" class="people-tastes__match">
                你们都喜欢：{{ commonTastes.join('、') }}
              </span>
            </div>
            <div v-if="tasteTags.length" class="people-tastes__tags">
              <el-tag
                v-for="tag in tasteTags"
                :key="tag"
                :type="commonTastes.includes(tag) ? 'warning' : 'info'"
                :effect="commonTastes.includes(tag) ? 'light' : 'plain'"
                round
              >
                {{ tag }}
              </el-tag>
            </div>
            <p v-else class="people-tastes__empty">还没填口味标签，去个人中心补充后会参与推荐打分。</p>
          </div>
          <div class="people-tastes__block">
            <div class="people-tastes__head"><h3>忌口 / 不吃的食材</h3></div>
            <div v-if="dislikeTags.length" class="people-tastes__tags">
              <el-tag v-for="tag in dislikeTags" :key="tag" type="danger" effect="plain" round>
                {{ tag }}
              </el-tag>
            </div>
            <p v-else class="people-tastes__empty">没有忌口，什么都吃，约饭友好型同学。</p>
          </div>
        </div>
      </template>
    </section>

    <section v-if="data" class="card card--pad people-feeds" v-loading="feedsLoading">
      <div class="people-feeds__head">
        <h3>{{ isSelf ? '我的动态' : 'TA 的动态' }}</h3>
        <span v-if="!feedClosed" class="people-feeds__count">共 {{ feeds?.total ?? 0 }} 条</span>
        <span class="spacer" />
        <el-button
          v-if="isSelf"
          text
          type="primary"
          size="small"
          @click="router.push({ name: 'me', query: { tab: 'feeds' } })"
        >
          去发布动态
        </el-button>
      </div>

      <el-empty
        v-if="feedClosed"
        description="这位同学没有公开动态，加好友后可以在好友动态里看到 TA 的分享"
      />
      <el-empty v-else-if="feedsError" :description="errText(feedsError)">
        <el-button type="primary" @click="reloadFeeds">重新加载</el-button>
      </el-empty>
      <el-empty
        v-else-if="!feedsLoading && !(feeds?.list.length)"
        :description="isSelf ? '你还没发过动态，分享今天吃到的美食吧' : '这位同学还没发过动态'"
      />

      <div v-else class="feed-list">
        <article v-for="feed in feeds?.list ?? []" :key="feed.feedId" class="feed-item">
          <div class="feed-item__head">
            <div class="people-feeds__meta">
              <StatusTag v-if="isSelf" kind="privacy" :value="feed.privacy" />
              <span class="feed-item__time">{{ timeAgo(feed.createdAt) }}</span>
            </div>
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
        v-if="!feedClosed && (feeds?.total ?? 0) > feedSize"
        v-model:current-page="feedPage"
        background
        layout="prev, pager, next, total"
        :total="feeds?.total ?? 0"
        :page-size="feedSize"
      />
    </section>
  </div>
</template>

<style scoped>
.people-hero {
  display: flex;
  align-items: flex-start;
  gap: 20px;
}

.people-hero__avatar {
  flex: none;
  background: linear-gradient(140deg, #ffe9db, #ffd0b4);
  color: var(--brand-600);
  font-size: 32px;
  font-weight: 750;
}

.people-hero__main {
  flex: 1;
  min-width: 0;
}

.people-hero__name {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.people-hero__name h2 {
  font-size: 22px;
  font-weight: 800;
}

.people-hero__school {
  margin-top: 5px;
  font-size: 13px;
  color: var(--ink-2);
}

.people-hero__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 4px;
  font-size: 11.5px;
  color: var(--ink-3);
}

.people-hero__bio {
  margin-top: 10px;
  font-size: 13.5px;
  line-height: 1.8;
  color: var(--ink-2);
  white-space: pre-wrap;
  word-break: break-word;
}

.people-hero__actions {
  flex: none;
}

.people-tastes {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  margin-top: 22px;
  padding-top: 20px;
  border-top: 1px dashed var(--line);
}

.people-tastes__block {
  padding: 14px 16px;
  border-radius: var(--radius-md);
  background: #fbf8f2;
}

.people-tastes__head {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 8px;
}

.people-tastes__head h3 {
  font-size: 13px;
  font-weight: 700;
  color: var(--ink-2);
}

.people-tastes__match {
  font-size: 11px;
  color: var(--gold);
}

.people-tastes__tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 10px;
}

.people-tastes__empty {
  margin-top: 8px;
  font-size: 12px;
  color: var(--ink-3);
}

.people-feeds {
  margin-top: 18px;
}

.people-feeds__head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
}

.people-feeds__head h3 {
  font-size: 15px;
  font-weight: 750;
}

.people-feeds__count {
  font-size: 11.5px;
  color: var(--ink-3);
}

.people-feeds__head .spacer {
  flex: 1;
}

.people-feeds__meta {
  display: flex;
  align-items: center;
  gap: 8px;
}

.people-feeds .el-pagination {
  margin-top: 16px;
  justify-content: center;
}

@media (max-width: 720px) {
  .people-hero {
    flex-wrap: wrap;
  }

  .people-hero__actions {
    width: 100%;
  }

  .people-tastes {
    grid-template-columns: 1fr;
  }
}
</style>
