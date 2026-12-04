import { http } from './http';
import type {
  FoodItemVO,
  FoodReviewVO,
  Merchant,
  MerchantCreateDTO,
  MerchantFoodSaveDTO,
  MerchantQueryDTO,
  PageVO,
} from '@/types';

/** 用户端：营业中的店铺 */
export async function listMerchants(): Promise<Merchant[]> {
  const { data } = await http.get<Merchant[]>('/merchant/list');
  return data;
}

export async function getMerchant(id: number): Promise<Merchant | null> {
  const { data } = await http.get<Merchant | null>(`/merchant/get/${id}`);
  return data;
}

/** 店主：我的店铺（含待审、驳回） */
export async function getMyMerchants(): Promise<Merchant[]> {
  const { data } = await http.get<Merchant[]>('/merchant/mine');
  return data;
}

/** 提交入驻；返回影响行数（数字） */
export async function applyMerchant(
  dto: Omit<MerchantCreateDTO, 'ownerUserId'>,
): Promise<number> {
  const { data } = await http.post<number>('/merchant/insert', dto);
  return data;
}

/** 改自己的店；必须带 id，返回影响行数 */
export async function updateMerchant(
  dto: Partial<Merchant> & { id: number },
): Promise<number> {
  const { data } = await http.put<number>('/merchant/update', dto);
  return data;
}

export async function deleteMerchant(id: number): Promise<number> {
  const { data } = await http.put<number>(`/merchant/delete/${id}`);
  return data;
}

/** 条件筛店：分页字段叫 pageNum / pageSize，返回数组 */
export async function listMerchantsByCondition(dto: MerchantQueryDTO): Promise<Merchant[]> {
  const { data } = await http.post<Merchant[]>('/merchant/listByCondition', dto);
  return data;
}

export async function saveFood(dto: MerchantFoodSaveDTO): Promise<number> {
  const { data } = await http.post<number>('/merchant/foods/save', dto);
  return data;
}

export async function updateFood(id: number, dto: MerchantFoodSaveDTO): Promise<void> {
  await http.put(`/merchant/foods/update/${id}`, dto);
}

export async function deleteFood(id: number): Promise<void> {
  await http.put(`/merchant/foods/delete/${id}`);
}

export async function onshelfFood(id: number): Promise<void> {
  await http.put(`/merchant/foods/onshelf/${id}`);
}

export async function offshelfFood(id: number): Promise<void> {
  await http.put(`/merchant/foods/offshelf/${id}`);
}

export async function getMyFoods(params: {
  page?: number;
  size?: number;
  status?: number;
  categoryId?: number;
  merchantId?: number;
}): Promise<PageVO<FoodItemVO>> {
  const { data } = await http.get<PageVO<FoodItemVO>>('/merchant/foods/mine', { params });
  return data;
}

export async function getMyFood(id: number): Promise<FoodItemVO> {
  const { data } = await http.get<FoodItemVO>(`/merchant/foods/${id}`);
  return data;
}

export async function getFoodReviews(
  id: number,
  params: { page?: number; size?: number } = {},
): Promise<PageVO<FoodReviewVO> | FoodReviewVO[]> {
  const { data } = await http.get<PageVO<FoodReviewVO> | FoodReviewVO[]>(
    `/merchant/foods/${id}/reviews`,
    { params },
  );
  return data;
}
