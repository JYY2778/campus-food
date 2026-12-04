<script setup lang="ts">
import { ref } from 'vue';
import { ElMessage } from 'element-plus';
import { likeReview, merchantReply, replies, reply, type Reply } from '@/api/community';
import { errText } from '@/api/http';
import { useAuthStore } from '@/stores/auth';
const props = defineProps<{ id: number; foodId: number; count: number; merchant?: boolean }>();
const emit = defineEmits<{ count: [number] }>();
const auth = useAuthStore();
const open = ref(false);
const busy = ref(false);
const draft = ref('');
const rows = ref<Reply[]>([]);
async function toggle() {
  if (open.value) {
    open.value = false;
    return;
  }
  busy.value = true;
  try {
    rows.value = await replies(props.id);
    open.value = true;
  } catch (e) {
    ElMessage.error(errText(e));
  } finally {
    busy.value = false;
  }
}
async function like() {
  busy.value = true;
  try {
    const result = await likeReview(props.id);
    emit('count', result.likeCount);
    ElMessage.success(result.liked ? '已点赞' : '已取消点赞');
  } catch (e) {
    ElMessage.error(errText(e));
  } finally {
    busy.value = false;
  }
}
async function submit() {
  if (busy.value || !draft.value.trim()) return;
  busy.value = true;
  try {
    if (props.merchant) await merchantReply(props.foodId, props.id, draft.value.trim());
    else await reply(props.id, draft.value.trim());
    draft.value = '';
    rows.value = await replies(props.id);
  } catch (e) {
    ElMessage.error(errText(e));
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <div>
    <el-button v-if="!merchant" link :disabled="busy || !auth.user" @click="like">点赞 {{ count }}</el-button>
    <el-button link :disabled="busy" @click="toggle">{{ open ? '收起回复' : '查看回复' }}</el-button>
    <section v-if="open">
      <p v-for="row in rows" :key="row.id">
        <strong>{{ row.fromMerchant ? '商家' : row.nickname }}</strong> · {{ row.content }}
      </p>
      <p v-if="!rows.length" class="muted">暂无回复</p>
      <form v-if="auth.user" @submit.prevent="submit">
        <el-input
          v-model="draft"
          maxlength="1000"
          :placeholder="merchant ? '填写商家回复' : '回复这条评价'"
        /><el-button native-type="submit" :loading="busy" :disabled="!draft.trim()">提交回复</el-button>
      </form>
    </section>
  </div>
</template>
