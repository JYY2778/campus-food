<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { ArrowLeft, Refresh } from '@element-plus/icons-vue';
import { getMessages, markSessionRead, recallMessage, sendMessage } from '@/api/social';
import { errText } from '@/api/http';
import { useAuthStore } from '@/stores/auth';
import { formatMonthDayTime } from '@/lib/format';
import type { ChatMessageVO, ChatSocketMessage } from '@/types';
import ImageUpload from '@/components/ImageUpload.vue';

type UiChatMessage = ChatMessageVO & {
  /** 已显示在界面上、但服务端还没返回确认的乐观消息 */
  pending?: boolean;
  /** 本地刚发出的消息：轮询结果暂时还没带上它时保留，避免被旧结果覆盖 */
  local?: boolean;
};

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

const messages = ref<UiChatMessage[]>([]);
const loading = ref(true);
const sending = ref(false);
const loadingMore = ref(false);
const hasMore = ref(false);
const loadedOlder = ref(false);
const draft = ref('');
const scrollRef = ref<HTMLElement>();
const brokenAvatars = ref<Record<string, boolean>>({});
let timer: number | undefined;
let latestRequest = 0;

function sortAsc<T extends { createdAt: string }>(list: T[]): T[] {
  return [...list].sort(
    (a, b) => new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime(),
  );
}

/**
 * 把服务端返回的最新一页和当前界面合并。
 *
 * <p>静默轮询可能在发送请求之前就已经发起，等它返回时页面里已经有刚发出的消息；
 * 直接用它替换列表会让刚发的消息"消失"，只能再刷新或等下一轮轮询。
 * 因此本轮本地发送、服务端列表里还没有的消息要保留下来。
 */
function mergeLatest(server: ChatMessageVO[], current: UiChatMessage[]): UiChatMessage[] {
  const serverIds = new Set(server.map((message) => message.msgId));
  const serverClientIds = new Set(
    server.map((message) => message.clientMsgId).filter((id): id is string => Boolean(id)),
  );
  const keepLocal = current.filter(
    (message) =>
      (message.local || message.pending) &&
      !serverIds.has(message.msgId) &&
      !(message.clientMsgId && serverClientIds.has(message.clientMsgId)),
  );
  return sortAsc([...server, ...keepLocal]);
}

