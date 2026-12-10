import { computed, ref } from 'vue';
import { defineStore } from 'pinia';
import type { LoginVO } from '@/types';
import { clearSession, loadSession, saveSession, type SessionUser } from '@/lib/session';

export const useAuthStore = defineStore('auth', () => {
  const user = ref<SessionUser | null>(loadSession());
  const isLoggedIn = computed(() => Boolean(user.value));

  function signIn(vo: LoginVO) {
    saveSession(vo);
    user.value = loadSession();
  }

  function signOut() {
    clearSession();
    user.value = null;
  }

  /** 改完昵称 / 头像后同步顶栏 / 侧栏展示；审核通过后也可用来刷新 roleId */
  function patchUser(partial: Partial<Pick<SessionUser, 'nickname' | 'avatarUrl' | 'roleId'>>) {
    if (!user.value) return;
    const next = { ...user.value, ...partial };
    localStorage.setItem(
      'campus_food_user',
      JSON.stringify({
        id: next.id,
        nickname: next.nickname,
        avatarUrl: next.avatarUrl ?? null,
        roleId: next.roleId,
      }),
    );
    user.value = next;
  }

  return { user, isLoggedIn, signIn, signOut, patchUser };
});
