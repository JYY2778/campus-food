<script setup lang="ts">
import { ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { adminNotices, audit, audits, exportStats, saveNotice, stats, type Audit } from '@/api/community';
import { errText } from '@/api/http';
import { useAsyncData } from '@/lib/useAsyncData';
import PageHeader from '@/components/PageHeader.vue';

const page = ref(1);
const queue = useAsyncData(() => audits(page.value), [page]);
const overview = useAsyncData(stats);
const announcements = useAsyncData(adminNotices);
const title = ref('');
const content = ref('');
const publish = ref(true);
const busy = ref(false);
const range = ref<string[]>([]);
const tab = ref('audit');
async function decide(item: Audit, status: number) {
  let reason = '';
  if (status === 2) {
    try {
      const answer = await ElMessageBox.prompt('请填写驳回原因', '驳回审核', {
        inputPattern: /\S/,
        inputErrorMessage: '请填写原因',
      });
      reason = answer.value.trim();
    } catch {
      return;
    }
  }
  busy.value = true;
  try {
    await audit(item.id, status, reason);
    await queue.reload();
    ElMessage.success('审核结果已保存');
  } catch (e) {
    ElMessage.error(errText(e));
  } finally {
    busy.value = false;
  }
}
async function submitNotice() {
  if (!title.value.trim() || !content.value.trim()) return;
  busy.value = true;
  try {
    await saveNotice(title.value.trim(), content.value.trim(), publish.value ? 1 : 0);
    title.value = '';
    content.value = '';
    await announcements.reload();
    ElMessage.success('公告已保存');
  } catch (e) {
    ElMessage.error(errText(e));
  } finally {
    busy.value = false;
  }
}
async function download() {
  if (!range.value?.length) return;
  busy.value = true;
  try {
    const blob = await exportStats(range.value[0], range.value[1]);
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `平台日统计_${range.value.join('_')}.csv`;
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  } catch (e) {
    ElMessage.error(errText(e));
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <div class="page">
    <PageHeader title="平台运营" />
    <section class="card card--pad">
      <el-tabs v-model="tab">
        <el-tab-pane label="内容审核" name="audit">
          <el-alert
            type="info"
            :closable="false"
            show-icon
            style="margin-bottom: 12px"
            title="用户评价、回复与动态发布后即时展示，无需等待审核；此处为事后监管，驳回将下架对应内容。"
          />
          <el-alert v-if="queue.error.value" :title="errText(queue.error.value)" type="error" />
          <el-table
            :data="queue.data.value?.list || []"
            v-loading="queue.loading.value"
            empty-text="暂无审核记录"
          >
            <el-table-column prop="title" label="标题" /><el-table-column
              prop="contentType"
              label="类型"
              width="120"
            />
            <el-table-column prop="snapshot" label="内容" /><el-table-column label="结论"
              ><template #default="{ row }"
                >{{ ['待审核', '已通过', '已驳回'][row.auditStatus] }} {{ row.auditRemark }}</template
              ></el-table-column
            >
            <el-table-column label="操作"
              ><template #default="{ row }"
                ><template v-if="row.auditStatus === 0"
                  ><el-button :disabled="busy" @click="decide(row, 1)">通过</el-button
                  ><el-button :disabled="busy" @click="decide(row, 2)">驳回</el-button></template
                ></template
              ></el-table-column
            >
          </el-table>
          <el-pagination
            v-if="(queue.data.value?.total || 0) > 10"
            v-model:current-page="page"
            :page-size="10"
            :total="queue.data.value?.total"
            layout="prev, pager, next"
          />
        </el-tab-pane>
        <el-tab-pane label="平台公告" name="notices">
          <el-form label-position="top" @submit.prevent="submitNotice">
            <el-form-item label="公告标题"><el-input v-model="title" maxlength="128" /></el-form-item>
            <el-form-item label="正文"><el-input v-model="content" type="textarea" :rows="3" /></el-form-item>
            <el-checkbox v-model="publish">立即发布</el-checkbox>
            <el-button
              type="primary"
              native-type="submit"
              :loading="busy"
              :disabled="!title.trim() || !content.trim()"
              >{{ publish ? '发布公告' : '保存草稿' }}</el-button
            >
          </el-form>
          <el-alert
            v-if="announcements.error.value"
            :title="errText(announcements.error.value)"
            type="error"
          />
          <article v-for="item in announcements.data.value" :key="item.id">
            <h3>
              {{ item.title }} <small>{{ item.publishStatus ? '已发布' : '草稿' }}</small>
            </h3>
            <p>{{ item.content }}</p>
          </article>
        </el-tab-pane>
        <el-tab-pane label="数据统计" name="stats">
          <el-alert v-if="overview.error.value" :title="errText(overview.error.value)" type="error" />
          <el-descriptions v-if="overview.data.value" :column="2" border>
            <el-descriptions-item label="用户">{{ overview.data.value.userCount }}</el-descriptions-item>
            <el-descriptions-item label="商家">{{ overview.data.value.merchantCount }}</el-descriptions-item>
            <el-descriptions-item label="订单">{{ overview.data.value.orderCount }}</el-descriptions-item>
            <el-descriptions-item label="实付总额">¥{{ overview.data.value.payAmount }}</el-descriptions-item>
          </el-descriptions>
          <p>
            <el-date-picker
              v-model="range"
              type="daterange"
              value-format="YYYY-MM-DD"
              start-placeholder="开始日期"
              end-placeholder="结束日期"
            /><el-button :disabled="!range?.length" :loading="busy" @click="download">导出 CSV</el-button>
          </p>
        </el-tab-pane>
      </el-tabs>
    </section>
  </div>
</template>
