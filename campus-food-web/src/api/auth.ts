import { http } from './http';
import type { LoginDTO, LoginVO, RegisterDTO, RegisterVO } from '@/types';

export async function sendRegistrationCode(target: string, targetType: 'PHONE' | 'EMAIL') {
  const { data } = await http.post<{ expireIn: number; resendAfter: number; demo?: boolean }>('/auth/code', {
    target, targetType, scene: 'REGISTER',
  });
  return data;
}

export async function register(dto: RegisterDTO): Promise<RegisterVO> {
  const { data } = await http.post<RegisterVO>('/auth/register', dto);
  return data;
}

export async function login(dto: LoginDTO): Promise<LoginVO> {
  const { data } = await http.post<LoginVO>('/auth/login', dto);
  return data;
}
