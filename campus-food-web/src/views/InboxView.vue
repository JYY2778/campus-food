<script setup lang="ts">
import { onMounted, ref, watch } from 'vue';
import { ElMessage } from 'element-plus';
import PageHeader from '@/components/PageHeader.vue';
import {
  getInboxUnreadCount,
  listInbox,
  markAllInboxRead,
  markInboxRead,
} from '@/api/user';
import { errText } from '@/api/http';
import { formatDateTime } from '@/lib/format';
import type { InboxMessageVO } from '@/types';

const typeLabels: Record<string, string> = {
  SYSTEM: '系统',
  CAMPAIGN: '优惠活动',
  FRIEND: '好友动态',
  ORDER: '订单状态',
};

const filter = ref<'all' | 'unread'>('all');
const msgType = ref('');
const list = ref<InboxMessageVO[]>([]);
const total = ref(0);
const page = ref(1);
const size = 8;
const unreadCount = ref(0);
const loading = ref(false);

async function load() {
  loading.value = true;
  try {
    const data = await listInbox({
      msgType: msgType.value || undefined,
      unreadOnly: filter.value === 'unread',
      page: page.value,
      size,
    });
    list.value = data.list ?? [];
    total.value = data.total ?? 0;
    unreadCount.value = await getInboxUnreadCount();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    loading.value = false;
  }
}

async function readOne(item: InboxMessageVO) {
  if (item.isRead) return;
  try {
    await markInboxRead(item.id);
    item.isRead = 1;
    unreadCount.value = Math.max(0, unreadCount.value - 1);
    if (filter.value === 'unread') {
      list.value = list.value.filter((row) => row.id !== item.id);
      total.value = Math.max(0, total.value - 1);
    }
    window.dispatchEvent(new Event('campus:inbox-read'));
  } catch (err) {
    ElMessage.error(errText(err));
  }
}

async function readAll() {
  if (!unreadCount.value) return;
  try {
    await markAllInboxRead();
    list.value.forEach((item) => {
      item.isRead = 1;
    });
    unreadCount.value = 0;
    if (filter.value === 'unread') {
      list.value = [];
      total.value = 0;
    }
    window.dispatchEvent(new Event('campus:inbox-read'));
    ElMessage.success('已全部标为已读');
  } catch (err) {
    ElMessage.error(errText(err));
  }
}

function changePage(next: number) {
  page.value = next;
  void load();
}

watch([filter, msgType], () => {
  page.value = 1;
  void load();
});

onMounted(() => void load());
</script>

<template>
  <div class="page">
    <PageHeader
      eyebrow="INBOX"
      title="消息中心"
      description="订单状态、店铺优惠和好友动态提醒都在这里；可在个人中心关闭某一类提醒。"
    />

    <div class="card card--pad">
      <div class="inbox-toolbar">
        <div class="inbox-toolbar__filters">
          <el-radio-group v-model="filter">
            <el-radio-button value="all">全部</el-radio-button>
            <el-radio-button value="unread">
              未读{{ unreadCount ? ` (${unreadCount})` : '' }}
            </el-radio-button>
          </el-radio-group>
          <el-select v-model="msgType" placeholder="全部类型" style="width: 150px">
            <el-option label="全部类型" value="" />
            <el-option label="订单状态" value="ORDER" />
            <el-option label="优惠活动" value="CAMPAIGN" />
            <el-option label="好友动态" value="FRIEND" />
            <el-option label="系统消息" value="SYSTEM" />
          </el-select>
        </div>
        <el-button :disabled="!unreadCount" @click="readAll">全部标为已读</el-button>
      </div>

      <div v-loading="loading" class="inbox-list">
        <el-empty
          v-if="!loading && !list.length"
          :description="filter === 'unread' ? '没有未读消息' : '暂时没有消息'"
        />

        <div
          v-for="item in list"
          :key="item.id"
          class="inbox-item"
          :class="{ 'is-unread': item.isRead === 0 }"
        >
          <div class="inbox-item__main">
            <div class="inbox-item__title">
              <el-tag size="small" effect="plain" round>
                {{ typeLabels[item.msgType] ?? item.msgType }}
              </el-tag>
              <span>{{ item.title }}</span>
            </div>
            <p class="inbox-item__content">{{ item.content }}</p>
            <div class="inbox-item__meta">{{ formatDateTime(item.createdAt) }}</div>
          </div>
          <div class="inbox-item__actions">
            <el-button
              v-if="item.isRead === 0"
              size="small"
              text
              type="primary"
              @click="readOne(item)"
            >
              标为已读
            </el-button>
          </div>
        </div>
      </div>

      <div v-if="total > size" class="inbox-pagination">
        <el-pagination
          layout="prev, pager, next"
          :total="total"
          :page-size="size"
          :current-page="page"
          @current-change="changePage"
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.inbox-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 14px;
}

.inbox-toolbar__filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.inbox-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 120px;
}

.inbox-item {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 16px;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: #fff;
}

.inbox-item.is-unread {
  border-color: #efd6bb;
  background: #fff8ef;
}

.inbox-item__main {
  min-width: 0;
}

.inbox-item__title {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 700;
}

.inbox-item__content {
  margin-top: 6px;
  color: var(--ink-2);
  font-size: 13px;
  line-height: 1.6;
  word-break: break-word;
}

.inbox-item__meta {
  margin-top: 8px;
  color: var(--ink-3);
  font-size: 11px;
}

.inbox-item__actions {
  flex: none;
}

.inbox-pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
