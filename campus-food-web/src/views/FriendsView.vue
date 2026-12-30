<script setup lang="ts">
import FriendActivity from '@/components/FriendActivity.vue';
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { ChatDotRound, Lock, Plus } from '@element-plus/icons-vue';
import {
  blockUser,
  createSession,
  deleteFriend,
  getBlacklist,
  getFriendRequests,
  getFriends,
  getUnreadByPeer,
  handleFriendRequest,
  listSessions,
  sendFriendRequest,
  unblockUser,
} from '@/api/social';
import { errText } from '@/api/http';
import { useAuthStore } from '@/stores/auth';
import { formatDateTime, timeAgo } from '@/lib/format';
import type { BlacklistItemVO, ChatSessionVO, FriendRequestVo, FriendVo } from '@/types';
import PageHeader from '@/components/PageHeader.vue';

const auth = useAuthStore();
const router = useRouter();
const route = useRoute();

const initialTab = typeof route.query.tab === 'string' ? route.query.tab : 'friends';
const tabs = ['friends', 'groups', 'requests', 'blacklist', 'feed'];
const tab = ref(tabs.includes(initialTab) ? initialTab : 'friends');
const friends = ref<FriendVo[]>([]);
const requests = ref<FriendRequestVo[]>([]);
const blacklist = ref<BlacklistItemVO[]>([]);
const sessions = ref<ChatSessionVO[]>([]);
const groupSessions = computed(() => sessions.value.filter((item) => item.sessionType === 2));
const loading = ref(true);
const actionKey = ref<string | null>(null);

const addOpen = ref(false);
const addSending = ref(false);
const addForm = reactive({ toUserId: '', message: '' });
const groupOpen = ref(false);
const groupSaving = ref(false);
const groupForm = reactive({ title: '', memberIds: [] as number[] });

async function loadAll() {
  loading.value = true;
  try {
    const [friendList, requestList, blackList, sessionList] = await Promise.all([
      getFriends(),
      getFriendRequests(),
      getBlacklist(),
      listSessions(),
    ]);
    friends.value = friendList;
    requests.value = requestList;
    blacklist.value = blackList;
    sessions.value = sessionList;
    window.dispatchEvent(new Event('campus:friend-requests-changed'));
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    loading.value = false;
  }
  loadPeerUnread();
}

const peerUnread = ref<Record<number, number>>({});

function loadPeerUnread() {
  getUnreadByPeer()
    .then((rows) => {
      const map: Record<number, number> = {};
      for (const row of rows) {
        map[row.peerUserId] = (map[row.peerUserId] ?? 0) + row.unreadCount;
      }
      peerUnread.value = map;
    })
    .catch(() => {
      peerUnread.value = {};
    });
}

const unreadTotal = computed(() =>
  Object.values(peerUnread.value).reduce((sum, value) => sum + value, 0),
);

onMounted(() => void loadAll());

watch(
  () => route.query.tab,
  (value) => {
    if (typeof value === 'string' && tabs.includes(value)) tab.value = value;
  },
);

async function openChat(friend: FriendVo) {
  actionKey.value = `chat-${friend.id}`;
  try {
    const session = await createSession({ peerUserId: friend.id, sessionType: 1 });
    router.push({
      name: 'chat',
      params: { sessionId: session.sessionId },
      query: { peerName: friend.nickname, peerAvatar: friend.avatarUrl ?? '' },
    });
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    actionKey.value = null;
  }
}

