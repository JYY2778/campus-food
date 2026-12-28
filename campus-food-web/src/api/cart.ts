import { http } from './http';

export interface CartItemVO {
  foodId: number;
  merchantId: number;
  shopName: string;
  campusArea: string | null;
  name: string;
  price: number;
  coverUrl: string | null;
  stock: number;
  quantity: number;
  available: boolean;
  /** 库存不足：购物车数量大于当前库存，需减少数量后才能结算 */
  stockInsufficient: boolean;
  unavailableReason: string | null;
}

export async function fetchCart(): Promise<CartItemVO[]> {
  const { data } = await http.get<CartItemVO[]>('/order/cart');
  return data;
}

export async function addCartItem(payload: {
  foodId: number;
  quantity?: number;
}): Promise<CartItemVO> {
  const { data } = await http.post<CartItemVO>('/order/cart', payload);
  return data;
}

export async function updateCartQuantity(foodId: number, quantity: number): Promise<CartItemVO> {
  const { data } = await http.put<CartItemVO>(`/order/cart/${foodId}`, { quantity });
  return data;
}

export async function removeCartItem(foodId: number): Promise<void> {
  await http.delete(`/order/cart/${foodId}`);
}

export async function clearCart(merchantId?: number): Promise<void> {
  await http.delete('/order/cart', { params: merchantId == null ? undefined : { merchantId } });
}
