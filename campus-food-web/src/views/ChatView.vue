<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { ArrowLeft, Refresh } from '@element-plus/icons-vue';
import { getMessages, markSessionRead, recallMessage, sendMessage } from '@/api/social';
import { errText } from '@/api/http';
import { useAuthStore } from '@/stores/auth';
import { formatMonthDayTime } from '@/lib/format';
import type { ChatMessageVO } from '@/types';
import ImageUpload from '@/components/ImageUpload.vue';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();

const sessionId = computed(() => Number(route.params.sessionId));
const isGroup = computed(() => String(route.query.sessionType ?? '1') === '2');
const memberCount = computed(() => {
  const n = Number(route.query.memberCount);
  return Number.isFinite(n) && n > 0 ? n : 0;
});
const chatTitle = computed(() => {
  if (isGroup.value) {
    return typeof route.query.groupName === 'string' && route.query.groupName
      ? route.query.groupName
      : `群聊 #${sessionId.value}`;
  }
  return typeof route.query.peerName === 'string' && route.query.peerName
    ? route.query.peerName
    : `会话 #${sessionId.value}`;
});
const emojiOpen = ref(false);
const emojis = ['😀', '😄', '😂', '😍', '🤤', '😋', '👍', '🎉', '🍜', '🍔', '🍕', '❤️', '👀', '🙏', '😭', '🤝'];

const messages = ref<ChatMessageVO[]>([]);
const loading = ref(true);
const sending = ref(false);
const loadingMore = ref(false);
const hasMore = ref(false);
const loadedOlder = ref(false);
const draft = ref('');
const scrollRef = ref<HTMLElement>();
const brokenAvatars = ref<Record<string, boolean>>({});
let timer: number | undefined;

function sortAsc(list: ChatMessageVO[]): ChatMessageVO[] {
  return [...list].sort(
    (a, b) => new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime(),
  );
}

function scrollToBottom() {
  void nextTick(() => {
    const el = scrollRef.value;
    if (el) el.scrollTop = el.scrollHeight;
  });
}

/** 会话可见即视为已读；成功后通知侧栏刷新未读角标 */
function markReadSilently() {
  markSessionRead(sessionId.value)
    .then(() => window.dispatchEvent(new CustomEvent('campus:chat-read')))
    .catch(() => {
      /* 已读上报失败不影响聊天 */
    });
}

function isMine(message: ChatMessageVO) {
  return message.fromUserId === auth.user?.id;
}

function avatarOf(message: ChatMessageVO) {
  return isMine(message) ? auth.user?.avatarUrl ?? null : message.fromAvatarUrl ?? null;
}

function initialOf(message: ChatMessageVO) {
  const name = isMine(message) ? auth.user?.nickname ?? '我' : message.fromNickname || '同学';
  return name.slice(0, 1);
}

const RECALL_WINDOW_MS = 2 * 60 * 1000;

function canRecall(message: ChatMessageVO) {
  if (!isMine(message) || message.recalled) return false;
  return Date.now() - new Date(message.createdAt).getTime() < RECALL_WINDOW_MS;
}

async function recall(message: ChatMessageVO) {
  try {
    await recallMessage(sessionId.value, message.msgId);
    const index = messages.value.findIndex((row) => row.msgId === message.msgId);
    if (index >= 0) {
      messages.value.splice(index, 1, { ...messages.value[index], recalled: true, content: '' });
    }
    ElMessage.success('已撤回');
  } catch (err) {
    ElMessage.error(errText(err));
  }
}

async function loadLatest(silent = false) {
  if (!silent) loading.value = true;
  try {
    const data = await getMessages(sessionId.value, { size: 30 });
    messages.value = sortAsc(data.list ?? []);
    hasMore.value = Boolean(data.hasMore);
    markReadSilently();
    if (!silent) scrollToBottom();
  } catch (err) {
    if (!silent) ElMessage.error(errText(err));
  } finally {
    if (!silent) loading.value = false;
  }
}

async function loadMore() {
  if (!messages.value.length || loadingMore.value) return;
  loadingMore.value = true;
  try {
    const data = await getMessages(sessionId.value, {
      beforeMsgId: messages.value[0].msgId,
      size: 30,
    });
    messages.value = sortAsc([...(data.list ?? []), ...messages.value]);
    hasMore.value = Boolean(data.hasMore);
    loadedOlder.value = true;
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    loadingMore.value = false;
  }
}

