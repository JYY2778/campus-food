<script setup lang="ts">
import ImageUpload from '@/components/ImageUpload.vue';
import { computed, nextTick, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus';
import { Plus, Refresh } from '@element-plus/icons-vue';
import { applyMerchant, deleteMerchant, getMyMerchants, updateMerchant } from '@/api/merchant';
import { errText } from '@/api/http';
import { useAuthStore } from '@/stores/auth';
import { ROLE } from '@/lib/session';
import { formatDate, formatDateTime, SHOP_STATUS } from '@/lib/format';
import type { Merchant } from '@/types';
import PageHeader from '@/components/PageHeader.vue';
import StatusTag from '@/components/StatusTag.vue';

const auth = useAuthStore();
const router = useRouter();

const shops = ref<Merchant[]>([]);
const loading = ref(true);
const error = ref<unknown>();

const formOpen = ref(false);
const editing = ref<Merchant | null>(null);
const formRef = ref<FormInstance>();
const submitting = ref(false);

const form = reactive({
  id: 0,
  shopName: '',
  campusArea: '',
  address: '',
  contactPhone: '',
  logoUrl: '',
  description: '',
  licenseImgUrl: '',
});

const rules: FormRules = {
  shopName: [{ required: true, message: '填写店铺名称', trigger: 'blur' }],
  campusArea: [{ required: true, message: '填写所在区域，如「本部」', trigger: 'blur' }],
  address: [{ required: true, message: '填写详细地址', trigger: 'blur' }],
  contactPhone: [
    { required: true, message: '填写联系电话', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '手机号格式不正确', trigger: 'blur' },
  ],
};

const isStudent = computed(() => auth.user?.roleId === ROLE.STUDENT);

async function load() {
  loading.value = true;
  error.value = undefined;
  try {
    shops.value = await getMyMerchants();
  } catch (err) {
    error.value = err;
  } finally {
    loading.value = false;
  }
}

onMounted(() => void load());

function openApply() {
  editing.value = null;
  Object.assign(form, {
    id: 0,
    shopName: '',
    campusArea: '',
    address: '',
    contactPhone: '',
    logoUrl: '',
    description: '',
    licenseImgUrl: '',
  });
  formOpen.value = true;
  void nextTick(() => formRef.value?.clearValidate());
}

function openEdit(shop: Merchant) {
  editing.value = shop;
  Object.assign(form, {
    id: shop.id,
    shopName: shop.shopName ?? '',
    campusArea: shop.campusArea ?? '',
    address: shop.address ?? '',
    contactPhone: shop.contactPhone ?? '',
    logoUrl: shop.logoUrl ?? '',
    description: shop.description ?? '',
    licenseImgUrl: shop.licenseImgUrl ?? '',
  });
  formOpen.value = true;
  void nextTick(() => formRef.value?.clearValidate());
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false);
  if (!valid) return;

  const payload = {
    shopName: form.shopName.trim(),
    campusArea: form.campusArea.trim(),
    address: form.address.trim(),
    contactPhone: form.contactPhone.trim(),
    logoUrl: form.logoUrl.trim(),
    description: form.description.trim(),
    licenseImgUrl: form.licenseImgUrl.trim(),
  };

  submitting.value = true;
  try {
    if (editing.value) {
      await updateMerchant({ id: editing.value.id, ...payload });
      ElMessage.success('店铺信息已更新');
    } else {
      await applyMerchant(payload);
      ElMessage.success('入驻申请已提交，等待管理员审核');
    }
    formOpen.value = false;
    await load();
  } catch (err) {
    ElMessage.error(errText(err));
  } finally {
    submitting.value = false;
  }
}

