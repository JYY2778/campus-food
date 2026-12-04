import { http } from './http';
import type {
  CreateReviewDTO,
  FoodCategoryVO,
  FoodItemVO,
  FoodRecommendVO,
  FoodReviewVO,
  PageVO,
} from '@/types';

export async function getCategories(): Promise<FoodCategoryVO[]> {
  const { data } = await http.get<FoodCategoryVO[]>('/food/categories');
  return data;
}

export async function listFoods(params: {
  merchantId?: number;
  categoryId?: number;
  campusArea?: string;
  page?: number;
  size?: number;
}): Promise<PageVO<FoodItemVO>> {
  const { data } = await http.get<PageVO<FoodItemVO>>('/food/list', { params });
  return data;
}

export async function searchFoods(params: {
  keyword: string;
  page?: number;
  size?: number;
}): Promise<PageVO<FoodItemVO>> {
  const { data } = await http.get<PageVO<FoodItemVO>>('/food/search', { params });
  return data;
}

export async function getFood(id: number): Promise<FoodItemVO> {
  const { data } = await http.get<FoodItemVO>(`/food/${id}`);
  return data;
}

export async function getRecommend(limit = 8): Promise<FoodRecommendVO[]> {
  const { data } = await http.get<FoodRecommendVO[]>('/food/recommend', { params: { limit } });
  return data;
}

export async function listReviews(
  foodId: number,
  params: { page?: number; size?: number } = {},
): Promise<PageVO<FoodReviewVO> | FoodReviewVO[]> {
  const { data } = await http.get<PageVO<FoodReviewVO> | FoodReviewVO[]>(
    `/food/${foodId}/reviews`,
    { params },
  );
  return data;
}

export async function createReview(foodId: number, dto: CreateReviewDTO): Promise<FoodReviewVO> {
  const { data } = await http.post<FoodReviewVO>(`/food/${foodId}/reviews`, dto);
  return data;
}
