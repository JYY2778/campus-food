<script setup lang="ts">
import { ref, watch } from 'vue';
import { Search } from '@element-plus/icons-vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { setUserStatus } from '@/api/community';
import { listUsers } from '@/api/admin';
import { errText } from '@/api/http';
import type { PageVO, UserListVO } from '@/types';
import PageHeader from '@/components/PageHeader.vue';
import StatusTag from '@/components/StatusTag.vue';

const keyword = ref('');
const statusFilter = ref('all');
const page = ref(1);
const size = 10;
const data = ref<PageVO<UserListVO>>();
const loading = ref(true);
const error = ref<unknown>();
const avatarFailed = ref<Record<number, boolean>>({});

const ROLE_HINTS: Record<number, string> = {
  1: '学生：普通用户身份，可提交商家入驻申请。',
  2: '商家：当前生效身份。学生入驻审核通过后，角色自动由学生转为商家。',
  3: '管理员：平台管理身份。',
};
function roleHint(roleId: number) {
  return ROLE_HINTS[roleId] ?? '当前生效身份。';
}

async function load() {
  loading.value = true;
  error.value = undefined;
  avatarFailed.value = {};
  try {
    data.value = await listUsers({
      keyword: keyword.value.trim() || undefined,
      status: statusFilter.value === 'all' ? undefined : Number(statusFilter.value),
      page: page.value,
      size,
    });
  } catch (err) {
    error.value = err;
  } finally {
    loading.value = false;
  }
}

watch(page, () => void load(), { immediate: true });

function search() {
  if (page.value !== 1) page.value = 1;
  else void load();
}

function reset() {
  keyword.value = '';
  statusFilter.value = 'all';
  if (page.value !== 1) page.value = 1;
  else void load();
}
const updating = ref<number | null>(null);
async function changeStatus(row: UserListVO) {
  const ban = row.status === 1;
  let reason = '';
  try {
    if (ban) {
      const result = await ElMessageBox.prompt('请填写封禁原因', '封禁 ' + row.nickname, { inputPattern: /\S/, inputErrorMessage: '请填写原因' });
      reason = result.value.trim();
    } else await ElMessageBox.confirm('恢复 ' + row.nickname + ' 的账号？', '恢复账号');
  } catch { return; }
  updating.value = row.id;
  try { await setUserStatus(row.id, ban ? 0 : 1, reason); await load(); ElMessage.success('账号状态已更新'); }
  catch (e) { ElMessage.error(errText(e)); }
  finally { updating.value = null; }
}
</script>

<template>
  <div class="page">
    <PageHeader
      eyebrow="ADMIN"
      title="用户管理"
      description="查看平台用户，支持按昵称 / 手机号 / 邮箱搜索和按状态筛选。"
    />

    <div class="card admin-search">
      <el-input
        v-model="keyword"
        class="admin-search__grow"
        :prefix-icon="Search"
        placeholder="昵称 / 手机号 / 邮箱"
        clearable
        @keyup.enter="search"
      />
      <el-select v-model="statusFilter" style="width: 140px">
        <el-option value="all" label="全部状态" />
        <el-option value="1" label="正常" />
        <el-option value="0" label="已封禁" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
    </div>

    <div v-if="error" class="card empty-card">
      <el-empty :description="errText(error)">
        <el-button type="primary" @click="load">重新加载</el-button>
      </el-empty>
    </div>

    <div v-else v-loading="loading" class="table-card card">
      <el-table :data="data?.list ?? []" style="width: 100%">
        <el-table-column prop="id" label="ID" width="76" />
        <el-table-column label="昵称" min-width="150">
          <template #default="{ row }">
            <div style="display: flex; align-items: center; gap: 9px">
              <img
                v-if="row.avatarUrl && !avatarFailed[row.id]"
                :src="row.avatarUrl"
                :alt="row.nickname"
                class="avatar-photo"
                style="width: 30px; height: 30px; object-fit: cover"
                @error="avatarFailed[row.id] = true"
              />
              <span v-else class="avatar-initial" style="width: 30px; height: 30px; font-size: 12px">
                {{ row.nickname.slice(0, 1) }}
              </span>
              <strong style="font-size: 13px">{{ row.nickname }}</strong>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="手机号 / 邮箱" min-width="190">
          <template #default="{ row }">
            <div style="font-size: 12px">{{ row.phone || '—' }}</div>
            <div class="muted" style="font-size: 11px">{{ row.email || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="角色" width="100">
          <template #default="{ row }">
            <el-tooltip :content="roleHint(row.roleId)" placement="top" :show-after="200">
              <StatusTag kind="role" :value="row.roleId" />
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'danger'" effect="light" round size="small">
              {{ row.status === 1 ? '正常' : '已封禁' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button link :type="row.status === 1 ? 'danger' : 'primary'" :loading="updating === row.id" @click="changeStatus(row)">{{ row.status === 1 ? '封禁' : '恢复' }}</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="没有匹配的用户" />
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
  </div>
</template>
