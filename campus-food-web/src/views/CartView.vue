<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { Delete } from '@element-plus/icons-vue';
import { placeOrder } from '@/api/order';
import { errText } from '@/api/http';
import { useCartStore, type CartItem } from '@/stores/cart';
import { money } from '@/lib/format';
import PageHeader from '@/components/PageHeader.vue';
import CoverImage from '@/components/CoverImage.vue';

const router = useRouter();
const cart = useCartStore();

onMounted(() => {
  if (!cart.loaded) {
    cart.refresh().catch(() => {
      /* 错误通过 cart.error 展示 */
    });
  }
});

const checkoutOpen = ref(false);
const checkoutMerchantId = ref<number>();
const submitting = ref(false);
const form = reactive({ deliveryType: 1 as 1 | 2, address: '', remark: '' });

const checkoutGroup = computed(() =>
  cart.groups.find((group) => group.merchantId === checkoutMerchantId.value),
);

function openCheckout(merchantId: number) {
  if (cart.hasUnavailable(merchantId)) {
    ElMessage.warning('该店铺有下架或售罄的商品，请先移除');
    return;
  }
  if (cart.hasStockInsufficient(merchantId)) {
    ElMessage.warning('该店铺有商品库存不足，请先减少购买数量或移除');
    return;
  }
  const group = cart.groups.find((row) => row.merchantId === merchantId);
  if (!group || !group.items.length) return;
  checkoutMerchantId.value = merchantId;
  form.deliveryType = 1;
  form.address = '';
  form.remark = '';
  checkoutOpen.value = true;
}

function changeQuantity(item: CartItem, value: number | undefined) {
  if (value == null) return;
  if (value > item.stock) {
    ElMessage.warning(`「${item.name}」库存不足，当前仅剩 ${item.stock} 份`);
    resetQuantityInput(item);
    return;
  }
  cart.setQuantity(item.foodId, value).catch((error) => {
    ElMessage.error(errText(error));
    resetQuantityInput(item);
  });
}

// 输入被拒绝（超过库存或后端库存已变化）时重新挂载输入框，回到购物车里的原数量。
const quantityResetKeys = reactive<Record<number, number>>({});

function resetQuantityInput(item: CartItem) {
  quantityResetKeys[item.foodId] = (quantityResetKeys[item.foodId] ?? 0) + 1;
}

async function adjustToStock(item: CartItem) {
  try {
    await cart.setQuantity(item.foodId, item.stock);
    ElMessage.success(`已将「${item.name}」数量调整为 ${item.stock} 份`);
  } catch (error) {
    ElMessage.error(errText(error));
  }
}

function removeItem(item: CartItem) {
  cart.remove(item.foodId).catch((error) => ElMessage.error(errText(error)));
}

function retry() {
  cart.refresh().catch(() => {
    /* 错误通过 cart.error 展示 */
  });
}

