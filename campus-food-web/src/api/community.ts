import { http } from './http';
import type { FeedVO, LoginVO, PageVO } from '@/types';

export interface Notice {
  id: number;
  title: string;
  content: string;
  publishStatus: number;
}
export interface Banner {
  id: number;
  title: string;
  imageUrl: string;
  linkType: string;
  linkId?: number;
  linkUrl?: string;
}
export interface CampaignForm {
  title: string;
  campaignType: string;
  ruleJson: string;
  startAt: string;
  endAt: string;
}
export interface Campaign extends CampaignForm {
  id: number;
  shopName: string;
  status: number;
  participantCnt: number;
  orderCnt: number;
  salesAmount: number;
}
export interface Audit {
  id: number;
  contentType: string;
  title: string;
  snapshot: string;
  auditStatus: number;
  auditRemark?: string;
}
export interface Stats {
  userCount: number;
  merchantCount: number;
  orderCount: number;
  payAmount: number;
}
export interface Reply {
  id: number;
  nickname: string;
  content: string;
  fromMerchant: number;
}
export interface PublicProfile {
  id: number;
  nickname: string;
  avatarUrl?: string;
  school?: string;
  major?: string;
  bio?: string;
  gender?: number;
  tasteTags?: string | null;
  dislikeIngredients?: string | null;
  privacyFeed?: number;
  createdAt?: string;
}
export interface FriendPost {
  feedId: number;
  userId: number;
  nickname: string;
  avatarUrl?: string | null;
  content: string;
  images: string[];
  createdAt: string;
}
export type Provider = 'WECHAT' | 'QQ';

export async function banners() {
  return (await http.get<Banner[]>('/food/banners')).data;
}
export async function notices() {
  return (await http.get<Notice[]>('/user/notices')).data;
}
export async function campaigns() {
  return (await http.get<Campaign[]>('/food/campaigns')).data;
}
export async function publicProfile(id: number) {
  return (await http.get<PublicProfile>(`/user/${id}/public`)).data;
}
export async function publicFeeds(id: number, page: number, size = 5) {
  return (await http.get<PageVO<FeedVO>>(`/user/${id}/feeds`, { params: { page, size } })).data;
}
export async function friendPosts(page: number) {
  return (await http.get<PageVO<FriendPost>>('/social/feeds', { params: { page, size: 10 } })).data;
}
export async function likeReview(id: number) {
  return (await http.post<{ liked: boolean; likeCount: number }>(`/food/reviews/${id}/like`)).data;
}
export async function replies(id: number) {
  return (await http.get<Reply[]>(`/food/reviews/${id}/replies`)).data;
}
export async function reply(id: number, content: string) {
  await http.post(`/food/reviews/${id}/replies`, { content });
}
export async function merchantReply(foodId: number, id: number, content: string) {
  await http.post(`/merchant/foods/${foodId}/reviews/${id}/reply`, { content });
}
export async function upload(file: File, bizType: string) {
  const form = new FormData();
  form.append('file', file);
  form.append('bizType', bizType);
  return (
    await http.post<{ url: string }>('/user/upload', form, {
      headers: { 'Content-Type': 'multipart/form-data' },
    })
  ).data.url;
}
export async function authorize(provider: Provider) {
  return (await http.get<{ url: string }>(`/auth/oauth/${provider}/url`)).data;
}
export async function oauthLogin(provider: Provider, code: string) {
  return (await http.post<LoginVO>(`/auth/oauth/${provider}/callback`, { code })).data;
}
export async function myCampaigns() {
  return (await http.get<Campaign[]>('/merchant/campaigns')).data;
}
export async function createCampaign(form: CampaignForm) {
  await http.post('/merchant/campaigns', form);
}
export async function updateCampaign(id: number, form: CampaignForm) {
  await http.put(`/merchant/campaigns/${id}`, form);
}
export async function offlineCampaign(id: number) {
  await http.post(`/merchant/campaigns/${id}/offline`);
}
export async function adminNotices() {
  return (await http.get<Notice[]>('/admin/notices')).data;
}
export async function saveNotice(title: string, content: string, publishStatus: number) {
  await http.post('/admin/notices', { title, content, publishStatus });
}
export async function audits(page: number) {
  return (await http.get<PageVO<Audit>>('/admin/contents', { params: { page, size: 10 } })).data;
}
export async function audit(id: number, auditStatus: number, reason: string) {
  await http.put(`/admin/contents/${id}`, { auditStatus, reason });
}
export async function setUserStatus(id: number, status: number, reason: string) {
  await http.put(`/admin/users/${id}/status`, { status, reason });
}
export async function stats() {
  return (await http.get<Stats>('/admin/stats/overview')).data;
}
export async function exportStats(from: string, to: string) {
  return (await http.get<Blob>('/admin/stats/daily/export', { params: { from, to }, responseType: 'blob' }))
    .data;
}
