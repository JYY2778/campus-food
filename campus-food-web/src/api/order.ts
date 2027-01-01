import { http } from './http';
import type {
  MerchantOrderStatsVO,
  OrderDetailVO,
  OrderPlaceVO,
  OrderSummaryVO,
  PageVO,
  PlaceOrderDTO,
} from '@/types';

export async function placeOrder(dto: PlaceOrderDTO): Promise<OrderPlaceVO> {
  const { data } = await http.post<OrderPlaceVO>('/order/orders', dto);
  return data;
}

export async function listOrders(params: {
  status?: string;
  page?: number;
  size?: number;
}): Promise<PageVO<OrderSummaryVO>> {
  const { data } = await http.get<PageVO<OrderSummaryVO>>('/order/orders', { params });
  return data;
}

export async function getOrder(orderId: number): Promise<OrderDetailVO> {
  const { data } = await http.get<OrderDetailVO>(`/order/orders/${orderId}`);
  return data;
}

export async function listMerchantOrders(params: {
  status?: string;
  page?: number;
  size?: number;
}): Promise<PageVO<OrderSummaryVO>> {
  const { data } = await http.get<PageVO<OrderSummaryVO>>('/order/merchant/orders', { params });
  return data;
}

export async function getMerchantOrderStats(params: {
  from?: string;
  to?: string;
}): Promise<MerchantOrderStatsVO> {
  const { data } = await http.get<MerchantOrderStatsVO>('/order/merchant/orders/stats', { params });
  return data;
}

export async function acceptOrder(orderId: number): Promise<void> {
  await http.post(`/order/merchant/orders/${orderId}/accept`);
}

export async function cancelOrder(orderId: number, reason?: string): Promise<void> {
  await http.post(`/order/merchant/orders/${orderId}/cancel`, reason ? { reason } : undefined);
}

export async function deliverOrder(orderId: number): Promise<void> {
  await http.post(`/order/merchant/orders/${orderId}/deliver`);
}

export async function completeOrder(orderId: number): Promise<void> {
  await http.post(`/order/merchant/orders/${orderId}/complete`);
}
