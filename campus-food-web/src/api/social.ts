import { http } from './http';
import type {
  BlacklistItemVO,
  BlockResultVO,
  ChatMessagePageVO,
  ChatMessageVO,
  ChatSessionVO,
  CreateSessionDTO,
  FriendRequestVo,
  FriendVo,
  SendMessageDTO,
} from '@/types';

/** 发好友申请 */
export async function sendFriendRequest(dto: {
  toUserId: number;
  message?: string;
}): Promise<FriendRequestVo> {
  const { data } = await http.post<FriendRequestVo>('/social/sendFriendRequest', dto);
  return data;
}

/** 同意 / 拒绝好友申请，status 只能 1 或 2 */
export async function handleFriendRequest(dto: {
  id: number;
  status: 1 | 2;
}): Promise<FriendRequestVo> {
  const { data } = await http.post<FriendRequestVo>('/social/handleFriendRequest', dto);
  return data;
}

export async function getFriends(): Promise<FriendVo[]> {
  const { data } = await http.get<FriendVo[]>('/social/friends');
  return data;
}

export async function getFriendRequests(): Promise<FriendRequestVo[]> {
  const { data } = await http.get<FriendRequestVo[]>('/social/friend-requests/inbox');
  return data;
}

export async function deleteFriend(friendId: number): Promise<void> {
  await http.post(`/social/friends/${friendId}/delete`);
}

/** 打开会话：sessionType 1 私聊 / 2 群聊 */
export async function createSession(dto: CreateSessionDTO): Promise<ChatSessionVO> {
  const { data } = await http.post<ChatSessionVO>('/social/sessions', dto);
  return data;
}

/** 当前用户的会话列表（私聊 + 群聊），按最后消息时间倒序 */
export async function listSessions(): Promise<ChatSessionVO[]> {
  const { data } = await http.get<ChatSessionVO[]>('/social/sessions');
  return data;
}

export async function getMessages(
  sessionId: number,
  params: { beforeMsgId?: string; size?: number } = {},
): Promise<ChatMessagePageVO> {
  const { data } = await http.get<ChatMessagePageVO>(`/social/sessions/${sessionId}/messages`, {
    params,
  });
  return data;
}

export async function sendMessage(
  sessionId: number,
  dto: SendMessageDTO,
): Promise<ChatMessageVO> {
  const { data } = await http.post<ChatMessageVO>(`/social/sessions/${sessionId}/messages`, dto);
  return data;
}

export async function markSessionRead(sessionId: number): Promise<void> {
  await http.post(`/social/sessions/${sessionId}/read`);
}

export async function recallMessage(sessionId: number, msgId: string): Promise<void> {
  await http.post(`/social/sessions/${sessionId}/messages/${msgId}/recall`);
}

export async function getUnreadCount(): Promise<number> {
  const { data } = await http.get<number>('/social/unread-count');
  return data;
}

export interface PeerUnreadVO {
  sessionId: number;
  peerUserId: number;
  unreadCount: number;
}

export async function getUnreadByPeer(): Promise<PeerUnreadVO[]> {
  const { data } = await http.get<PeerUnreadVO[]>('/social/unread-by-peer');
  return data;
}

export async function blockUser(userId: number): Promise<BlockResultVO> {
  const { data } = await http.post<BlockResultVO>('/social/blacklist', { userId });
  return data;
}

export async function unblockUser(userId: number): Promise<void> {
  await http.delete(`/social/blacklist/${userId}`);
}

export async function getBlacklist(): Promise<BlacklistItemVO[]> {
  const { data } = await http.get<BlacklistItemVO[]>('/social/blacklist');
  return data;
}