function newToken() {
  return typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

async function submitCheckout() {
  const group = checkoutGroup.value;
  if (!group) return;
  if (form.deliveryType === 2 && !form.address.trim()) {
    ElMessage.warning('配送到寝需要填写楼栋和房间号');
    return;
  }
  submitting.value = true;
  try {
    const result = await placeOrder({
      items: group.items.map((item) => ({ foodId: item.foodId, quantity: item.quantity })),
      deliveryType: form.deliveryType,
      deliveryAddress: form.deliveryType === 2 ? form.address.trim() : undefined,
      remark: form.remark.trim() || undefined,
      payChannel: 'MOCK',
      clientOrderToken: newToken(),
    });
    cart.clearMerchant(group.merchantId).catch(() => {
      /* 后端下单时已清掉已结算项，这里失败也不影响订单 */
    });
    checkoutOpen.value = false;
    ElMessage.success(`下单成功，订单号 ${result.orderNo}`);
    router.push({ name: 'order-detail', params: { id: result.orderId } });
  } catch (error) {
    ElMessage.error(errText(error));
  } finally {
    submitting.value = false;
  }
}

const checkoutAmount = computed(() =>
  (checkoutGroup.value?.items ?? []).reduce((sum, item) => sum + item.price * item.quantity, 0),
);
const checkoutCount = computed(() =>
  (checkoutGroup.value?.items ?? []).reduce((sum, item) => sum + item.quantity, 0),
);

const buyingAll = ref(false);
const availableItems = computed(() =>
  cart.groups.flatMap((group) =>
    group.items.filter((item) => item.available && !item.stockInsufficient),
  ),
);
const availableCount = computed(() =>
  availableItems.value.reduce((sum, item) => sum + item.quantity, 0),
);
const availableAmount = computed(() =>
  availableItems.value.reduce((sum, item) => sum + item.price * item.quantity, 0),
);
const hasBlockedShop = computed(() => cart.groups.some((group) => cart.hasBlocked(group.merchantId)));
const hasStockInsufficientItem = computed(() => cart.items.some((item) => item.stockInsufficient));

async function buyAll() {
  if (buyingAll.value) return;
  const groups = cart.groups.filter(
    (group) => group.items.length && !cart.hasBlocked(group.merchantId),
  );
  if (!groups.length) {
    ElMessage.warning('没有可结算的商品，请先处理下架、售罄或库存不足的菜品');
    return;
  }
  try {
    await ElMessageBox.confirm(
      `将按店铺生成 ${groups.length} 个订单，共 ${availableCount.value} 件、${money(availableAmount.value)}；取餐方式默认到店自提，模拟支付。`,
      '一键买单',
      { confirmButtonText: '确认支付', cancelButtonText: '再想想', type: 'info' },
    );
  } catch {
    return;
  }

  buyingAll.value = true;
  const succeeded: string[] = [];
  const failed: string[] = [];
  for (const group of groups) {
    try {
      const result = await placeOrder({
        items: group.items.map((item) => ({ foodId: item.foodId, quantity: item.quantity })),
        deliveryType: 1,
        payChannel: 'MOCK',
        clientOrderToken: newToken(),
      });
      succeeded.push(`${group.shopName}（${result.orderNo}）`);
    } catch (error) {
      failed.push(`${group.shopName}：${errText(error)}`);
    }
  }
  await cart.refresh().catch(() => {
    /* 下单成功后服务端已清车，刷新失败不影响已生成订单 */
  });
  buyingAll.value = false;

  if (succeeded.length) ElMessage.success(`已支付 ${succeeded.length} 个订单`);
  if (failed.length) ElMessage.error(`未完成：${failed.join('；')}`);
  if (hasBlockedShop.value) {
    ElMessage.warning('含下架/售罄或库存不足商品的店铺未参与本次买单，请处理后单独结算');
  }
  if (succeeded.length) router.push({ name: 'orders' });
}
</script>

<template>
  <div class="page">
    <PageHeader
      eyebrow="CART"
      title="购物车"
      description="按店铺分组存放，同一店铺的商品可以一起结算；下架或售罄的商品需要先移除。"
    />

    <el-alert v-if="cart.error" type="error" :closable="false" class="cart-error">
      <template #title>
        {{ errText(cart.error) }}
        <el-button link type="primary" @click="retry">重试</el-button>
      </template>
    </el-alert>

    <el-alert
      v-if="hasStockInsufficientItem"
      type="warning"
      :closable="false"
      show-icon
      class="cart-error"
      title="部分商品库存不足：已保留你填写的数量，请按行内提示减少数量或移除后再结算。"
    />

    <el-empty
      v-if="!cart.loading && !cart.items.length"
      description="购物车还是空的，去首页挑点好吃的吧"
      :image-size="110"
    >
      <el-button type="primary" @click="router.push('/')">去逛首页</el-button>
    </el-empty>

    <section v-for="group in cart.groups" :key="group.merchantId" v-loading="cart.loading" class="card card--pad cart-group">
      <header class="cart-group__head">
        <router-link :to="`/merchants/${group.merchantId}`" class="cart-group__shop">
          {{ group.shopName }}
        </router-link>
        <span class="muted">{{ group.items.length }} 种商品</span>
      </header>

      <div class="cart-row" v-for="item in group.items" :key="item.foodId" :class="{ 'is-unavailable': !item.available }">
        <router-link :to="`/food/${item.foodId}`" class="cart-row__media">
          <CoverImage :src="item.coverUrl" :alt="item.name" :seed="item.foodId" />
        </router-link>
        <div class="cart-row__main">
          <router-link :to="`/food/${item.foodId}`" class="cart-row__name ellipsis">{{ item.name }}</router-link>
          <span v-if="!item.available" class="cart-row__bad">
            {{ item.unavailableReason ?? '当前不可购买' }}，请移除后结算
          </span>
          <span v-else-if="item.stockInsufficient" class="cart-row__bad">
            库存不足，当前仅剩 {{ item.stock }} 份，请减少购买数量后再结算
          </span>
          <span v-else class="muted cart-row__stock">库存 {{ item.stock }}</span>
        </div>
        <span class="cart-row__price">{{ money(item.price) }}</span>
        <div class="cart-row__quantity">
          <el-button
            v-if="item.stockInsufficient"
            size="small"
            type="warning"
            plain
            @click="adjustToStock(item)"
          >
            调整为 {{ item.stock }} 份
          </el-button>
          <el-input-number
            v-else
            :key="`${item.foodId}-${quantityResetKeys[item.foodId] ?? 0}`"
            :model-value="item.quantity"
            :min="1"
            :max="99"
            :disabled="!item.available"
            size="small"
            @update:model-value="changeQuantity(item, $event)"
          />
        </div>
        <strong class="cart-row__subtotal">{{ money(item.price * item.quantity) }}</strong>
        <el-button
          :icon="Delete"
          circle
          text
          :aria-label="`移除 ${item.name}`"
          @click="removeItem(item)"
        />
      </div>

      <footer class="cart-group__foot">
        <span>
          合计 <strong>{{ money(group.amount) }}</strong>
        </span>
        <el-button
          type="primary"
          :disabled="cart.hasBlocked(group.merchantId)"
          @click="openCheckout(group.merchantId)"
        >
          去结算
        </el-button>
      </footer>
    </section>

    <div v-if="cart.items.length" class="cart-paybar">
      <div class="cart-paybar__info">
        <span>
          可结算 <strong>{{ availableCount }}</strong> 件 · 合计
          <strong>{{ money(availableAmount) }}</strong>
        </span>
        <span v-if="hasBlockedShop" class="cart-paybar__hint">
          含下架/售罄或库存不足商品的店铺不参与一键买单
        </span>
      </div>
      <el-button
        type="primary"
        size="large"
        class="cart-paybar__btn"
        :loading="buyingAll"
        :disabled="!availableCount"
        @click="buyAll"
      >
        一键买单
      </el-button>
    </div>

    <el-dialog v-model="checkoutOpen" :title="`结算 · ${checkoutGroup?.shopName ?? ''}`" width="520px">
      <div class="checkout-summary">
        <p v-for="item in checkoutGroup?.items ?? []" :key="item.foodId">
          <span class="ellipsis">{{ item.name }} × {{ item.quantity }}</span>
          <span>{{ money(item.price * item.quantity) }}</span>
        </p>
        <p class="checkout-summary__total">
          <span>共 {{ checkoutCount }} 件</span>
          <strong>{{ money(checkoutAmount) }}</strong>
        </p>
      </div>

      <el-form label-position="top">
        <el-form-item label="取餐方式">
          <el-radio-group v-model="form.deliveryType">
            <el-radio-button :value="1">到店自提</el-radio-button>
            <el-radio-button :value="2">配送到寝</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="form.deliveryType === 2" label="配送地址" required>
          <el-input v-model="form.address" maxlength="60" placeholder="如：3 栋 502" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="2"
            maxlength="100"
            placeholder="少放辣、不要香菜…（选填）"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="checkoutOpen = false">再逛逛</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCheckout">
          提交订单 {{ money(checkoutAmount) }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.cart-paybar {
  position: sticky;
  bottom: 12px;
  z-index: 5;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-top: 16px;
  padding: 14px 20px;
  border: 1px solid var(--line);
  border-radius: var(--radius);
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(8px);
  box-shadow: var(--shadow-md);
}

.cart-paybar__info {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 13px;
  color: var(--ink-2);
}

.cart-paybar__info strong {
  color: var(--brand-600);
  font-size: 17px;
}

.cart-paybar__hint {
  color: var(--gold);
  font-size: 12px;
}

.cart-paybar__btn {
  flex: none;
  min-width: 132px;
  height: 44px;
  border-radius: 12px;
  font-size: 15px;
}

.cart-error {
  margin-bottom: 16px;
}

.cart-group + .cart-group {
  margin-top: 16px;
}

.cart-group__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 14px;
}

.cart-group__shop {
  font-weight: 700;
  font-size: 16px;
}

.cart-row {
  display: grid;
  grid-template-columns: 64px minmax(0, 1fr) 76px 120px 86px 32px;
  gap: 12px;
  align-items: center;
  padding: 12px 0;
  border-top: 1px solid var(--line-soft);
}

.cart-row.is-unavailable {
  opacity: 0.62;
}

.cart-row__media {
  display: block;
  width: 64px;
  height: 64px;
  border-radius: 12px;
  overflow: hidden;
}

.cart-row__media :deep(.cover-image),
.cart-row__media :deep(.cover-fallback) {
  width: 100%;
  height: 100%;
}

.cart-row__main {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.cart-row__name {
  font-weight: 600;
}

.cart-row__bad {
  color: var(--red);
  font-size: 12px;
}

.cart-row__stock {
  font-size: 12px;
}

.cart-row__quantity {
  min-width: 0;
}

.cart-row__price {
  color: var(--ink-2);
  font-size: 13px;
}

.cart-row__subtotal {
  text-align: right;
  color: var(--brand-600);
}

.cart-group__foot {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 16px;
  border-top: 1px solid var(--line-soft);
  padding-top: 14px;
  margin-top: 4px;
}

.cart-group__foot strong {
  color: var(--brand-600);
  font-size: 18px;
}

.checkout-summary {
  background: var(--brand-softer);
  border-radius: 12px;
  padding: 12px 14px;
  margin-bottom: 16px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 13px;
}

.checkout-summary p {
  display: flex;
  justify-content: space-between;
  gap: 12px;
}

.checkout-summary__total {
  border-top: 1px dashed var(--line);
  padding-top: 8px;
}

.checkout-summary__total strong {
  color: var(--brand-600);
  font-size: 16px;
}

@media (max-width: 720px) {
  .cart-row {
    grid-template-columns: 52px minmax(0, 1fr) 32px;
    grid-template-areas:
      'media main del'
      'media quantity subtotal';
    row-gap: 8px;
  }

  .cart-row__media {
    grid-area: media;
    width: 52px;
    height: 52px;
  }

  .cart-row__main {
    grid-area: main;
  }

  .cart-row__price {
    display: none;
  }

  .cart-row__quantity {
    grid-area: quantity;
  }

  .cart-row__subtotal {
    grid-area: subtotal;
  }

  .cart-row > .el-button {
    grid-area: del;
  }
}
</style>
