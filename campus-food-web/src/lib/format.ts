/** 金额：后端传数字，这里只负责展示，不做四舍五入以外的加工 */
export function money(value: number | null | undefined): string {
  if (value === null || value === undefined || Number.isNaN(Number(value))) return '—';
  const n = Number(value);
  return `¥${n.toFixed(2).replace(/\.00$/, '').replace(/(\.\d)0$/, '$1')}`;
}

function parse(value: string | null | undefined): Date | null {
  if (!value) return null;
  const d = new Date(value);
  return Number.isNaN(d.getTime()) ? null : d;
}

export function formatDate(value: string | null | undefined): string {
  const d = parse(value);
  if (!d) return '—';
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

export function formatDateTime(value: string | null | undefined): string {
  const d = parse(value);
  if (!d) return '—';
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

export function formatMonthDayTime(value: string | null | undefined): string {
  const d = parse(value);
  if (!d) return '—';
  return `${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

/** 距现在多久：刚刚 / 12 分钟前 / 3 小时前 / 2 天前 / 具体日期 */
export function timeAgo(value: string | null | undefined): string {
  const d = parse(value);
  if (!d) return '—';
  const diff = Date.now() - d.getTime();
  if (diff < 0) {
    const future = -diff;
    if (future < 60_000) return '即将开始';
    if (future < 3_600_000) return `${Math.round(future / 60_000)} 分钟后`;
    if (future < 86_400_000) return `${Math.round(future / 3_600_000)} 小时后`;
    return `${Math.round(future / 86_400_000)} 天后`;
  }
  if (diff < 60_000) return '刚刚';
  if (diff < 3_600_000) return `${Math.floor(diff / 60_000)} 分钟前`;
  if (diff < 86_400_000) return `${Math.floor(diff / 3_600_000)} 小时前`;
  if (diff < 7 * 86_400_000) return `${Math.floor(diff / 86_400_000)} 天前`;
  return formatDate(value);
}

function pad(n: number): string {
  return String(n).padStart(2, '0');
}

export const ORDER_STATUS_OPTIONS = [
  { value: '', label: '全部订单' },
  { value: 'PAID', label: '待接单' },
  { value: 'ACCEPTED', label: '已接单' },
  { value: 'DELIVERING', label: '配送中' },
  { value: 'COMPLETED', label: '已完成' },
  { value: 'CANCELLED', label: '已取消' },
];

/** 学生端：待接单/已接单 合并展示为「进行中」 */
export const ORDER_STATUS_USER_OPTIONS = [
  { value: '', label: '全部订单' },
  { value: 'ONGOING', label: '进行中' },
  { value: 'COMPLETED', label: '已完成' },
  { value: 'CANCELLED', label: '已取消' },
];

export const SHOP_STATUS: Record<number, string> = {
  0: '未开业',
  1: '营业中',
  2: '停业',
};

export const DELIVERY_LABEL: Record<number, string> = {
  1: '到店自提',
  2: '配送到寝',
};

/** 把逗号分隔的标签串转数组（tasteTags / dislikeIngredients / recommendTags） */
export function splitTags(text: string | null | undefined): string[] {
  if (!text) return [];
  return text
    .split(/[,，、]/)
    .map((t) => t.trim())
    .filter(Boolean);
}
