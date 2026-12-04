import { http } from './http';
import type {
  CancelMealActivityDTO,
  CreateMealActivityDTO,
  MealActivityCreateVO,
  MealActivityMemberVO,
  MealActivityVO,
  MealCancelResultVO,
  MealFeedbackCreateVO,
  MealFeedbackVO,
  MealJoinResultVO,
  MealRemoveResultVO,
  PageVO,
  SubmitMealFeedbackDTO,
} from '@/types';

export async function listMealActivities(params: {
  status?: number;
  foodType?: string;
  mine?: boolean;
  joined?: boolean;
  page?: number;
  size?: number;
}): Promise<PageVO<MealActivityVO>> {
  const { data } = await http.get<PageVO<MealActivityVO>>('/social/meal-activities', { params });
  return data;
}

export async function createMealActivity(
  dto: CreateMealActivityDTO,
): Promise<MealActivityCreateVO> {
  const { data } = await http.post<MealActivityCreateVO>('/social/meal-activities', dto);
  return data;
}

export async function getMealActivity(id: number): Promise<MealActivityVO> {
  const { data } = await http.get<MealActivityVO>(`/social/meal-activities/${id}`);
  return data;
}

export async function joinMealActivity(id: number): Promise<MealJoinResultVO> {
  const { data } = await http.post<MealJoinResultVO>(`/social/meal-activities/${id}/join`);
  return data;
}

export async function quitMealActivity(id: number): Promise<MealJoinResultVO> {
  const { data } = await http.post<MealJoinResultVO>(`/social/meal-activities/${id}/quit`);
  return data;
}

export async function getMealMembers(id: number): Promise<MealActivityMemberVO[]> {
  const { data } = await http.get<MealActivityMemberVO[]>(`/social/meal-activities/${id}/members`);
  return data;
}

export async function removeMealMember(
  activityId: number,
  userId: number,
): Promise<MealRemoveResultVO> {
  const { data } = await http.delete<MealRemoveResultVO>(
    `/social/meal-activities/${activityId}/members/${userId}`,
  );
  return data;
}

export async function cancelMealActivity(
  id: number,
  dto: CancelMealActivityDTO,
): Promise<MealCancelResultVO> {
  const { data } = await http.post<MealCancelResultVO>(
    `/social/meal-activities/${id}/cancel`,
    dto,
  );
  return data;
}

export async function submitMealFeedback(
  id: number,
  dto: SubmitMealFeedbackDTO,
): Promise<MealFeedbackCreateVO> {
  const { data } = await http.post<MealFeedbackCreateVO>(
    `/social/meal-activities/${id}/feedback`,
    dto,
  );
  return data;
}

export async function getMealFeedback(id: number): Promise<MealFeedbackVO[]> {
  const { data } = await http.get<MealFeedbackVO[]>(`/social/meal-activities/${id}/feedback`);
  return data;
}