async function removeFriend(friend: FriendVo) {
  try {
    await ElMessageBox.confirm(`删除好友「${friend.nickname}」后，聊天记录仍会保留。`, '删除好友', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }
  actionKey.value = `delete-${friend.id}`;
  try {
    await deleteFriend(friend.id);
    ElMessage.success('已删除好友');
    await loadAll();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    actionKey.value = null;
  }
}

async function blockFriend(friend: FriendVo) {
  try {
    await ElMessageBox.confirm(
      `拉黑「${friend.nickname}」后，双方好友关系会解除，可在黑名单里取消拉黑。`,
      '拉黑好友',
      { type: 'warning', confirmButtonText: '拉黑', cancelButtonText: '取消' },
    );
  } catch {
    return;
  }
  actionKey.value = `block-${friend.id}`;
  try {
    await blockUser(friend.id);
    ElMessage.success('已拉黑');
    await loadAll();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    actionKey.value = null;
  }
}

async function handleRequest(item: FriendRequestVo, status: 1 | 2) {
  actionKey.value = `request-${item.id}`;
  try {
    await handleFriendRequest({ id: item.id, status });
    ElMessage.success(status === 1 ? '已同意好友申请' : '已拒绝好友申请');
    await loadAll();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    actionKey.value = null;
  }
}

async function unblock(item: BlacklistItemVO) {
  actionKey.value = `unblock-${item.userId}`;
  try {
    await unblockUser(item.userId);
    ElMessage.success('已取消拉黑');
    await loadAll();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    actionKey.value = null;
  }
}

function openGroupDialog() {
  groupForm.title = '';
  groupForm.memberIds = [];
  groupOpen.value = true;
}

async function submitGroup() {
  const title = groupForm.title.trim();
  if (!title) {
    ElMessage.warning('请填写群名称');
    return;
  }
  if (!groupForm.memberIds.length) {
    ElMessage.warning('至少选择一位好友');
    return;
  }
  groupSaving.value = true;
  try {
    const session = await createSession({
      sessionType: 2,
      title,
      memberIds: groupForm.memberIds,
    });
    groupOpen.value = false;
    ElMessage.success(`群聊「${title}」已创建`);
    await loadAll();
    router.push({
      name: 'chat',
      params: { sessionId: session.sessionId },
      query: {
        groupName: title,
        memberCount: String(session.memberCount ?? groupForm.memberIds.length + 1),
        sessionType: '2',
      },
    });
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    groupSaving.value = false;
  }
}

function openGroupSession(session: ChatSessionVO) {
  router.push({
    name: 'chat',
    params: { sessionId: session.sessionId },
    query: {
      groupName: session.title ?? `群聊 #${session.sessionId}`,
      memberCount: String(session.memberCount ?? 0),
      sessionType: '2',
    },
  });
}

function openAddDialog() {
  addForm.toUserId = '';
  addForm.message = '';
  addOpen.value = true;
}

async function submitAdd() {
  const toUserId = Number(addForm.toUserId);
  if (!Number.isInteger(toUserId) || toUserId <= 0) {
    ElMessage.warning('请输入正确的用户 ID');
    return;
  }
  if (toUserId === auth.user?.id) {
    ElMessage.warning('不能加自己为好友');
    return;
  }
  addSending.value = true;
  try {
    await sendFriendRequest({
      toUserId,
      message: addForm.message.trim() || undefined,
    });
    ElMessage.success('好友申请已发送');
    addOpen.value = false;
    await loadAll();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    addSending.value = false;
  }
}
</script>

<template>
  <div class="page">
    <PageHeader
      eyebrow="SOCIAL"
      title="好友与聊天"
      description="加同学为好友，聊聊哪家好吃；拉黑后双方好友关系会解除。"
    >
      <template #actions>
        <el-button :icon="ChatDotRound" @click="openGroupDialog">发起群聊</el-button>
        <el-button type="primary" :icon="Plus" @click="openAddDialog">添加好友</el-button>
      </template>
    </PageHeader>

    <el-alert
      v-if="requests.length && tab !== 'requests'"
      class="friend-request-tip"
      type="warning"
      show-icon
      :closable="false"
      :title="`你有 ${requests.length} 条新的好友申请等待处理`"
      style="margin-bottom: 14px"
    >
      <el-button link type="primary" @click="tab = 'requests'">去处理</el-button>
    </el-alert>

    <el-tabs v-model="tab" class="page-tabs">
      <el-tab-pane :label="`好友 ${friends.length}${unreadTotal ? ' · ' + unreadTotal + ' 条未读' : ''}`" name="friends">
        <div v-loading="loading" class="card person-list">
          <el-empty
            v-if="!loading && !friends.length"
            description="还没有好友，输入对方的用户 ID 发个申请吧"
          >
            <el-button type="primary" @click="openAddDialog">添加好友</el-button>
          </el-empty>

          <div v-for="friend in friends" :key="friend.id" class="person-row">
            <el-badge
              :value="peerUnread[friend.id] || 0"
              :hidden="!peerUnread[friend.id]"
              :max="99"
              class="person-row__badge"
            >
              <el-avatar :size="44" :src="friend.avatarUrl || undefined" class="person-row__avatar">
                {{ friend.nickname.slice(0, 1) }}
              </el-avatar>
            </el-badge>
            <div class="person-row__body">
              <h3><router-link :to="'/people/' + friend.id">{{ friend.nickname }}</router-link></h3>
              <p>用户 ID {{ friend.id }}</p>
            </div>
            <div class="person-row__actions">
              <el-button
                type="primary"
                size="small"
                :icon="ChatDotRound"
                :loading="actionKey === `chat-${friend.id}`"
                @click="openChat(friend)"
              >
                聊天
              </el-button>
              <el-button
                size="small"
                :loading="actionKey === `delete-${friend.id}`"
                @click="removeFriend(friend)"
              >
                删除
              </el-button>
              <el-button
                size="small"
                type="danger"
                plain
                :icon="Lock"
                :loading="actionKey === `block-${friend.id}`"
                @click="blockFriend(friend)"
              >
                拉黑
              </el-button>
            </div>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane :label="`群聊 ${groupSessions.length}`" name="groups">
        <div v-loading="loading" class="card person-list">
          <el-empty
            v-if="!loading && !groupSessions.length"
            description="还没有群聊，选几位好友一起约饭吧"
          >
            <el-button type="primary" :icon="ChatDotRound" @click="openGroupDialog">发起群聊</el-button>
          </el-empty>

          <div v-for="session in groupSessions" :key="session.sessionId" class="person-row">
            <el-avatar :size="44" class="person-row__avatar">
              {{ (session.title || '群').slice(0, 1) }}
            </el-avatar>
            <div class="person-row__body">
              <h3>{{ session.title || `群聊 #${session.sessionId}` }}</h3>
              <p>{{ session.memberCount ?? 0 }} 人 · {{ session.lastMsgPreview || '暂无消息' }}</p>
              <span class="person-row__time">
                {{ session.lastMsgAt ? timeAgo(session.lastMsgAt) : `创建于 ${formatDateTime(session.createdAt)}` }}
              </span>
            </div>
            <div class="person-row__actions">
              <el-button
                type="primary"
                size="small"
                :icon="ChatDotRound"
                @click="openGroupSession(session)"
              >
                进入聊天
              </el-button>
            </div>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane :label="`好友申请 ${requests.length}`" name="requests">
        <div v-loading="loading" class="card person-list">
          <el-empty
            v-if="!loading && !requests.length"
            description="暂时没有待处理的好友申请"
          />

          <div v-for="item in requests" :key="item.id" class="person-row">
            <el-avatar :size="44" class="person-row__avatar">
              {{ (item.fromNickname || '同学').slice(0, 1) }}
            </el-avatar>
            <div class="person-row__body">
              <h3>{{ item.fromNickname || `用户 ${item.fromUserId}` }}</h3>
              <p>{{ item.message || '请求添加你为好友' }}</p>
              <span class="person-row__time">{{ timeAgo(item.createdAt) }}</span>
            </div>
            <div class="person-row__actions">
              <el-button
                type="primary"
                size="small"
                :loading="actionKey === `request-${item.id}`"
                @click="handleRequest(item, 1)"
              >
                同意
              </el-button>
              <el-button
                size="small"
                :disabled="actionKey === `request-${item.id}`"
                @click="handleRequest(item, 2)"
              >
                拒绝
              </el-button>
            </div>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane :label="`黑名单 ${blacklist.length}`" name="blacklist">
        <div v-loading="loading" class="card person-list">
          <el-empty v-if="!loading && !blacklist.length" description="黑名单是空的，大家都还挺友好" />

          <div v-for="item in blacklist" :key="item.userId" class="person-row">
            <el-avatar :size="44" :src="item.avatarUrl || undefined" class="person-row__avatar">
              {{ item.nickname.slice(0, 1) }}
            </el-avatar>
            <div class="person-row__body">
              <h3>{{ item.nickname }}</h3>
              <p>拉黑于 {{ formatDateTime(item.blockedAt) }} · ID {{ item.userId }}</p>
            </div>
            <div class="person-row__actions">
              <el-button
                size="small"
                :loading="actionKey === `unblock-${item.userId}`"
                @click="unblock(item)"
              >
                取消拉黑
              </el-button>
            </div>
          </div>
        </div>
      </el-tab-pane>
      <el-tab-pane label="好友动态" name="feed" lazy><FriendActivity /></el-tab-pane>
    </el-tabs>

    <el-dialog v-model="addOpen" title="添加好友" width="430px">
      <el-form label-position="top" @submit.prevent="submitAdd">
        <el-form-item label="对方用户 ID" required>
          <el-input v-model="addForm.toUserId" placeholder="例如 2" inputmode="numeric" />
        </el-form-item>
        <el-form-item label="验证消息">
          <el-input
            v-model="addForm.message"
            type="textarea"
            :rows="2"
            maxlength="60"
            show-word-limit
            placeholder="交个朋友，一起吃饭"
          />
        </el-form-item>
      </el-form>
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="目前没有「按昵称搜索用户」的接口"
        description="可以先在美食评价、拼单成员里看到对方的用户 ID，再到这里添加。"
      />
      <template #footer>
        <el-button @click="addOpen = false">取消</el-button>
        <el-button type="primary" :loading="addSending" @click="submitAdd">发送申请</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="groupOpen" title="发起群聊" width="460px">
      <el-form label-position="top" @submit.prevent="submitGroup">
        <el-form-item label="群名称" required>
          <el-input
            v-model="groupForm.title"
            maxlength="128"
            show-word-limit
            placeholder="例如：一食堂约饭群"
          />
        </el-form-item>
        <el-form-item label="选择好友" required>
          <el-select
            v-model="groupForm.memberIds"
            multiple
            filterable
            placeholder="至少选择一位好友"
            style="width: 100%"
          >
            <el-option
              v-for="friend in friends"
              :key="friend.id"
              :label="friend.nickname"
              :value="friend.id"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <el-alert
        v-if="!friends.length"
        type="info"
        :closable="false"
        show-icon
        title="还没有好友，先添加好友后再建群"
      />
      <template #footer>
        <el-button @click="groupOpen = false">取消</el-button>
        <el-button
          type="primary"
          :loading="groupSaving"
          :disabled="!groupForm.title.trim() || !groupForm.memberIds.length"
          @click="submitGroup"
        >
          创建群聊
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>
