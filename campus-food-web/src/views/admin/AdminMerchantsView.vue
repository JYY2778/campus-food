<script setup lang="ts">
import ImageUpload from '@/components/ImageUpload.vue';
import { nextTick, onMounted, reactive, ref } from 'vue';
import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
import { Plus, Refresh } from '@element-plus/icons-vue';
import { approveMerchant, createMerchant, getPendingMerchants, rejectMerchant } from '@/api/admin';
import { errText } from '@/api/http';
import { formatDateTime } from '@/lib/format';
import type { Merchant } from '@/types';
import PageHeader from '@/components/PageHeader.vue';
import StatusTag from '@/components/StatusTag.vue';

const pending = ref<Merchant[]>([]);
const loading = ref(true);
const error = ref<unknown>();

const approveOpen = ref(false);
const approveTarget = ref<Merchant | null>(null);
const approveRemark = ref('');
const approving = ref(false);

const rejectOpen = ref(false);
const rejectTarget = ref<Merchant | null>(null);
const rejectReason = ref('');
const rejecting = ref(false);

const createOpen = ref(false);
const createFormRef = ref<FormInstance>();
const creating = ref(false);
const createForm = reactive({
  ownerUserId: undefined as number | undefined,
  shopName: '',
  campusArea: '',
  address: '',
  contactPhone: '',
  logoUrl: '',
  description: '',
  licenseImgUrl: '',
});

const createRules: FormRules = {
  logoUrl: [{ required: true, whitespace: true, message: '填写店铺 Logo 链接', trigger: 'blur' }],
  licenseImgUrl: [{ required: true, whitespace: true, message: '填写执照图片链接', trigger: 'blur' }],
  description: [{ required: true, whitespace: true, message: '填写店铺介绍', trigger: 'blur' }],
  ownerUserId: [{ required: true, message: '填写店主的用户 ID', trigger: 'change' }],
  shopName: [{ required: true, message: '填写店铺名称', trigger: 'blur' }],
  campusArea: [{ required: true, message: '填写所在区域', trigger: 'blur' }],
  address: [{ required: true, message: '填写详细地址', trigger: 'blur' }],
  contactPhone: [
    { required: true, message: '填写联系电话', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '手机号格式不正确', trigger: 'blur' },
  ],
};

async function load() {
  loading.value = true;
  error.value = undefined;
  try {
    pending.value = await getPendingMerchants();
  } catch (err) {
    error.value = err;
  } finally {
    loading.value = false;
  }
}

onMounted(() => void load());

function openApprove(shop: Merchant) {
  approveTarget.value = shop;
  approveRemark.value = '';
  approveOpen.value = true;
}

async function confirmApprove() {
  if (!approveTarget.value) return;
  approving.value = true;
  try {
    await approveMerchant(approveTarget.value.id, approveRemark.value.trim() || undefined);
    ElMessage.success('已通过审核，店主重新登录后即可进入商家端');
    approveOpen.value = false;
    await load();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    approving.value = false;
  }
}

function openReject(shop: Merchant) {
  rejectTarget.value = shop;
  rejectReason.value = '';
  rejectOpen.value = true;
}

async function confirmReject() {
  if (!rejectTarget.value) return;
  if (!rejectReason.value.trim()) {
    ElMessage.warning('驳回原因必须填写');
    return;
  }
  rejecting.value = true;
  try {
    await rejectMerchant(rejectTarget.value.id, rejectReason.value.trim());
    ElMessage.success('已驳回该入驻申请');
    rejectOpen.value = false;
    await load();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    rejecting.value = false;
  }
}

function openCreate() {
  Object.assign(createForm, {
    ownerUserId: undefined,
    shopName: '',
    campusArea: '',
    address: '',
    contactPhone: '',
    logoUrl: '',
    description: '',
    licenseImgUrl: '',
  });
  createOpen.value = true;
  void nextTick(() => createFormRef.value?.clearValidate());
}

async function confirmCreate() {
  const valid = await createFormRef.value?.validate().catch(() => false);
  if (!valid || !createForm.ownerUserId) return;
  creating.value = true;
  try {
    const shop = await createMerchant({
      ownerUserId: createForm.ownerUserId,
      shopName: createForm.shopName.trim(),
      campusArea: createForm.campusArea.trim(),
      address: createForm.address.trim(),
      contactPhone: createForm.contactPhone.trim(),
      logoUrl: createForm.logoUrl.trim(),
      description: createForm.description.trim(),
      licenseImgUrl: createForm.licenseImgUrl.trim(),
    });
    ElMessage.success(`已创建店铺「${shop.shopName}」，店主需重新登录`);
    createOpen.value = false;
    await load();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    creating.value = false;
  }
}
</script>

