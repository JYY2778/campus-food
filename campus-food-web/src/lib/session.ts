import type { LoginVO } from '@/types';

const TOKEN_KEY = 'campus_food_token';
const USER_KEY = 'campus_food_user';

export interface SessionUser {
  id: number;
  nickname: string;
  avatarUrl?: string | null;
  roleId: number;
  token: string;
}

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

export function saveSession(vo: LoginVO): void {
  localStorage.setItem(TOKEN_KEY, vo.token);
  localStorage.setItem(
    USER_KEY,
    JSON.stringify({ id: vo.id, nickname: vo.nickname, avatarUrl: vo.avatarUrl ?? null, roleId: vo.roleId }),
  );
}

export function loadSession(): SessionUser | null {
  const token = localStorage.getItem(TOKEN_KEY);
  const raw = localStorage.getItem(USER_KEY);
  if (!token || !raw) return null;
  try {
    const user = JSON.parse(raw) as Omit<SessionUser, 'token'>;
    if (typeof user.id !== 'number' || typeof user.roleId !== 'number') return null;
    return { ...user, token };
  } catch {
    return null;
  }
}

export function clearSession(): void {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
}

export const ROLE = {
  STUDENT: 1,
  MERCHANT: 2,
  ADMIN: 3,
} as const;

export const ROLE_LABEL: Record<number, string> = {
  1: '学生',
  2: '商家',
  3: '管理员',
};

/** 登录后各角色的默认落地页 */
export function homeForRole(roleId: number): string {
  if (roleId === ROLE.MERCHANT) return '/merchant';
  if (roleId === ROLE.ADMIN) return '/admin/merchants';
  return '/';
}
