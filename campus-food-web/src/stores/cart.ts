import { computed, ref, watch } from 'vue';
import { defineStore } from 'pinia';
import { useAuthStore } from '@/stores/auth';
import {
  addCartItem,
  clearCart,
  fetchCart,
  removeCartItem,
  updateCartQuantity,
  type CartItemVO,
} from '@/api/cart';

export type CartItem = CartItemVO;

export const useCartStore = defineStore('cart', () => {
  const auth = useAuthStore();
  const items = ref<CartItem[]>([]);
  const loading = ref(false);
  const loaded = ref(false);
  const error = ref<unknown>();
  let watchedSession: string | null | undefined;

  async function refresh() {
    if (!auth.user) {
      items.value = [];
      loaded.value = true;
      return;
    }
    loading.value = true;
    error.value = undefined;
    try {
      items.value = await fetchCart();
    } catch (err) {
      error.value = err;
      throw err;
    } finally {
      loading.value = false;
      loaded.value = true;
    }
  }

  watch(
    () => (auth.user ? `${auth.user.id}:${auth.user.roleId}` : null),
    (session) => {
      if (session === watchedSession) return;
      watchedSession = session;
      loaded.value = false;
      error.value = undefined;
      items.value = [];
      if (session == null) {
        loaded.value = true;
        return;
      }
      refresh().catch(() => {
        /* 错误已记录在 error，由页面展示 */
      });
    },
    { immediate: true },
  );

  const count = computed(() => items.value.reduce((sum, item) => sum + item.quantity, 0));

  const groups = computed(() => {
    const map = new Map<number, { merchantId: number; shopName: string; items: CartItem[]; amount: number }>();
    for (const item of items.value) {
      let group = map.get(item.merchantId);
      if (!group) {
        group = { merchantId: item.merchantId, shopName: item.shopName, items: [], amount: 0 };
        map.set(item.merchantId, group);
      }
      group.items.push(item);
      if (item.available && !item.stockInsufficient) group.amount += item.price * item.quantity;
    }
    return [...map.values()];
  });

  function hasUnavailable(merchantId: number) {
    return items.value.some((item) => item.merchantId === merchantId && !item.available);
  }

  function hasStockInsufficient(merchantId: number) {
    return items.value.some((item) => item.merchantId === merchantId && item.stockInsufficient);
  }

  /** 店铺存在下架/售罄或库存不足的商品时不能结算。 */
  function hasBlocked(merchantId: number) {
    return hasUnavailable(merchantId) || hasStockInsufficient(merchantId);
  }

  function quantityOf(foodId: number) {
    return items.value.find((item) => item.foodId === foodId)?.quantity ?? 0;
  }

  function upsert(item: CartItem) {
    const index = items.value.findIndex((row) => row.foodId === item.foodId);
    if (index >= 0) items.value.splice(index, 1, item);
    else items.value.unshift(item);
  }

  /** 加购并返回该菜品最新数量；失败时抛出 ApiError */
  async function add(foodId: number, quantity = 1): Promise<number> {
    upsert(await addCartItem({ foodId, quantity }));
    return quantityOf(foodId);
  }

  async function setQuantity(foodId: number, quantity: number) {
    upsert(await updateCartQuantity(foodId, quantity));
  }

  async function remove(foodId: number) {
    await removeCartItem(foodId);
    items.value = items.value.filter((item) => item.foodId !== foodId);
  }

  async function clearMerchant(merchantId: number) {
    await clearCart(merchantId);
    items.value = items.value.filter((item) => item.merchantId !== merchantId);
  }

  async function clear() {
    await clearCart();
    items.value = [];
  }

  return {
    items,
    loading,
    loaded,
    error,
    count,
    groups,
    hasUnavailable,
    hasStockInsufficient,
    hasBlocked,
    quantityOf,
    refresh,
    add,
    setQuantity,
    remove,
    clearMerchant,
    clear,
  };
});