<template>
  <div class="page">
    <PageHeader
      eyebrow="ADMIN"
      title="商家审核"
      description="审核待入驻的店铺；通过后店主角色会升级为商家，需要重新登录才能进入商家端。"
    >
      <template #actions>
        <el-button :icon="Refresh" @click="load">刷新</el-button>
        <el-button type="primary" :icon="Plus" @click="openCreate">直接建店</el-button>
      </template>
    </PageHeader>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="审核通过后请提醒店主重新登录"
      description="登录态里的角色是登录时写入的；重新登录后 roleId 才会变成 2，并进入商家工作台。"
      style="margin-bottom: 18px"
    />

    <div v-loading="loading" class="admin-shop-wrap">
      <div v-if="error" class="card empty-card">
        <el-empty :description="errText(error)">
          <el-button type="primary" @click="load">重新加载</el-button>
        </el-empty>
      </div>

      <div v-else-if="!loading && !pending.length" class="card empty-card">
        <el-empty description="没有待审核的店铺，暂时可以摸会儿鱼" />
      </div>

      <div v-else class="admin-shop-list">
        <article v-for="shop in pending" :key="shop.id" class="admin-shop-card card">
          <div class="admin-shop-card__head">
            <div>
              <h3>{{ shop.shopName }}</h3>
              <p>
                店铺 ID {{ shop.id }} · 店主用户 ID {{ shop.ownerUserId }} ·
                提交于 {{ shop.createdAt ? formatDateTime(shop.createdAt) : '—' }}
              </p>
            </div>
            <StatusTag kind="audit" :value="shop.auditStatus" />
          </div>

          <div class="admin-shop-card__meta">
            <div>
              <small>所在区域</small>
              <strong>{{ shop.campusArea || '—' }}</strong>
            </div>
            <div>
              <small>详细地址</small>
              <strong>{{ shop.address || '—' }}</strong>
            </div>
            <div>
              <small>联系电话</small>
              <strong>{{ shop.contactPhone || '—' }}</strong>
            </div>
            <div>
              <small>营业执照</small>
              <strong>
                <a v-if="shop.licenseImgUrl" :href="shop.licenseImgUrl" target="_blank" rel="noreferrer" class="text-link">
                  查看执照
                </a>
                <span v-else>未上传</span>
              </strong>
            </div>
            <div>
              <small>店铺 Logo</small>
              <strong>
                <a v-if="shop.logoUrl" :href="shop.logoUrl" target="_blank" rel="noreferrer" class="text-link">
                  查看图片
                </a>
                <span v-else>未上传</span>
              </strong>
            </div>
            <div>
              <small>店铺介绍</small>
              <strong>{{ shop.description || '—' }}</strong>
            </div>
          </div>

          <div class="admin-shop-card__foot">
            <el-button type="success" @click="openApprove(shop)">通过</el-button>
            <el-button type="danger" plain @click="openReject(shop)">驳回</el-button>
          </div>
        </article>
      </div>
    </div>

    <el-dialog v-model="approveOpen" title="通过入驻审核" width="460px">
      <p style="font-size: 13px; color: var(--ink-2); margin-bottom: 14px">
        通过「{{ approveTarget?.shopName }}」的入驻申请，店铺会立即变为营业状态。
      </p>
      <el-form label-position="top">
        <el-form-item label="审核备注（选填）">
          <el-input
            v-model="approveRemark"
            type="textarea"
            :rows="2"
            maxlength="100"
            show-word-limit
            placeholder="如：资料齐全"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="approveOpen = false">取消</el-button>
        <el-button type="success" :loading="approving" @click="confirmApprove">确认通过</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="rejectOpen" title="驳回入驻审核" width="460px">
      <p style="font-size: 13px; color: var(--ink-2); margin-bottom: 14px">
        驳回「{{ rejectTarget?.shopName }}」的入驻申请，原因会展示给店主。
      </p>
      <el-form label-position="top">
        <el-form-item label="驳回原因" required>
          <el-input
            v-model="rejectReason"
            type="textarea"
            :rows="2"
            maxlength="100"
            show-word-limit
            placeholder="如：营业执照不清晰"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="rejectOpen = false">取消</el-button>
        <el-button type="danger" :loading="rejecting" @click="confirmReject">确认驳回</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="createOpen" title="直接建店" width="640px">
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        title="建店后直接审核通过并开业，店主角色会升级为商家"
        description="适用于线下已审核的商家；店主同样需要重新登录才能进入商家端。"
        style="margin-bottom: 16px"
      />
      <el-form
        ref="createFormRef"
        :model="createForm"
        :rules="createRules"
        label-position="top"
        class="form-grid"
      >
        <el-form-item label="店主用户 ID" prop="ownerUserId">
          <el-input-number v-model="createForm.ownerUserId" :min="1" :max="999999" controls-position="right" />
        </el-form-item>
        <el-form-item label="店铺名称" prop="shopName">
          <el-input v-model="createForm.shopName" maxlength="30" />
        </el-form-item>
        <el-form-item label="所在区域" prop="campusArea">
          <el-input v-model="createForm.campusArea" maxlength="20" placeholder="如：本部" />
        </el-form-item>
        <el-form-item label="详细地址" prop="address">
          <el-input v-model="createForm.address" maxlength="60" />
        </el-form-item>
        <el-form-item label="联系电话" prop="contactPhone">
          <el-input v-model="createForm.contactPhone" maxlength="11" />
        </el-form-item>
        <el-form-item label="Logo 链接" prop="logoUrl">
          <el-input v-model="createForm.logoUrl" placeholder="填写图片地址" />
          <ImageUpload biz-type="MERCHANT_LOGO" @uploaded="createForm.logoUrl = $event" />
        </el-form-item>
        <el-form-item label="执照图片链接" prop="licenseImgUrl" class="span-2">
          <el-input v-model="createForm.licenseImgUrl" placeholder="填写图片地址" />
          <ImageUpload biz-type="LICENSE" @uploaded="createForm.licenseImgUrl = $event" />
        </el-form-item>
        <el-form-item label="店铺介绍" prop="description" class="span-2">
          <el-input v-model="createForm.description" type="textarea" :rows="2" maxlength="200" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createOpen = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="confirmCreate">创建并开业</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.admin-shop-wrap {
  min-height: 200px;
}
</style>
