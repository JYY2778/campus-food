<script setup lang="ts">
import OAuthLogin from '@/components/OAuthLogin.vue';
import { nextTick, onUnmounted, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
import { Check, Lock, Message, Phone, User } from '@element-plus/icons-vue';
import { login as loginApi, register as registerApi, sendRegistrationCode } from '@/api/auth';
import { errText } from '@/api/http';
import { useAuthStore } from '@/stores/auth';
import { homeForRole } from '@/lib/session';

const auth = useAuthStore();
const router = useRouter();
const route = useRoute();

const mode = ref<'login' | 'register'>('login');
const submitting = ref(false);
const loginFormRef = ref<FormInstance>();
const registerFormRef = ref<FormInstance>();

const loginForm = reactive({ username: '', password: '' });
const registerForm = reactive({
  nickname: '',
  phone: '',
  email: '',
  password: '',
  confirm: '',
  code: '',
});

const loginRules: FormRules = {
  username: [{ required: true, message: '请输入手机号或邮箱', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
};

const sendingCode = ref(false);
const resendSeconds = ref(0);
let resendTimer: ReturnType<typeof setInterval>;
onUnmounted(() => clearInterval(resendTimer));

async function requestCode() {
  if (sendingCode.value || resendSeconds.value > 0) return;
  const valid = await registerFormRef.value?.validateField(['phone', 'email']).catch(() => false);
  if (!valid) return;
  sendingCode.value = true;
  try {
    const phone = registerForm.phone.trim();
    const { resendAfter, demo } = await sendRegistrationCode(phone || registerForm.email.trim(), phone ? 'PHONE' : 'EMAIL');
    resendSeconds.value = resendAfter;
    resendTimer = setInterval(() => {
      if (--resendSeconds.value <= 0) clearInterval(resendTimer);
    }, 1000);
    ElMessage.success(demo ? '演示验证码请查看模拟服务器终端' : phone ? '验证码已提交发送，请查看手机短信' : '验证码已提交发送，请查看邮箱');
  } catch (error) {
    ElMessage.error(errText(error));
  } finally {
    sendingCode.value = false;
  }
}

const registerRules: FormRules = {
  code: [
    { required: true, message: '请输入验证码', trigger: 'blur' },
    { pattern: /^\d{6}$/, message: '验证码应为 6 位数字', trigger: 'blur' },
  ],
  nickname: [
    { required: true, message: '请输入昵称', trigger: 'blur' },
    { min: 2, max: 20, message: '昵称 2-20 个字', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码 6-20 位', trigger: 'blur' },
  ],
  confirm: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value && value !== registerForm.password) callback(new Error('两次输入的密码不一致'));
        else callback();
      },
      trigger: 'blur',
    },
  ],
  phone: [
    {
      validator: (_rule, value, callback) => {
        const phone = String(value ?? '').trim();
        if (phone && !/^1[3-9]\d{9}$/.test(phone)) callback(new Error('手机号格式不正确'));
        else if (!phone && !registerForm.email.trim()) callback(new Error('手机号和邮箱至少填一个'));
        else callback();
      },
      trigger: 'blur',
    },
  ],
  email: [
    {
      validator: (_rule, value, callback) => {
        const email = String(value ?? '').trim();
        if (email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) callback(new Error('邮箱格式不正确'));
        else if (!email && !registerForm.phone.trim()) callback(new Error('手机号和邮箱至少填一个'));
        else callback();
      },
      trigger: 'blur',
    },
  ],
};

watch(mode, async (value) => {
  await nextTick();
  if (value === 'login') loginFormRef.value?.clearValidate();
  else registerFormRef.value?.clearValidate();
});

async function submitLogin() {
  const form = loginFormRef.value;
  if (!form || submitting.value) return;
  const valid = await form.validate().catch(() => false);
  if (!valid) return;

  submitting.value = true;
  try {
    const vo = await loginApi({
      username: loginForm.username.trim(),
      password: loginForm.password,
    });
    auth.signIn(vo);
    ElMessage.success(`欢迎回来，${vo.nickname}`);
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '';
    router.replace(redirect.startsWith('/') ? redirect : homeForRole(vo.roleId));
  } catch (error) {
    ElMessage.error(errText(error));
  } finally {
    submitting.value = false;
  }
}

async function submitRegister() {
  const form = registerFormRef.value;
  if (!form || submitting.value) return;
  const valid = await form.validate().catch(() => false);
  if (!valid) return;
  if (registerForm.password !== registerForm.confirm) {
    ElMessage.error('两次输入的密码不一致');
    return;
  }

  submitting.value = true;
  try {
    await registerApi({
      code: registerForm.code.trim(),
      nickname: registerForm.nickname.trim(),
      phone: registerForm.phone.trim() || undefined,
      email: registerForm.email.trim() || undefined,
      password: registerForm.password,
    });
    registerForm.code = '';
    ElMessage.success('注册成功，请用刚才的账号登录');
    loginForm.username = registerForm.phone.trim() || registerForm.email.trim();
    mode.value = 'login';
  } catch (error) {
    ElMessage.error(errText(error));
  } finally {
    submitting.value = false;
  }
}

function switchMode(next: 'login' | 'register') {
  mode.value = next;
}
</script>

