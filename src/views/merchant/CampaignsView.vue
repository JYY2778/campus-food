<script setup lang="ts">
import { reactive, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import {
  createCampaign,
  updateCampaign,
  myCampaigns,
  offlineCampaign,
  type Campaign,
  type CampaignForm,
} from '@/api/community';
import { errText } from '@/api/http';
import { useAsyncData } from '@/lib/useAsyncData';
import PageHeader from '@/components/PageHeader.vue';

const { data, error, loading, reload } = useAsyncData(myCampaigns);
const types: Record<string, string> = { DISCOUNT: '折扣', FULL_REDUCE: '满减', GROUP_BUY: '团购' };
const empty = (): CampaignForm => ({
  title: '',
  campaignType: 'DISCOUNT',
  ruleJson: '{"discount":0.8}',
  startAt: '',
  endAt: '',
});
const form = reactive(empty());
const id = ref<number>();
const visible = ref(false);
const busy = ref(false);
function edit(item?: Campaign) {
  id.value = item?.id;
  Object.assign(
    form,
    item
      ? {
          title: item.title,
          campaignType: item.campaignType,
          ruleJson: item.ruleJson,
          startAt: item.startAt,
          endAt: item.endAt,
        }
      : empty(),
  );
  visible.value = true;
}
async function save() {
  if (!form.title.trim() || !form.startAt || !form.endAt) {
    ElMessage.warning('请填写标题和起止时间');
    return;
  }
  try {
    const rules = JSON.parse(form.ruleJson);
    if (!rules || typeof rules !== 'object' || Array.isArray(rules)) throw Error();
  } catch {
    ElMessage.warning('活动规则需填写 JSON 对象');
    return;
  }
  busy.value = true;
  try {
    if (id.value) await updateCampaign(id.value, form);
    else await createCampaign(form);
    visible.value = false;
    await reload();
    ElMessage.success('活动已保存');
  } catch (e) {
    ElMessage.error(errText(e));
  } finally {
    busy.value = false;
  }
}
async function offline(item: Campaign) {
  try {
    await ElMessageBox.confirm('下线“' + item.title + '”？', '下线活动');
  } catch {
    return;
  }
  busy.value = true;
  try {
    await offlineCampaign(item.id);
    await reload();
  } catch (e) {
    ElMessage.error(errText(e));
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <div class="page">
    <PageHeader title="营销活动"
      ><template #actions
        ><el-button type="primary" @click="edit()">创建活动</el-button></template
      ></PageHeader
    >
    <section class="card card--pad" v-loading="loading">
      <el-alert v-if="error" :title="errText(error)" type="error" />
      <el-empty v-else-if="!loading && !data?.length" description="暂无营销活动" />
      <article v-for="item in data" :key="item.id">
        <h3>{{ item.title }}</h3>
        <p>
          {{ item.shopName }} · {{ types[item.campaignType] }} ·
          {{ ['草稿', '进行中', '已结束', '已下线'][item.status] }}
        </p>
        <p>
          {{ item.startAt.replace('T', ' ') }} 至 {{ item.endAt.replace('T', ' ') }} · 参与
          {{ item.participantCnt }} 人 · {{ item.orderCnt }} 单
        </p>
        <template v-if="item.status < 2"
          ><el-button :disabled="busy" @click="edit(item)">编辑</el-button
          ><el-button :disabled="busy" @click="offline(item)">下线</el-button></template
        >
      </article>
    </section>
    <el-dialog v-model="visible" :title="id ? '编辑活动' : '创建活动'" width="min(520px, 94vw)">
      <el-form label-position="top" @submit.prevent="save"
        ><el-form-item label="活动标题"><el-input v-model="form.title" maxlength="100" /></el-form-item>
        <el-form-item label="活动类型"
          ><el-select v-model="form.campaignType"
            ><el-option v-for="(label, key) in types" :key="key" :value="key" :label="label" /></el-select
        ></el-form-item>
        <el-form-item label="活动规则（JSON）"
          ><el-input type="textarea" v-model="form.ruleJson" :placeholder="form.campaignType === 'FULL_REDUCE' ? '例如 {&quot;threshold&quot;:30,&quot;reduce&quot;:5}' : '活动规则 JSON'"
        /></el-form-item>
        <el-form-item label="开始时间"
          ><el-date-picker v-model="form.startAt" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss"
        /></el-form-item>
        <el-form-item label="结束时间"
          ><el-date-picker v-model="form.endAt" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss"
        /></el-form-item>
        <el-button native-type="submit" type="primary" :loading="busy">保存活动</el-button></el-form
      ></el-dialog
    >
  </div>
</template>
