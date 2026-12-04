<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { ArrowLeft, Refresh } from '@element-plus/icons-vue';
import { getMessages, sendMessage } from '@/api/social';
import { errText } from '@/api/http';
import { useAuthStore } from '@/stores/auth';
import { formatMonthDayTime } from '@/lib/format';
import type { ChatMessageVO } from '@/types';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();

const sessionId = computed(() => Number(route.params.sessionId));
const peerName = computed(() =>
  typeof route.query.peerName === 'string' && route.query.peerName
    ? route.query.peerName
    : `会话 #${sessionId.value}`,
);

const messages = ref<ChatMessageVO[]>([]);
const loading = ref(true);
const sending = ref(false);
const loadingMore = ref(false);
const hasMore = ref(false);
const loadedOlder = ref(false);
const draft = ref('');
const scrollRef = ref<HTMLElement>();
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

async function loadLatest(silent = false) {
  if (!silent) loading.value = true;
  try {
    const data = await getMessages(sessionId.value, { size: 30 });
    messages.value = sortAsc(data.list ?? []);
    hasMore.value = Boolean(data.hasMore);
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
    scrollToBottom();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    sending.value = false;
  }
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
        <el-button text :icon="ArrowLeft" @click="router.push('/friends')">好友</el-button>
        <div class="chat-head__main">
          <h2>{{ peerName }}</h2>
          <p>私聊 · 会话 #{{ sessionId }} · 每 10 秒自动刷新</p>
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
          :class="{ 'is-mine': message.fromUserId === auth.user?.id }"
        >
          <span class="bubble-row__avatar avatar-initial">
            {{ (message.fromNickname || '同学').slice(0, 1) }}
          </span>
          <div class="bubble-group">
            <span class="bubble-meta">
              {{ message.fromNickname }} · {{ formatMonthDayTime(message.createdAt) }}
            </span>
            <div v-if="message.msgType === 'IMAGE'" class="bubble bubble--image">
              <img :src="message.content" alt="图片消息" />
            </div>
            <div v-else class="bubble">{{ message.content }}</div>
          </div>
        </div>
      </div>

      <div class="chat-composer">
        <textarea
          v-model="draft"
          rows="2"
          placeholder="说点什么…（Enter 发送，Shift + Enter 换行）"
          @keydown="onKeydown"
        />
        <el-button type="primary" :loading="sending" :disabled="!draft.trim()" @click="send">
          发送
        </el-button>
      </div>
    </div>
  </div>
</template>
