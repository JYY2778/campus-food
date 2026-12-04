<script setup lang="ts">
import { onMounted, onUnmounted } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { useAuthStore } from '@/stores/auth';

const router = useRouter();
const auth = useAuthStore();

function onUnauthorized() {
  auth.signOut();
  ElMessage.error('登录已过期，请重新登录');
  const current = router.currentRoute.value;
  if (current.name !== 'login') {
    router.replace({ name: 'login', query: { redirect: current.fullPath } });
  }
}

onMounted(() => window.addEventListener('campus:unauthorized', onUnauthorized));
onUnmounted(() => window.removeEventListener('campus:unauthorized', onUnauthorized));
</script>

<template>
  <router-view />
</template>