/** 加载更早的消息时按 msgId 去重，避免和已加载的内容重复 */
function mergeOlder(older: ChatMessageVO[], current: UiChatMessage[]): UiChatMessage[] {
  const seen = new Set(current.map((message) => message.msgId));
  return sortAsc([...older.filter((message) => !seen.has(message.msgId)), ...current]);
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

function canRecall(message: UiChatMessage) {
  if (!isMine(message) || message.recalled || message.pending) return false;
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
  const requestId = ++latestRequest;
  const requestedSession = sessionId.value;
  try {
    const data = await getMessages(requestedSession, { size: 30 });
    // 会话已切换或被更新的请求取代时，丢弃这次结果
    if (requestId !== latestRequest || requestedSession !== sessionId.value) return;
    messages.value = mergeLatest(data.list ?? [], messages.value);
    hasMore.value = Boolean(data.hasMore);
    markReadSilently();
    if (!silent) scrollToBottom();
  } catch (err) {
    if (!silent && requestId === latestRequest) ElMessage.error(errText(err));
  } finally {
    if (!silent && requestId === latestRequest) loading.value = false;
  }
}

async function loadMore() {
  if (!messages.value.length || loadingMore.value) return;
  loadingMore.value = true;
  const requestedSession = sessionId.value;
  try {
    const data = await getMessages(requestedSession, {
      beforeMsgId: messages.value[0].msgId,
      size: 30,
    });
    if (requestedSession !== sessionId.value) return;
    messages.value = mergeOlder(data.list ?? [], messages.value);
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

/**
 * 发送消息：先把消息以 pending 状态放进列表，立即显示；接口成功后再用服务端返回的
 * 消息替换。失败时移除这条临时消息并把文字还给输入框，避免用户误以为已发送成功。
 */
async function submitMessage(msgType: 'TEXT' | 'IMAGE', content: string) {
  if (!content || sending.value) return;
  const targetSession = sessionId.value;
  const clientId = clientMsgId();
  const optimistic: UiChatMessage = {
    msgId: `local-${clientId}`,
    clientMsgId: clientId,
    sessionId: targetSession,
    fromUserId: auth.user?.id ?? 0,
    fromNickname: '我',
    fromAvatarUrl: null,
    msgType,
    content,
    recalled: false,
    createdAt: new Date().toISOString(),
    pending: true,
    local: true,
  };
  sending.value = true;
  messages.value = sortAsc([...messages.value, optimistic]);
  scrollToBottom();
  try {
    const message = await sendMessage(targetSession, {
      msgType,
      content,
      clientMsgId: clientId,
    });
    // 发送期间切换了会话，不能再把这条消息塞进新会话
    if (targetSession !== sessionId.value) return;
    const index = messages.value.findIndex((row) => row.clientMsgId === clientId);
    const confirmed: UiChatMessage = {
      ...optimistic,
      ...message,
      clientMsgId: message.clientMsgId ?? clientId,
      pending: false,
      local: true,
    };
    if (index >= 0) {
      const next = [...messages.value];
      next.splice(index, 1, confirmed);
      messages.value = sortAsc(next);
    } else if (!messages.value.some((row) => row.msgId === confirmed.msgId)) {
      messages.value = sortAsc([...messages.value, confirmed]);
    }
    markReadSilently();
    scrollToBottom();
  } catch (err) {
    if (targetSession !== sessionId.value) return;
    messages.value = messages.value.filter((row) => row.clientMsgId !== clientId);
    if (msgType === 'TEXT' && !draft.value) draft.value = content;
    ElMessage.error(errText(err));
  } finally {
    sending.value = false;
  }
}

async function send() {
  const content = draft.value.trim();
  if (!content || sending.value) return;
  // 先清空输入框，避免等待接口期间重复发送同一条消息
  draft.value = '';
  await submitMessage('TEXT', content);
}

async function sendImage(url: string) {
  if (!url || sending.value) return;
  await submitMessage('IMAGE', url);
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

function onSocketChatMessage(event: Event) {
  const detail = (event as CustomEvent<ChatSocketMessage>).detail;
  if (!detail || Number(detail.sessionId) !== sessionId.value) return;
  if (messages.value.some((row) => row.msgId === detail.msgId)) return;
  const incoming: UiChatMessage = {
    msgId: detail.msgId,
    clientMsgId: detail.clientMsgId ?? null,
    sessionId: detail.sessionId,
    fromUserId: detail.fromUserId,
    fromNickname: detail.fromNickname || '同学',
    fromAvatarUrl: detail.fromAvatarUrl ?? null,
    msgType: detail.msgType,
    content: detail.content,
    recalled: false,
    createdAt: detail.createdAt,
  };
  messages.value = sortAsc([...messages.value, incoming]);
  markReadSilently();
  scrollToBottom();
}

watch(sessionId, () => {
  loadedOlder.value = false;
  messages.value = [];
  hasMore.value = false;
  void loadLatest();
});

onMounted(() => {
  void loadLatest();
  window.addEventListener('campus:chat-message', onSocketChatMessage);
  timer = window.setInterval(() => {
    if (!loadedOlder.value && !sending.value && !loading.value) void loadLatest(true);
  }, 10000);
});

onBeforeUnmount(() => {
  if (timer) window.clearInterval(timer);
  window.removeEventListener('campus:chat-message', onSocketChatMessage);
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
          :class="{ 'is-mine': isMine(message), 'is-pending': message.pending }"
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
              <span v-if="message.pending" class="bubble-status">发送中…</span>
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
.bubble-row.is-pending .bubble {
  opacity: 0.72;
}

.bubble-status {
  margin-left: 4px;
  color: var(--ink-3);
}

.chat-composer__actions {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 4px;
  flex: none;
}
</style>
