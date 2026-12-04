<script setup lang="ts">
import { ref } from 'vue';
import { ElMessage } from 'element-plus';
import { upload } from '@/api/community';
import { errText } from '@/api/http';
const props = defineProps<{ bizType: string }>();
const emit = defineEmits<{ uploaded: [string] }>();
const busy = ref(false);
async function pick(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  if (!file) return;
  input.value = '';
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.warning('图片不能超过 5 MB');
    return;
  }
  busy.value = true;
  try {
    emit('uploaded', await upload(file, props.bizType));
    ElMessage.success('图片已上传');
  } catch (e) {
    ElMessage.error(errText(e));
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <label class="image-picker"
    >{{ busy ? '正在上传…' : '选择图片上传'
    }}<input type="file" :disabled="busy" accept="image/jpeg,image/png,image/webp,image/gif" @change="pick"
  /></label>
</template>
<style scoped>
.image-picker {
  position: relative;
  display: inline-flex;
  cursor: pointer;
  color: var(--el-color-primary);
  padding: 4px 0;
}
.image-picker input {
  position: absolute;
  inset: 0;
  opacity: 0;
  width: 100%;
  cursor: pointer;
}
.image-picker:focus-within {
  outline: 2px solid currentColor;
}
</style>
