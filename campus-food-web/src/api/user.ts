import { http } from './http';
import type {
  AddFavoritiesDTO,
  AddFeedDTO,
  DeleteFavoritiesDTO,
  FavoriteAddVO,
  FavoritiesVO,
  InboxMessageVO,
  FeedPublishVO,
  FeedVO,
  PageVO,
  ReminderDTO,
  RemindVO,
  UpdateProfileDTO,
  UserProfileVO,
} from '@/types';

export async function favoriteStatus(targetType: 1 | 2, targetId: number) {
  return (await http.get<boolean>('/user/favorites/status', { params: { targetType, targetId } })).data;
}

export async function getProfile(): Promise<UserProfileVO> {
  const { data } = await http.get<UserProfileVO>('/user/profile');
  return data;
}

export async function updateProfile(dto: UpdateProfileDTO): Promise<UserProfileVO> {
  const { data } = await http.put<UserProfileVO>('/user/profile', dto);
  return data;
}

export async function listFavorites(params: {
  targetType?: 1 | 2;
  page?: number;
  size?: number;
}): Promise<PageVO<FavoritiesVO>> {
  const { data } = await http.get<PageVO<FavoritiesVO>>('/user/favorites', { params });
  return data;
}

export async function addFavorite(dto: AddFavoritiesDTO): Promise<FavoriteAddVO> {
  const { data } = await http.post<FavoriteAddVO>('/user/favorites', dto);
  return data;
}

export async function removeFavorite(dto: DeleteFavoritiesDTO): Promise<FavoriteAddVO> {
  const { data } = await http.delete<FavoriteAddVO>('/user/favorites', { data: dto });
  return data;
}

export async function getReminders(): Promise<RemindVO[]> {
  const { data } = await http.get<RemindVO[]>('/user/reminders');
  return data;
}

export async function updateReminder(dto: ReminderDTO): Promise<RemindVO> {
  const { data } = await http.put<RemindVO>('/user/reminders', dto);
  return data;
}

export async function listInbox(params: {
  msgType?: string;
  unreadOnly?: boolean;
  page?: number;
  size?: number;
}): Promise<PageVO<InboxMessageVO>> {
  const { data } = await http.get<PageVO<InboxMessageVO>>('/user/inbox', { params });
  return data;
}

export async function getInboxUnreadCount(): Promise<number> {
  const { data } = await http.get<number>('/user/inbox/unread-count');
  return data;
}

export async function markInboxRead(id: number): Promise<void> {
  await http.put(`/user/inbox/${id}/read`);
}

export async function markAllInboxRead(): Promise<void> {
  await http.put('/user/inbox/read-all');
}

export async function listFeeds(params: { page?: number; size?: number }): Promise<PageVO<FeedVO>> {
  const { data } = await http.get<PageVO<FeedVO>>('/user/feeds', { params });
  return data;
}

export async function addFeed(dto: AddFeedDTO): Promise<FeedPublishVO> {
  const { data } = await http.post<FeedPublishVO>('/user/feeds', dto);
  return data;
}

export async function deleteFeed(feedId: number): Promise<void> {
  await http.delete(`/user/feeds/${feedId}`);
}
