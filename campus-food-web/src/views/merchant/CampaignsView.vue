<script setup lang="ts">
import { computed, reactive, ref } from 'vue';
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
import { money } from '@/lib/format';
import PageHeader from '@/components/PageHeader.vue';

const { data, error, loading, reload } = useAsyncData(myCampaigns);
const types: Record<string, string> = { DISCOUNT: '折扣', FULL_REDUCE: '满减', GROUP_BUY: '团购' };
const empty = (): CampaignForm => ({
  title: '',
  campaignType: 'DISCOUNT',
  ruleJson: '',
  startAt: '',
  endAt: '',
});
const form = reactive(empty());
const id = ref<number>();
const visible = ref(false);
const busy = ref(false);

const rule = reactive({ tenths: 8, threshold: 30, reduce: 5, price: 9.9, groupSize: 2 });
const ruleMode = ref<'structured' | 'json'>('structured');
function resetRule(type: string) {
  ruleMode.value = 'structured';
  if (type === 'DISCOUNT') rule.tenths = 8;
  else if (type === 'FULL_REDUCE') {
    rule.threshold = 30;
    rule.reduce = 5;
  } else {
    rule.price = 9.9;
    rule.groupSize = 2;
  }
}
function loadRule(item: Campaign) {
  form.ruleJson = item.ruleJson;
  try {
    const r = JSON.parse(item.ruleJson);
    if (item.campaignType === 'DISCOUNT' && typeof r.discount === 'number' && r.discount > 0 && r.discount <= 1) {
      rule.tenths = Number((r.discount * 10).toFixed(1));
      ruleMode.value = 'structured';
      return;
    }
    if (item.campaignType === 'FULL_REDUCE') {
      const t = Number(r.threshold ?? r.full);
      const rd = Number(r.reduce);
      if (t > 0 && rd > 0) {
        rule.threshold = t;
        rule.reduce = rd;
        ruleMode.value = 'structured';
        return;
      }
    }
    if (item.campaignType === 'GROUP_BUY' && Number(r.price) > 0 && Number(r.groupSize) >= 2) {
      rule.price = Number(r.price);
      rule.groupSize = Number(r.groupSize);
      ruleMode.value = 'structured';
      return;
    }
  } catch {
    /* 落入 JSON 兜底 */
  }
  ruleMode.value = 'json';
}
const rulePreview = computed(() => {
  if (ruleMode.value !== 'structured') return '';
  if (form.campaignType === 'DISCOUNT') return `全场 ${rule.tenths} 折（按原价的 ${Math.round(rule.tenths * 10)}% 结算）`;
  if (form.campaignType === 'FULL_REDUCE') return `满 ${rule.threshold} 元减 ${rule.reduce} 元`;
  return `团购价 ${rule.price} 元 · ${rule.groupSize} 人成团`;
});
function buildRuleJson(): string | null {
  if (ruleMode.value === 'json') return form.ruleJson.trim() || null;
  if (form.campaignType === 'DISCOUNT') {
    if (!(rule.tenths > 0 && rule.tenths < 10)) {
      ElMessage.warning('折扣须在 0.1 至 9.9 折之间');
      return null;
    }
    return JSON.stringify({ discount: Number((rule.tenths / 10).toFixed(2)) });
  }
  if (form.campaignType === 'FULL_REDUCE') {
    if (!(rule.threshold > 0 && rule.reduce > 0)) {
      ElMessage.warning('满减金额须为正数');
      return null;
    }
    if (rule.reduce >= rule.threshold) {
      ElMessage.warning('减免金额须小于门槛金额');
      return null;
    }
    return JSON.stringify({ threshold: rule.threshold, reduce: rule.reduce });
  }
  if (!(rule.price > 0 && rule.groupSize >= 2)) {
    ElMessage.warning('团购价须为正数，成团人数至少 2 人');
    return null;
  }
  return JSON.stringify({ price: rule.price, groupSize: rule.groupSize });
}
function ruleText(item: Campaign): string {
  try {
    const r = JSON.parse(item.ruleJson);
    const t = Number(r.threshold ?? r.full);
    const rd = Number(r.reduce);
    if (t > 0 && rd > 0) return `满${t}元减${rd}元`;
    const d = Number(r.discount);
    if (d > 0 && d <= 1) return `全场${Number((d * 10).toFixed(2))}折`;
    if (Number(r.price) > 0 && Number(r.groupSize) >= 2) return `团购价${r.price}元·${r.groupSize}人成团`;
  } catch {
    /* 不展示 */
  }
  return '';
}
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
  if (item) loadRule(item);
  else resetRule(form.campaignType);
  visible.value = true;
}
async function save() {
  if (!form.title.trim() || !form.startAt || !form.endAt) {
    ElMessage.warning('请填写标题和起止时间');
    return;
  }
  const ruleJson = buildRuleJson();
  if (!ruleJson) {
    if (ruleMode.value === 'json') ElMessage.warning('活动规则需填写 JSON 对象');
    return;
  }
  if (ruleMode.value === 'json') {
    try {
      const rules = JSON.parse(ruleJson);
      if (!rules || typeof rules !== 'object' || Array.isArray(rules)) throw Error();
    } catch {
      ElMessage.warning('活动规则需填写 JSON 对象');
      return;
    }
  }
  busy.value = true;
  try {
    const payload = { ...form, ruleJson };
    if (id.value) await updateCampaign(id.value, payload);
    else await createCampaign(payload);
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
        <p v-if="ruleText(item)" class="rule-line">{{ ruleText(item) }}</p>
        <p>
          {{ item.startAt.replace('T', ' ') }} 至 {{ item.endAt.replace('T', ' ') }} · 参与
          {{ item.participantCnt }} 人 · 带动 {{ item.orderCnt }} 单 · 销售额
          {{ money(item.salesAmount) }}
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
          ><el-select v-model="form.campaignType" @change="resetRule"
            ><el-option v-for="(label, key) in types" :key="key" :value="key" :label="label" /></el-select
        ></el-form-item>
        <el-form-item label="活动规则">
          <template v-if="ruleMode === 'structured'">
            <div v-if="form.campaignType === 'DISCOUNT'" class="rule-row">
              <el-input-number
                v-model="rule.tenths"
                :min="0.1"
                :max="9.9"
                :step="0.1"
                :precision="1"
                controls-position="right"
              />
              <span class="rule-unit">折</span>
            </div>
            <div v-else-if="form.campaignType === 'FULL_REDUCE'" class="rule-row">
              <span class="rule-unit">满</span>
              <el-input-number
                v-model="rule.threshold"
                :min="0.01"
                :step="0.01"
                :precision="2"
                controls-position="right"
              />
              <span class="rule-unit">元 减</span>
              <el-input-number
                v-model="rule.reduce"
                :min="0.01"
                :step="0.01"
                :precision="2"
                controls-position="right"
              />
              <span class="rule-unit">元</span>
            </div>
            <div v-else class="rule-row">
              <span class="rule-unit">团购价</span>
              <el-input-number
                v-model="rule.price"
                :min="0.01"
                :step="0.01"
                :precision="2"
                controls-position="right"
              />
              <span class="rule-unit">元 ·</span>
              <el-input-number
                v-model="rule.groupSize"
                :min="2"
                :step="1"
                :precision="0"
                controls-position="right"
              />
              <span class="rule-unit">人成团</span>
            </div>
            <p class="rule-preview">{{ rulePreview }}</p>
          </template>
          <template v-else>
            <el-alert
              type="warning"
              :closable="false"
              show-icon
              style="margin-bottom: 8px"
              title="该活动规则为自定义格式，暂以 JSON 编辑。"
            />
            <el-input type="textarea" v-model="form.ruleJson" :rows="3" />
          </template>
        </el-form-item>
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
<style scoped>
.rule-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.rule-row :deep(.el-input-number) {
  width: 132px;
}
.rule-unit {
  font-size: 13px;
  color: var(--ink-2);
}
.rule-preview {
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-color-primary);
}
.rule-line {
  color: var(--el-color-primary);
  font-weight: 600;
}
</style>
