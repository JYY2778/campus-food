import { ref, shallowRef, watch, type WatchSource } from 'vue';

/**
 * 极简请求组合式函数。
 * const { data, loading, error, reload } = useAsyncData(() => listFoods({ page: page.value }), [page]);
 * - 依赖变化自动重新请求
 * - 自动丢弃过期响应（快速切页不会串数据）
 */
export function useAsyncData<T>(loader: () => Promise<T>, sources: WatchSource[] = []) {
  const data = shallowRef<T>();
  const loading = ref(true);
  const error = shallowRef<unknown>();
  let seq = 0;

  async function reload(): Promise<void> {
    const current = ++seq;
    loading.value = true;
    error.value = undefined;
    try {
      const result = await loader();
      if (current === seq) data.value = result;
    } catch (err) {
      if (current === seq) {
        data.value = undefined;
        error.value = err;
      }
    } finally {
      if (current === seq) loading.value = false;
    }
  }

  if (sources.length > 0) {
    watch(sources, () => void reload(), { immediate: true });
  } else {
    void reload();
  }

  return { data, loading, error, reload };
}
