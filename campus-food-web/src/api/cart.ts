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
  unavailableReason: string | null;
}

export async function fetchCart(): Promise<CartItemVO[]> {
  const { data } = await http.get<CartItemVO[]>('/order/cart');
  return data;
}

export async function fetchCartCount(): Promise<number> {
  const { data } = await http.get<number>('/order/cart/count');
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