function clientMsgId() {
  if (typeof crypto !== 'undefined' && 'randomUUID' in crypto) return crypto.randomUUID();
  return `${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

async function send() {
  const content = draft.value.trim();
  if (!content || sending.value) return;
  sending.value = true;
  try {
    const message = await sendMessage(sessionId.value, {
      msgType: 'TEXT',
      content,
      clientMsgId: clientMsgId(),
    });
    messages.value = [...messages.value, message];
    draft.value = '';
    markReadSilently();
    scrollToBottom();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    sending.value = false;
  }
}

async function sendImage(url: string) {
  if (!url || sending.value) return;
  sending.value = true;
  try {
    const message = await sendMessage(sessionId.value, {
      msgType: 'IMAGE',
      content: url,
      clientMsgId: clientMsgId(),
    });
    messages.value = [...messages.value, message];
    markReadSilently();
    scrollToBottom();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    sending.value = false;
  }
}

function appendEmoji(emoji: string) {
  draft.value += emoji;
}

function goBack() {
  router.push({ path: '/friends', query: { tab: isGroup.value ? 'groups' : 'friends' } });
}

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Enter' && !event.shiftKey) {
    event.preventDefault();
    void send();
  }
}

watch(sessionId, () => {
  loadedOlder.value = false;
  messages.value = [];
  hasMore.value = false;
  void loadLatest();
});

onMounted(() => {
  void loadLatest();
  timer = window.setInterval(() => {
    if (!loadedOlder.value && !sending.value) void loadLatest(true);
  }, 10000);
});

onBeforeUnmount(() => {
  if (timer) window.clearInterval(timer);
});
</script>

<template>
  <div class="page chat-page">
    <div class="chat-shell card">
      <header class="chat-head">
        <el-button text :icon="ArrowLeft" @click="goBack">好友</el-button>
        <div class="chat-head__main">
          <h2>{{ chatTitle }}</h2>
          <p>
            {{ isGroup ? '群聊' : '私聊' }} ·
            <span v-if="isGroup && memberCount">{{ memberCount }} 人 · </span>
            会话 #{{ sessionId }} · 每 10 秒自动刷新
          </p>
        </div>
        <el-button text :icon="Refresh" :loading="loading" @click="loadLatest()">刷新</el-button>
      </header>

      <div ref="scrollRef" v-loading="loading" class="chat-scroll">
        <div v-if="hasMore" class="chat-more">
          <el-button text type="primary" :loading="loadingMore" @click="loadMore">
            加载更早的消息
          </el-button>
        </div>

        <el-empty
          v-if="!loading && !messages.length"
          description="还没有消息，打个招呼吧"
          :image-size="90"
        />

        <div
          v-for="message in messages"
          :key="message.msgId"
          class="bubble-row"
          :class="{ 'is-mine': isMine(message) }"
        >
          <img
            v-if="avatarOf(message) && !brokenAvatars[message.msgId]"
            class="bubble-row__avatar avatar-photo"
            :src="avatarOf(message) ?? undefined"
            alt=""
            @error="brokenAvatars[message.msgId] = true"
          />
          <span v-else class="bubble-row__avatar avatar-initial">{{ initialOf(message) }}</span>
          <div class="bubble-group">
            <span class="bubble-meta">
              {{ message.fromNickname }} · {{ formatMonthDayTime(message.createdAt) }}
            </span>
            <div v-if="message.recalled" class="bubble bubble--recalled">
              {{ isMine(message) ? '你' : message.fromNickname }} 撤回了一条消息
            </div>
            <div v-else-if="message.msgType === 'IMAGE'" class="bubble bubble--image">
              <el-image
                :src="message.content"
                :preview-src-list="[message.content]"
                preview-teleported
                fit="cover"
                class="bubble-image"
                alt="图片消息"
              />
            </div>
            <div v-else class="bubble">{{ message.content }}</div>
            <button v-if="canRecall(message)" type="button" class="bubble-recall" @click="recall(message)">
              撤回
            </button>
          </div>
        </div>
      </div>

      <div v-if="emojiOpen" class="emoji-panel">
        <button
          v-for="emoji in emojis"
          :key="emoji"
          type="button"
          class="emoji-btn"
          @click="appendEmoji(emoji)"
        >
          {{ emoji }}
        </button>
      </div>

      <div class="chat-composer">
        <el-button text class="emoji-toggle" @click="emojiOpen = !emojiOpen">表情</el-button>
        <textarea
          v-model="draft"
          rows="2"
          placeholder="说点什么…（Enter 发送，Shift + Enter 换行）"
          @keydown="onKeydown"
        />
        <div class="chat-composer__actions">
          <ImageUpload biz-type="CHAT" @uploaded="sendImage" />
          <el-button type="primary" :loading="sending" :disabled="!draft.trim()" @click="send">
            发送
          </el-button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.chat-composer__actions {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 4px;
  flex: none;
}
</style>