async function remove(shop: Merchant) {
  try {
    await ElMessageBox.confirm(`删除「${shop.shopName}」后无法恢复，确定继续吗？`, '删除店铺', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }
  try {
    await deleteMerchant(shop.id);
    ElMessage.success('店铺已删除');
    await load();
  } catch (err) {
    ElMessage.error(errText(err));
  }
}
</script>

<template>
  <div class="page">
    <PageHeader
      eyebrow="MERCHANT"
      title="我的店铺"
      description="提交入驻申请、维护店铺资料；审核通过后就能管理菜品和接单了。"
    >
      <template #actions>
        <el-button :icon="Refresh" @click="load">刷新</el-button>
        <el-button type="primary" :icon="Plus" @click="openApply">
          {{ shops.length ? '再开一家' : '提交入驻申请' }}
        </el-button>
      </template>
    </PageHeader>

    <el-alert
      v-if="isStudent"
      type="info"
      :closable="false"
      show-icon
      title="你现在还是学生身份"
      description="入驻申请由管理员审核；审核通过后请退出重新登录，角色会切换为商家并进入商家工作台。"
      style="margin-bottom: 18px"
    />

    <div v-loading="loading" class="shop-list-wrap">
      <div v-if="error" class="card empty-card">
        <el-empty :description="errText(error)">
          <el-button type="primary" @click="load">重新加载</el-button>
        </el-empty>
      </div>

      <div v-else-if="!loading && !shops.length" class="card empty-card">
        <el-empty description="你还没有提交入驻申请。填好店铺信息，管理员审核通过后就能营业了。">
          <el-button type="primary" :icon="Plus" @click="openApply">提交入驻申请</el-button>
        </el-empty>
      </div>

      <div v-else class="shop-list">
        <article v-for="shop in shops" :key="shop.id" class="shop-manage-card card">
          <div class="shop-manage-card__head">
            <div>
              <h2>{{ shop.shopName }}</h2>
              <p>店铺 ID {{ shop.id }} · 创建于 {{ shop.createdAt ? formatDate(shop.createdAt) : '—' }}</p>
            </div>
            <div class="chips">
              <StatusTag kind="audit" :value="shop.auditStatus" />
              <StatusTag kind="shop" :value="shop.status" />
            </div>
          </div>

          <el-alert
            v-if="shop.auditStatus === 2"
            type="error"
            :closable="false"
            show-icon
            title="审核未通过"
            :description="shop.auditRemark || '管理员没有填写驳回原因'"
            style="margin-top: 14px"
          />
          <el-alert
            v-else-if="shop.auditStatus === 0"
            type="warning"
            :closable="false"
            show-icon
            title="等待管理员审核"
            description="审核通过前不能上架菜品和接单，请耐心等待。"
            style="margin-top: 14px"
          />

          <div class="shop-manage-card__meta">
            <div>
              <small>所在区域</small>
              {{ shop.campusArea || '—' }}
            </div>
            <div>
              <small>联系电话</small>
              {{ shop.contactPhone || '—' }}
            </div>
            <div class="span-2">
              <small>详细地址</small>
              {{ shop.address || '—' }}
            </div>
            <div class="span-2">
              <small>店铺介绍</small>
              {{ shop.description || '还没有写介绍' }}
            </div>
            <div>
              <small>营业状态</small>
              {{ SHOP_STATUS[shop.status] ?? '—' }}
            </div>
            <div>
              <small>入驻时间</small>
              {{ shop.settledAt ? formatDateTime(shop.settledAt) : '—' }}
            </div>
          </div>

          <div class="shop-manage-card__foot">
            <el-button size="small" @click="openEdit(shop)">编辑资料</el-button>
            <el-button
              v-if="shop.auditStatus === 1"
              size="small"
              type="primary"
              @click="router.push('/merchant/foods')"
            >
              菜品管理
            </el-button>
            <el-button
              v-if="shop.auditStatus === 1"
              size="small"
              @click="router.push('/merchant/orders')"
            >
              店铺订单
            </el-button>
            <el-button size="small" type="danger" plain @click="remove(shop)">删除店铺</el-button>
          </div>
        </article>
      </div>
    </div>

    <el-dialog
      v-model="formOpen"
      :title="editing ? '编辑店铺资料' : '提交入驻申请'"
      width="640px"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" class="form-grid">
        <el-form-item label="店铺名称" prop="shopName">
          <el-input v-model="form.shopName" maxlength="30" show-word-limit placeholder="如：一食堂窗口" />
        </el-form-item>
        <el-form-item label="所在区域" prop="campusArea">
          <el-input v-model="form.campusArea" maxlength="20" placeholder="如：本部 / 南区" />
        </el-form-item>
        <el-form-item label="详细地址" prop="address" class="span-2">
          <el-input v-model="form.address" maxlength="60" placeholder="如：一食堂 2 楼 3 号窗口" />
        </el-form-item>
        <el-form-item label="联系电话" prop="contactPhone">
          <el-input v-model="form.contactPhone" maxlength="11" placeholder="11 位手机号" />
        </el-form-item>
        <el-form-item label="店铺 Logo 链接">
          <el-input v-model="form.logoUrl" placeholder="https://…（选填）" />
          <ImageUpload biz-type="MERCHANT_LOGO" @uploaded="form.logoUrl = $event" />
        </el-form-item>
        <el-form-item label="营业执照图片链接" class="span-2">
          <el-input v-model="form.licenseImgUrl" placeholder="https://…（选填，可填图片地址或 /uploads/ 路径）" />
          <ImageUpload biz-type="LICENSE" @uploaded="form.licenseImgUrl = $event" />
        </el-form-item>
        <el-form-item label="店铺介绍" class="span-2">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="招牌菜、营业时间、口味特色…"
          />
        </el-form-item>
      </el-form>

      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="提交后由平台管理员审核"
        description="审核通过后，退出重新登录即可切换为商家身份；审核不通过会显示驳回原因。"
      />

      <template #footer>
        <el-button @click="formOpen = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">
          {{ editing ? '保存修改' : '提交申请' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.shop-list-wrap {
  min-height: 200px;
}
</style>
