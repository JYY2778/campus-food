<script setup lang="ts">
import { ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { authorize, oauthLogin, type Provider } from '@/api/community';
import { errText } from '@/api/http';
import { useAuthStore } from '@/stores/auth';
import { homeForRole } from '@/lib/session';

const busy = ref(false);
const auth = useAuthStore();
const route = useRoute();
const router = useRouter();
async function login(provider: Provider) {
  busy.value = true;
  try {
    const { url } = await authorize(provider);
    const destination = new URL(url);
    if (destination.hostname !== 'mock.oauth.campus-food.local' || !destination.searchParams.get('state')) {
      throw Error('服务端未返回可用的模拟授权地址');
    }
    const label = provider === 'QQ' ? 'QQ' : '微信';
    try {
      await ElMessageBox.confirm('使用此浏览器的校园食光演示身份登录？', label + '模拟授权', {
        confirmButtonText: '同意授权',
      });
    } catch {
      return;
    }
    const key = 'campus_food_demo_identity_' + provider;
    let identity = localStorage.getItem(key);
    if (!identity) {
      identity = Array.from(crypto.getRandomValues(new Uint8Array(24)), (n) =>
        n.toString(16).padStart(2, '0'),
      ).join('');
      localStorage.setItem(key, identity);
    }
    const session = await oauthLogin(provider, identity);
    auth.signIn(session);
    const next = route.query.redirect;
    await router.replace(
      typeof next === 'string' && next.startsWith('/') && !next.startsWith('//')
        ? next
        : homeForRole(session.roleId),
    );
  } catch (e) {
    ElMessage.error(errText(e));
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <div>
    <el-button :disabled="busy" @click="login('WECHAT')">微信模拟登录</el-button
    ><el-button :disabled="busy" @click="login('QQ')">QQ 模拟登录</el-button>
  </div>
</template>
