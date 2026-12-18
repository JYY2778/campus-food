import { http } from './http';
import type {
  AdminStatsDashboardVO,
  Merchant,
  MerchantCreateDTO,
  PageVO,
  UserListVO,
} from '@/types';

export async function getPendingMerchants(): Promise<Merchant[]> {
  const { data } = await http.get<Merchant[]>('/admin/merchants/pending');
  return data;
}

export async function createMerchant(dto: MerchantCreateDTO): Promise<Merchant> {
  const { data } = await http.post<Merchant>('/admin/merchants', dto);
  return data;
}

export async function approveMerchant(id: number, auditRemark?: string): Promise<Merchant> {
  const { data } = await http.put<Merchant>(`/admin/merchants/${id}/approve`, null, {
    params: auditRemark ? { auditRemark } : undefined,
  });
  return data;
}

export async function rejectMerchant(id: number, reason: string): Promise<Merchant> {
  const { data } = await http.put<Merchant>(`/admin/merchants/${id}/reject`, { reason });
  return data;
}

export async function listUsers(params: {
  keyword?: string;
  status?: number;
  page?: number;
  size?: number;
}): Promise<PageVO<UserListVO>> {
  const { data } = await http.get<PageVO<UserListVO>>('/admin/users', { params });
  return data;
}

export async function getStatsDashboard(params: {
  from?: string;
  to?: string;
}): Promise<AdminStatsDashboardVO> {
  const { data } = await http.get<AdminStatsDashboardVO>('/admin/stats/dashboard', { params });
  return data;
}