<template>
  <div class="auth-page">
    <section class="auth-hero">
      <router-link to="/" class="auth-hero__brand">
        <span class="brand__mark" aria-hidden="true">🍜</span>
        <span class="brand__text">
          <strong>校园食光</strong>
          <small>美食 · 拼单 · 社交</small>
        </span>
      </router-link>

      <div class="auth-hero__content">
        <span class="auth-hero__eyebrow">CAMPUS FOOD · 校园美食</span>
        <h1 class="auth-hero__title">
          把校园里的<br />
          <em>好味道</em>都吃一遍
        </h1>
        <p class="auth-hero__sub">
          按食堂、商圈和口味找美食，看看同学们的真实评价，再约上几个人一起拼单。登录后还能收藏、下单、加好友。
        </p>
        <ul class="auth-points">
          <li><el-icon><Check /></el-icon>按分类、区域、关键词快速找到想吃的</li>
          <li><el-icon><Check /></el-icon>基于浏览与评价的个性化推荐</li>
          <li><el-icon><Check /></el-icon>拼单约饭、好友私聊，一起吃更香</li>
        </ul>
      </div>

      <div class="auth-hero__art" aria-hidden="true">
        <span class="auth-bowl auth-bowl--1">🍜</span>
        <span class="auth-bowl auth-bowl--2">🧋</span>
        <span class="auth-bowl auth-bowl--3">🍰</span>
      </div>

      <p class="auth-hero__foot">课程设计 · 校园美食智能推荐与社交平台</p>
    </section>

    <section class="auth-panel">
      <div class="auth-card">
        <div class="auth-card__head">
          <h2>{{ mode === 'login' ? '欢迎回来' : '加入校园食光' }}</h2>
          <p>{{ mode === 'login' ? '登录后继续你的觅食之旅' : '注册后就是一个学生账号，开吃吧' }}</p>
        </div>

        <OAuthLogin v-if="mode === 'login'" />
        <div class="auth-switch">
          <button type="button" :class="{ 'is-active': mode === 'login' }" @click="switchMode('login')">
            登录
          </button>
          <button type="button" :class="{ 'is-active': mode === 'register' }" @click="switchMode('register')">
            注册
          </button>
        </div>

        <el-form
          v-show="mode === 'login'"
          ref="loginFormRef"
          :model="loginForm"
          :rules="loginRules"
          label-position="top"
          @submit.prevent="submitLogin"
        >
          <el-form-item label="账号" prop="username">
            <el-input
              v-model="loginForm.username"
              size="large"
              placeholder="手机号或邮箱"
              :prefix-icon="User"
              autocomplete="username"
            />
          </el-form-item>
          <el-form-item label="密码" prop="password">
            <el-input
              v-model="loginForm.password"
              type="password"
              size="large"
              show-password
              placeholder="请输入密码"
              :prefix-icon="Lock"
              autocomplete="current-password"
              @keyup.enter="submitLogin"
            />
          </el-form-item>
          <el-button type="primary" native-type="submit" class="auth-submit" :loading="submitting">
            登录
          </el-button>
        </el-form>

        <el-form
          v-show="mode === 'register'"
          ref="registerFormRef"
          :model="registerForm"
          :rules="registerRules"
          label-position="top"
          @submit.prevent="submitRegister"
        >
          <el-form-item label="昵称" prop="nickname">
            <el-input
              v-model="registerForm.nickname"
              size="large"
              placeholder="同学们怎么称呼你"
              :prefix-icon="User"
            />
          </el-form-item>
          <el-form-item label="手机号" prop="phone">
            <el-input
              v-model="registerForm.phone"
              size="large"
              placeholder="手机号、邮箱至少填一个"
              :prefix-icon="Phone"
              maxlength="11"
            />
          </el-form-item>
          <el-form-item label="邮箱" prop="email">
            <el-input
              v-model="registerForm.email"
              size="large"
              placeholder="选填，可用于登录"
              :prefix-icon="Message"
            />
          </el-form-item>
          <el-form-item label="验证码" prop="code">
            <el-input v-model.trim="registerForm.code" placeholder="6 位验证码" maxlength="6" inputmode="numeric" autocomplete="one-time-code">
              <template #append>
                <el-button :loading="sendingCode" :disabled="resendSeconds > 0" @click="requestCode">
                  {{ resendSeconds > 0 ? resendSeconds + ' 秒后重试' : '获取验证码' }}
                </el-button>
              </template>
            </el-input>
          </el-form-item>
          <el-form-item label="密码" prop="password">
            <el-input
              v-model="registerForm.password"
              type="password"
              size="large"
              show-password
              placeholder="6-20 位"
              :prefix-icon="Lock"
              autocomplete="new-password"
            />
          </el-form-item>
          <el-form-item label="确认密码" prop="confirm">
            <el-input
              v-model="registerForm.confirm"
              type="password"
              size="large"
              show-password
              placeholder="再输一次"
              :prefix-icon="Lock"
              autocomplete="new-password"
              @keyup.enter="submitRegister"
            />
          </el-form-item>
          <el-button type="primary" native-type="submit" class="auth-submit" :loading="submitting">
            注册并开始探索
          </el-button>
        </el-form>

        <p class="auth-note">
          <strong>角色说明：</strong>注册后默认为学生；想开店的商家在「商家入驻」提交申请，管理员审核通过后重新登录，就会进入商家工作台。
        </p>

        <p class="auth-foot">
          <router-link to="/">先随便逛逛 →</router-link>
        </p>
      </div>
    </section>
  </div>
</template>
