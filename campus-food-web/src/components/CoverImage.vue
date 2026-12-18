<script setup lang="ts">
import { computed } from 'vue';

const props = defineProps<{
  src?: string | null;
  alt: string;
  seed?: string | number;
  emoji?: string;
  /** 传入后允许点击封面打开大图查看器 */
  previewSrcList?: string[];
  /** 当前封面在大图列表中的下标 */
  previewIndex?: number;
}>();

const EMOJIS = ['🍜', '🍚', '🍗', '🍔', '🍕', '🥘', '🍱', '🌮', '🍰', '🧋', '🍢', '🥗'];
const HUES = [18, 28, 38, 46, 8, 150];
const EMOJI_RULES: [RegExp, string][] = [
  [/食堂|窗口|店铺|奶茶铺|烘焙|烧烤摊|轻食|甜品站/, '🏪'],
  [/奶茶|咖啡|果汁|饮品|甘露|葡萄|茶/, '🧋'],
  [/鸡翅|烤串|烧烤|串/, '🍢'],
  [/蛋糕|提拉米苏|草莓|甜品|盒子/, '🍰'],
  [/面|拉面|意面|粉/, '🍜'],
  [/饭|盖饭|黄焖鸡|炒饭/, '🍚'],
  [/汉堡|堡/, '🍔'],
  [/披萨|pizza/i, '🍕'],
  [/麻辣烫|火锅|砂锅|香锅/, '🥘'],
  [/沙拉|轻食|蔬菜/, '🥗'],
  [/鸡|炸鸡|鸡肉/, '🍗'],
  [/茄子|蔬菜/, '🍆'],
];

function hashText(text: string): number {
  let hash = 0;
  for (let i = 0; i < text.length; i += 1) {
    hash = (hash * 31 + text.charCodeAt(i)) >>> 0;
  }
  return hash;
}

// 菜单内置图跟随前端版本发布，上传图片继续使用服务端返回的 URL。
const menuPhotos = import.meta.glob('../../../user-service/src/main/resources/seed-uploads/demo/{food*,banner1}.jpg', {
  eager: true,
  import: 'default',
  query: '?url',
}) as Record<string, string>;
const photoUrls = Object.fromEntries(
  Object.entries(menuPhotos).map(([path, url]) => ['/uploads/demo/' + path.split('/').pop(), url]),
);
const imageSrc = computed(() => props.src && (photoUrls[props.src] ?? props.src));

const key = computed(() => String(props.seed ?? props.alt ?? 'food'));
const hue = computed(() => HUES[hashText(key.value) % HUES.length]);
const emoji = computed(() => {
  if (props.emoji) return props.emoji;
  const matched = EMOJI_RULES.find(([pattern]) => pattern.test(props.alt));
  return matched ? matched[1] : EMOJIS[hashText(key.value) % EMOJIS.length];
});
const fallbackStyle = computed(() => ({
  background: `linear-gradient(135deg, hsl(${hue.value} 90% 94%), hsl(${hue.value + 16} 82% 85%))`,
  color: `hsl(${hue.value} 48% 38%)`,
}));
</script>

<template>
  <el-image
    v-if="imageSrc"
    :src="imageSrc"
    :alt="alt"
    fit="cover"
    class="cover-image"
    :preview-src-list="previewSrcList"
    :initial-index="previewIndex"
    preview-teleported
  >
    <template #error>
      <div class="cover-fallback" :style="fallbackStyle">
        <span>{{ emoji }}</span>
      </div>
    </template>
  </el-image>
  <div v-else class="cover-fallback" :style="fallbackStyle" role="img" :aria-label="alt">
    <span>{{ emoji }}</span>
  </div>
</template>
