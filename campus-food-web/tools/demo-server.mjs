/**
 * 校园食光 · 本地模拟后端（仅用于前端演示 / 无后端联调）
 *
 *   node tools/demo-server.mjs 8080    # 只提供 /api，配合 npm run dev（Vite 代理到 8080）
 *   node tools/demo-server.mjs 4173    # 同时托管 dist 静态文件，直接打开 http://localhost:4173
 *
 * 行为对齐《校园美食平台完整接口文档》：成功 200 + 业务 JSON，失败 400/401 + { code, message }。
 * 真实联调请启动 Java 网关，不要用本文件代替后端。
 */
import http from 'node:http';
import { createHash, randomInt } from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const DIST = path.join(ROOT, 'dist');
const registrationCodes = new Map();
const PORT = Number(process.argv[2] || 4173);

/* ------------------------------ 工具 ------------------------------ */

const pad = (n) => String(n).padStart(2, '0');
const fmt = (date) =>
  `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`;
const shift = (hours) => fmt(new Date(Date.now() + hours * 3600 * 1000));
const daysFromNow = (days, hour = 18, minute = 30) => {
  const d = new Date();
  d.setDate(d.getDate() + days);
  d.setHours(hour, minute, 0, 0);
  return fmt(d);
};
const now = () => fmt(new Date());
const dateOnly = (date) =>
  `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;

function parseDateOnly(value, fallback) {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(value ?? ''));
  if (!match) return fallback;
  const parsed = new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]));
  return Number.isNaN(parsed.getTime()) ? fallback : parsed;
}

function send(res, status, body) {
  const text = body === undefined ? '' : JSON.stringify(body);
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
    'Access-Control-Allow-Origin': '*',
    'Access-Control-Allow-Headers': 'Content-Type, Authorization',
    'Access-Control-Allow-Methods': 'GET, POST, PUT, DELETE, OPTIONS',
  });
  res.end(text);
}
const ok = (res, body) => send(res, 200, body);
const fail = (res, status, message) => send(res, status, { code: status, message });

function paginate(list, page = 1, size = 10) {
  const p = Math.max(1, Number(page) || 1);
  const s = Math.max(1, Number(size) || 10);
  return { total: list.length, page: p, size: s, list: list.slice((p - 1) * s, p * s) };
}

/* ------------------------------ 种子数据 ------------------------------ */

const users = [
  {
    id: 1,
    phone: '13800138000',
    email: 'yang@campus.edu',
    password: 'demo123',
    nickname: '小杨',
    avatarUrl: null,
    gender: 1,
    school: '某某大学',
    major: '软件工程',
    bio: '无辣不欢，正在吃遍一食堂。',
    privacyFeed: 1,
    privacyAddFriend: 1,
    roleId: 1,
    status: 1,
    tasteTags: '辣,咸鲜',
    dislikeIngredients: '香菜',
  },
  {
    id: 2,
    phone: '13800138002',
    email: null,
    password: 'demo123',
    nickname: '小李',
    avatarUrl: null,
    gender: 2,
    school: '某某大学',
    major: '数字媒体',
    bio: '甜品和奶茶是第二食堂。',
    privacyFeed: 1,
    privacyAddFriend: 1,
    roleId: 1,
    status: 1,
    tasteTags: '甜,清淡',
    dislikeIngredients: '内脏',
  },
  {
    id: 3,
    phone: '13800138003',
    email: null,
    password: 'demo123',
    nickname: '阿敏',
    avatarUrl: null,
    gender: 2,
    school: '某某大学',
    major: '会计',
    bio: '拼单达人。',
    privacyFeed: 1,
    privacyAddFriend: 1,
    roleId: 1,
    status: 1,
    tasteTags: '酸,辣',
    dislikeIngredients: '',
  },
  {
    id: 4,
    phone: '13800138004',
    email: null,
    password: 'demo123',
    nickname: '大熊',
    avatarUrl: null,
    gender: 1,
    school: '某某大学',
    major: '机械',
    bio: '夜宵党。',
    privacyFeed: 1,
    privacyAddFriend: 1,
    roleId: 1,
    status: 1,
    tasteTags: '咸,重口',
    dislikeIngredients: '',
  },
  {
    id: 5,
    phone: '13800138005',
    email: null,
    password: 'demo123',
    nickname: '小周',
    avatarUrl: null,
    gender: 1,
    school: '某某大学',
    major: '土木',
    bio: '',
    privacyFeed: 0,
    privacyAddFriend: 0,
    roleId: 1,
    status: 1,
    tasteTags: '',
    dislikeIngredients: '',
  },
  {
    id: 8,
    phone: '13900139000',
    email: null,
    password: 'demo123',
    nickname: '一食堂窗口',
    avatarUrl: null,
    gender: 1,
    school: '某某大学',
    major: '餐饮',
    bio: '一食堂二楼，黄焖鸡和面食。',
    privacyFeed: 1,
    privacyAddFriend: 1,
    roleId: 2,
    status: 1,
    tasteTags: '',
    dislikeIngredients: '',
  },
  {
    id: 9,
    phone: '13700137000',
    email: 'admin@campus.edu',
    password: 'demo123',
    nickname: '平台管理员',
    avatarUrl: null,
    gender: 0,
    school: '某某大学',
    major: '',
    bio: '维护平台秩序。',
    privacyFeed: 0,
    privacyAddFriend: 0,
    roleId: 3,
    status: 1,
    tasteTags: '',
    dislikeIngredients: '',
  },
  {
    id: 10,
    phone: '13900139010',
    email: null,
    password: 'demo123',
    nickname: '南门奶茶铺',
    avatarUrl: null,
    gender: 0,
    school: '',
    major: '',
    bio: '',
    privacyFeed: 1,
    privacyAddFriend: 1,
    roleId: 2,
    status: 1,
    tasteTags: '',
    dislikeIngredients: '',
  },
  {
    id: 11,
    phone: '13800138011',
    email: null,
    password: 'demo123',
    nickname: '小张',
    avatarUrl: null,
    gender: 1,
    school: '某某大学',
    major: '法学',
    bio: '',
    privacyFeed: 1,
    privacyAddFriend: 1,
    roleId: 1,
    status: 0,
    tasteTags: '',
    dislikeIngredients: '',
  },
  {
    id: 12,
    phone: '13900139012',
    email: null,
    password: 'demo123',
    nickname: '二食堂麻辣烫',
    avatarUrl: null,
    gender: 0,
    school: '',
    major: '',
    bio: '',
    privacyFeed: 1,
    privacyAddFriend: 1,
    roleId: 2,
    status: 1,
    tasteTags: '',
    dislikeIngredients: '',
  },
  {
    id: 13,
    phone: '13900139013',
    email: null,
    password: 'demo123',
    nickname: '西区烘焙坊',
    avatarUrl: null,
    gender: 0,
    school: '',
    major: '',
    bio: '',
    privacyFeed: 1,
    privacyAddFriend: 1,
    roleId: 2,
    status: 1,
    tasteTags: '',
    dislikeIngredients: '',
  },
  {
    id: 14,
    phone: '13900139014',
    email: null,
    password: 'demo123',
    nickname: '北区烧烤摊',
    avatarUrl: null,
    gender: 0,
    school: '',
    major: '',
    bio: '',
    privacyFeed: 1,
    privacyAddFriend: 1,
    roleId: 2,
    status: 1,
    tasteTags: '',
    dislikeIngredients: '',
  },
  {
    id: 18,
    phone: '13900139018',
    email: null,
    password: 'demo123',
    nickname: '三食堂轻食',
    avatarUrl: null,
    gender: 0,
    school: '',
    major: '',
    bio: '',
    privacyFeed: 1,
    privacyAddFriend: 1,
    roleId: 2,
    status: 1,
    tasteTags: '',
    dislikeIngredients: '',
  },
];

const categories = [
  {
    id: 1,
    parentId: 0,
    name: '中餐',
    sortNo: 1,
    children: [
      { id: 11, parentId: 1, name: '面食', sortNo: 1, children: [] },
      { id: 12, parentId: 1, name: '盖饭', sortNo: 2, children: [] },
    ],
  },
  {
    id: 2,
    parentId: 0,
    name: '西餐',
    sortNo: 2,
    children: [
      { id: 21, parentId: 2, name: '汉堡', sortNo: 1, children: [] },
      { id: 22, parentId: 2, name: '意面', sortNo: 2, children: [] },
    ],
  },
  {
    id: 3,
    parentId: 0,
    name: '小吃',
    sortNo: 3,
    children: [
      { id: 31, parentId: 3, name: '麻辣烫', sortNo: 1, children: [] },
      { id: 32, parentId: 3, name: '烧烤', sortNo: 2, children: [] },
    ],
  },
  {
    id: 4,
    parentId: 0,
    name: '饮品甜品',
    sortNo: 4,
    children: [
      { id: 41, parentId: 4, name: '奶茶', sortNo: 1, children: [] },
      { id: 42, parentId: 4, name: '甜品', sortNo: 2, children: [] },
    ],
  },
];

function categoryNameOf(categoryId) {
  for (const parent of categories) {
    if (parent.id === categoryId) return parent.name;
    const child = (parent.children ?? []).find((entry) => entry.id === categoryId);
    if (child) return child.name;
  }
  return '未分类';
}

const merchants = [
  {
    id: 8,
    ownerUserId: 8,
    shopName: '一食堂窗口',
    campusArea: '本部',
    address: '一食堂 2 楼 3 号窗口',
    contactPhone: '13900139000',
    logoUrl: null,
    description: '主营黄焖鸡、面食，分量足，出餐快。',
    licenseImgUrl: null,
    auditStatus: 1,
    auditRemark: '资料齐全',
    auditedAt: shift(-240),
    auditedBy: 9,
    status: 1,
    settledAt: shift(-240),
    createdAt: shift(-300),
    updatedAt: shift(-240),
    deleted: 0,
  },
  {
    id: 10,
    ownerUserId: 10,
    shopName: '南门奶茶铺',
    campusArea: '南区',
    address: '南门商业街 12 号',
    contactPhone: '13900139010',
    logoUrl: null,
    description: '现煮茶底，珍珠每天现熬。',
    licenseImgUrl: null,
    auditStatus: 1,
    auditRemark: null,
    auditedAt: shift(-200),
    auditedBy: 9,
    status: 1,
    settledAt: shift(-200),
    createdAt: shift(-260),
    updatedAt: shift(-200),
    deleted: 0,
  },
  {
    id: 12,
    ownerUserId: 12,
    shopName: '二食堂麻辣烫',
    campusArea: '本部',
    address: '二食堂 1 楼',
    contactPhone: '13900139012',
    logoUrl: null,
    description: '骨汤麻辣烫，自助选菜。',
    licenseImgUrl: null,
    auditStatus: 1,
    auditRemark: null,
    auditedAt: shift(-180),
    auditedBy: 9,
    status: 1,
    settledAt: shift(-180),
    createdAt: shift(-220),
    updatedAt: shift(-180),
    deleted: 0,
  },
  {
    id: 13,
    ownerUserId: 13,
    shopName: '西区烘焙坊',
    campusArea: '西区',
    address: '西区生活广场 1 层',
    contactPhone: '13900139013',
    logoUrl: null,
    description: '每日现烤，甜品和面包都有。',
    licenseImgUrl: null,
    auditStatus: 1,
    auditRemark: null,
    auditedAt: shift(-150),
    auditedBy: 9,
    status: 1,
    settledAt: shift(-150),
    createdAt: shift(-190),
    updatedAt: shift(-150),
    deleted: 0,
  },
  {
    id: 14,
    ownerUserId: 14,
    shopName: '北区烧烤摊',
    campusArea: '北区',
    address: '北区夜市 6 号摊',
    contactPhone: '13900139014',
    logoUrl: null,
    description: '夜宵首选，烤串现点现烤。',
    licenseImgUrl: null,
    auditStatus: 1,
    auditRemark: null,
    auditedAt: shift(-120),
    auditedBy: 9,
    status: 1,
    settledAt: shift(-120),
    createdAt: shift(-160),
    updatedAt: shift(-120),
    deleted: 0,
  },
  {
    id: 18,
    ownerUserId: 18,
    shopName: '三食堂轻食',
    campusArea: '东区',
    address: '三食堂 1 楼',
    contactPhone: '13900139018',
    logoUrl: null,
    description: '轻食沙拉、意面和汉堡。',
    licenseImgUrl: null,
    auditStatus: 1,
    auditRemark: null,
    auditedAt: shift(-90),
    auditedBy: 9,
    status: 1,
    settledAt: shift(-90),
    createdAt: shift(-140),
    updatedAt: shift(-90),
    deleted: 0,
  },
  {
    id: 15,
    ownerUserId: 2,
    shopName: '小李轻食铺',
    campusArea: '南区',
    address: '南门商业街 3 号',
    contactPhone: '13800138002',
    logoUrl: null,
    description: '低卡轻食，适合健身的同学。',
    licenseImgUrl: null,
    auditStatus: 0,
    auditRemark: null,
    auditedAt: null,
    auditedBy: null,
    status: 0,
    settledAt: null,
    createdAt: shift(-20),
    updatedAt: shift(-20),
    deleted: 0,
  },
  {
    id: 17,
    ownerUserId: 3,
    shopName: '阿敏甜品站',
    campusArea: '西区',
    address: '西区生活广场 2 层',
    contactPhone: '13800138003',
    logoUrl: null,
    description: '手工甜品、蛋糕定制。',
    licenseImgUrl: null,
    auditStatus: 0,
    auditRemark: null,
    auditedAt: null,
    auditedBy: null,
    status: 0,
    settledAt: null,
    createdAt: shift(-8),
    updatedAt: shift(-8),
    deleted: 0,
  },
];

const foods = [
  {
    id: 1,
    merchantId: 8,
    shopName: '一食堂窗口',
    campusArea: '本部',
    categoryId: 12,
    name: '黄焖鸡米饭',
    foodType: '中餐',
    price: 18,
    stock: 86,
    description: '酱汁浓郁，鸡肉炖得入味，土豆吸满汤汁，配米饭一绝。',
    coverUrl: null,
    avgScore: 4.7,
    reviewCount: 32,
    salesCount: 520,
    recommendTag: '招牌',
    status: 1,
    tasteTags: '辣,咸鲜',
    ingredients: '鸡肉,土豆,香菇',
  },
  {
    id: 2,
    merchantId: 8,
    shopName: '一食堂窗口',
    campusArea: '本部',
    categoryId: 11,
    name: '番茄鸡蛋面',
    foodType: '中餐',
    price: 12,
    stock: 60,
    description: '番茄熬出沙，汤头酸甜，面条爽滑。',
    coverUrl: null,
    avgScore: 4.5,
    reviewCount: 18,
    salesCount: 310,
    recommendTag: '热销',
    status: 1,
    tasteTags: '酸,清淡',
    ingredients: '番茄,鸡蛋,面条',
  },
  {
    id: 3,
    merchantId: 12,
    shopName: '二食堂麻辣烫',
    campusArea: '本部',
    categoryId: 12,
    name: '麻辣香锅',
    foodType: '中餐',
    price: 22,
    stock: 40,
    description: '自选配菜，麻辣鲜香，建议微辣起步。',
    coverUrl: null,
    avgScore: 4.6,
    reviewCount: 26,
    salesCount: 280,
    recommendTag: '重口必点',
    status: 1,
    tasteTags: '辣,麻',
    ingredients: '藕片,午餐肉,土豆,宽粉',
  },
  {
    id: 4,
    merchantId: 12,
    shopName: '二食堂麻辣烫',
    campusArea: '本部',
    categoryId: 31,
    name: '骨汤麻辣烫',
    foodType: '小吃',
    price: 16,
    stock: 55,
    description: '骨汤打底，可自选辣度，冬天来一碗很暖。',
    coverUrl: null,
    avgScore: 4.3,
    reviewCount: 14,
    salesCount: 190,
    recommendTag: null,
    status: 1,
    tasteTags: '辣,鲜',
    ingredients: '骨汤,蔬菜,丸子',
  },
  {
    id: 5,
    merchantId: 10,
    shopName: '南门奶茶铺',
    campusArea: '南区',
    categoryId: 41,
    name: '珍珠奶茶',
    foodType: '饮品',
    price: 9,
    stock: 120,
    description: '现煮珍珠，三分糖去冰是店里的隐藏推荐。',
    coverUrl: null,
    avgScore: 4.4,
    reviewCount: 41,
    salesCount: 860,
    recommendTag: '人气',
    status: 1,
    tasteTags: '甜',
    ingredients: '红茶,牛奶,珍珠',
  },
  {
    id: 6,
    merchantId: 10,
    shopName: '南门奶茶铺',
    campusArea: '南区',
    categoryId: 41,
    name: '杨枝甘露',
    foodType: '饮品',
    price: 14,
    stock: 70,
    description: '芒果、西柚和西米，清爽不腻。',
    coverUrl: null,
    avgScore: 4.8,
    reviewCount: 22,
    salesCount: 420,
    recommendTag: '夏日限定',
    status: 1,
    tasteTags: '甜,酸',
    ingredients: '芒果,西柚,西米,椰奶',
  },
  {
    id: 7,
    merchantId: 10,
    shopName: '南门奶茶铺',
    campusArea: '南区',
    categoryId: 41,
    name: '芝士葡萄',
    foodType: '饮品',
    price: 16,
    stock: 45,
    description: '整颗葡萄果肉加芝士奶盖，甜度刚好。',
    coverUrl: null,
    avgScore: 4.6,
    reviewCount: 17,
    salesCount: 260,
    recommendTag: null,
    status: 1,
    tasteTags: '甜',
    ingredients: '葡萄,芝士,绿茶',
  },
  {
    id: 8,
    merchantId: 13,
    shopName: '西区烘焙坊',
    campusArea: '西区',
    categoryId: 42,
    name: '提拉米苏',
    foodType: '甜品',
    price: 22,
    stock: 24,
    description: '马斯卡彭和咖啡酒香，冷藏后口感更好。',
    coverUrl: null,
    avgScore: 4.9,
    reviewCount: 9,
    salesCount: 96,
    recommendTag: '下午茶',
    status: 1,
    tasteTags: '甜,微苦',
    ingredients: '马斯卡彭,咖啡,可可粉',
  },
  {
    id: 9,
    merchantId: 13,
    shopName: '西区烘焙坊',
    campusArea: '西区',
    categoryId: 42,
    name: '草莓盒子',
    foodType: '甜品',
    price: 18,
    stock: 30,
    description: '新鲜草莓配轻盈奶油，一盒刚好一人份。',
    coverUrl: null,
    avgScore: 4.5,
    reviewCount: 6,
    salesCount: 88,
    recommendTag: null,
    status: 1,
    tasteTags: '甜,酸',
    ingredients: '草莓,奶油,蛋糕胚',
  },
  {
    id: 10,
    merchantId: 14,
    shopName: '北区烧烤摊',
    campusArea: '北区',
    categoryId: 32,
    name: '烤鸡翅',
    foodType: '烧烤',
    price: 8,
    stock: 200,
    description: '秘制腌料，外焦里嫩，按个卖。',
    coverUrl: null,
    avgScore: 4.4,
    reviewCount: 31,
    salesCount: 750,
    recommendTag: '夜宵',
    status: 1,
    tasteTags: '咸,辣',
    ingredients: '鸡翅',
  },
  {
    id: 11,
    merchantId: 14,
    shopName: '北区烧烤摊',
    campusArea: '北区',
    categoryId: 32,
    name: '烤茄子',
    foodType: '烧烤',
    price: 12,
    stock: 60,
    description: '蒜蓉铺满，茄子软糯，配啤酒很合适。',
    coverUrl: null,
    avgScore: 4.2,
    reviewCount: 12,
    salesCount: 210,
    recommendTag: null,
    status: 1,
    tasteTags: '咸,蒜香',
    ingredients: '茄子,蒜蓉',
  },
  {
    id: 12,
    merchantId: 18,
    shopName: '三食堂轻食',
    campusArea: '东区',
    categoryId: 21,
    name: '牛肉汉堡',
    foodType: '西餐',
    price: 26,
    stock: 35,
    description: '手打牛肉饼，配芝士和酸黄瓜。',
    coverUrl: null,
    avgScore: 4.6,
    reviewCount: 15,
    salesCount: 180,
    recommendTag: '轻食',
    status: 1,
    tasteTags: '咸,奶香',
    ingredients: '牛肉,芝士,生菜',
  },
  {
    id: 13,
    merchantId: 18,
    shopName: '三食堂轻食',
    campusArea: '东区',
    categoryId: 22,
    name: '培根意面',
    foodType: '西餐',
    price: 28,
    stock: 28,
    description: '奶油蘑菇酱，培根煎得微焦。',
    coverUrl: null,
    avgScore: 4.5,
    reviewCount: 11,
    salesCount: 130,
    recommendTag: null,
    status: 1,
    tasteTags: '奶香,咸',
    ingredients: '意面,培根,蘑菇',
  },
  {
    id: 14,
    merchantId: 12,
    shopName: '二食堂麻辣烫',
    campusArea: '本部',
    categoryId: 31,
    name: '炸鸡拼盘',
    foodType: '小吃',
    price: 25,
    stock: 0,
    description: '现炸鸡块配薯条，今日备货已售罄。',
    coverUrl: null,
    avgScore: 4.7,
    reviewCount: 20,
    salesCount: 340,
    recommendTag: '售罄',
    status: 1,
    tasteTags: '咸,脆',
    ingredients: '鸡肉,薯条',
  },
];

const reviews = [
  { id: 1, userId: 2, nickname: '小李', foodId: 1, score: 5, content: '鸡肉很入味，土豆软烂，米饭给得也足。', likeCount: 6, createdAt: shift(-28) },
  { id: 2, userId: 3, nickname: '阿敏', foodId: 1, score: 4, content: '味道不错，就是排队有点久。', likeCount: 2, createdAt: shift(-50) },
  { id: 3, userId: 4, nickname: '大熊', foodId: 1, score: 5, content: '加辣之后更香，强推。', likeCount: 3, createdAt: shift(-80) },
  { id: 4, userId: 2, nickname: '小李', foodId: 2, score: 4, content: '番茄味很浓，面稍微软了一点。', likeCount: 1, createdAt: shift(-26) },
  { id: 5, userId: 3, nickname: '阿敏', foodId: 3, score: 5, content: '微辣刚刚好，配菜很新鲜。', likeCount: 4, createdAt: shift(-30) },
  { id: 6, userId: 1, nickname: '小杨', foodId: 5, score: 4, content: '三分糖很适合我，珍珠有嚼劲。', likeCount: 0, createdAt: shift(-12) },
  { id: 7, userId: 4, nickname: '大熊', foodId: 8, score: 5, content: '提拉米苏很惊喜，不比外面甜品店差。', likeCount: 5, createdAt: shift(-40) },
  { id: 8, userId: 1, nickname: '小杨', foodId: 10, score: 5, content: '鸡翅腌得很透，夜宵标配。', likeCount: 2, createdAt: shift(-18) },
  { id: 9, userId: 3, nickname: '阿敏', foodId: 12, score: 4, content: '牛肉饼很厚，吃完很饱。', likeCount: 1, createdAt: shift(-22) },
];

const favorites = [
  { favoriteId: 10, userId: 1, targetType: 1, targetId: 1, createdAt: shift(-40) },
  { favoriteId: 11, userId: 1, targetType: 1, targetId: 5, createdAt: shift(-20) },
  { favoriteId: 12, userId: 1, targetType: 2, targetId: 8, createdAt: shift(-60) },
];

const feeds = [
  {
    feedId: 1,
    userId: 1,
    content: '今天这碗黄焖鸡不错，土豆比鸡肉还好吃。',
    images: [],
    privacy: 1,
    likeCount: 8,
    commentCount: 0,
    createdAt: shift(-30),
  },
  {
    feedId: 2,
    userId: 1,
    content: '晚上有人一起去北区吃烧烤吗？',
    images: [],
    privacy: 0,
    likeCount: 3,
    commentCount: 0,
    createdAt: shift(-8),
  },
];

const reminders = new Map([
  [1, { CAMPAIGN: true, FRIEND_FEED: true, ORDER: true }],
  [8, { CAMPAIGN: true, FRIEND_FEED: false, ORDER: true }],
]);

const orders = [
  {
    orderId: 1001,
    orderNo: '202611240001',
    userId: 1,
    merchantId: 8,
    shopName: '一食堂窗口',
    items: [
      { foodId: 1, foodName: '黄焖鸡米饭', unitPrice: 18, quantity: 2, amount: 36 },
    ],
    totalAmount: 36,
    payAmount: 36,
    deliveryType: 1,
    deliveryAddress: null,
    remark: '少放辣',
    status: 'PAID',
    cancelReason: null,
    paidAt: shift(-2),
    acceptedAt: null,
    completedAt: null,
    cancelledAt: null,
    createdAt: shift(-2),
  },
  {
    orderId: 1002,
    orderNo: '202611230002',
    userId: 1,
    merchantId: 10,
    shopName: '南门奶茶铺',
    items: [
      { foodId: 5, foodName: '珍珠奶茶', unitPrice: 9, quantity: 1, amount: 9 },
      { foodId: 7, foodName: '芝士葡萄', unitPrice: 16, quantity: 1, amount: 16 },
    ],
    totalAmount: 25,
    payAmount: 25,
    deliveryType: 2,
    deliveryAddress: '3 栋 502',
    remark: null,
    status: 'COMPLETED',
    cancelReason: null,
    paidAt: shift(-26),
    acceptedAt: shift(-25),
    completedAt: shift(-24),
    cancelledAt: null,
    createdAt: shift(-26),
  },
  {
    orderId: 1003,
    orderNo: '202611240003',
    userId: 1,
    merchantId: 12,
    shopName: '二食堂麻辣烫',
    items: [
      { foodId: 3, foodName: '麻辣香锅', unitPrice: 22, quantity: 1, amount: 22 },
      { foodId: 4, foodName: '骨汤麻辣烫', unitPrice: 16, quantity: 1, amount: 16 },
    ],
    totalAmount: 38,
    payAmount: 38,
    deliveryType: 1,
    deliveryAddress: null,
    remark: null,
    status: 'ACCEPTED',
    cancelReason: null,
    paidAt: shift(-5),
    acceptedAt: shift(-4),
    completedAt: null,
    cancelledAt: null,
    createdAt: shift(-5),
  },
  {
    orderId: 1004,
    orderNo: '202611240004',
    userId: 2,
    merchantId: 8,
    shopName: '一食堂窗口',
    items: [
      { foodId: 2, foodName: '番茄鸡蛋面', unitPrice: 12, quantity: 1, amount: 12 },
    ],
    totalAmount: 12,
    payAmount: 12,
    deliveryType: 1,
    deliveryAddress: null,
    remark: '',
    status: 'PAID',
    cancelReason: null,
    paidAt: shift(-1),
    acceptedAt: null,
    completedAt: null,
    cancelledAt: null,
    createdAt: shift(-1),
  },
  {
    orderId: 1005,
    orderNo: '202611240005',
    userId: 2,
    merchantId: 8,
    shopName: '一食堂窗口',
    items: [
      { foodId: 1, foodName: '黄焖鸡米饭', unitPrice: 18, quantity: 1, amount: 18 },
      { foodId: 2, foodName: '番茄鸡蛋面', unitPrice: 12, quantity: 1, amount: 12 },
    ],
    totalAmount: 30,
    payAmount: 30,
    deliveryType: 2,
    deliveryAddress: '西区2号宿舍楼 508',
    remark: '多放青菜',
    status: 'DELIVERING',
    cancelReason: null,
    paidAt: shift(-1.2),
    acceptedAt: shift(-1),
    completedAt: null,
    cancelledAt: null,
    createdAt: shift(-1.2),
  },
  {
    orderId: 1006,
    orderNo: '202611240006',
    userId: 1,
    merchantId: 8,
    shopName: '一食堂窗口',
    items: [{ foodId: 2, foodName: '番茄鸡蛋面', unitPrice: 12, quantity: 2, amount: 24 }],
    totalAmount: 24,
    payAmount: 24,
    deliveryType: 2,
    deliveryAddress: '西区2号宿舍楼 508',
    remark: null,
    status: 'COMPLETED',
    cancelReason: null,
    paidAt: shift(-25),
    acceptedAt: shift(-24.5),
    completedAt: shift(-24),
    cancelledAt: null,
    createdAt: shift(-25),
  },
  {
    orderId: 1007,
    orderNo: '202611240007',
    userId: 2,
    merchantId: 8,
    shopName: '一食堂窗口',
    items: [{ foodId: 1, foodName: '黄焖鸡米饭', unitPrice: 18, quantity: 3, amount: 54 }],
    totalAmount: 54,
    payAmount: 54,
    deliveryType: 1,
    deliveryAddress: null,
    remark: null,
    status: 'COMPLETED',
    cancelReason: null,
    paidAt: shift(-50),
    acceptedAt: shift(-49.5),
    completedAt: shift(-49),
    cancelledAt: null,
    createdAt: shift(-50),
  },
  {
    orderId: 1008,
    orderNo: '202611240008',
    userId: 3,
    merchantId: 8,
    shopName: '一食堂窗口',
    items: [
      { foodId: 1, foodName: '黄焖鸡米饭', unitPrice: 18, quantity: 1, amount: 18 },
      { foodId: 2, foodName: '番茄鸡蛋面', unitPrice: 12, quantity: 2, amount: 24 },
    ],
    totalAmount: 42,
    payAmount: 42,
    deliveryType: 2,
    deliveryAddress: '南区5号宿舍楼 106',
    remark: null,
    status: 'COMPLETED',
    cancelReason: null,
    paidAt: shift(-75),
    acceptedAt: shift(-74.5),
    completedAt: shift(-74),
    cancelledAt: null,
    createdAt: shift(-75),
  },
  {
    orderId: 1009,
    orderNo: '202611240009',
    userId: 1,
    merchantId: 8,
    shopName: '一食堂窗口',
    items: [{ foodId: 2, foodName: '番茄鸡蛋面', unitPrice: 12, quantity: 1, amount: 12 }],
    totalAmount: 12,
    payAmount: 12,
    deliveryType: 1,
    deliveryAddress: null,
    remark: null,
    status: 'COMPLETED',
    cancelReason: null,
    paidAt: shift(-100),
    acceptedAt: shift(-99.5),
    completedAt: shift(-99),
    cancelledAt: null,
    createdAt: shift(-100),
  },
  {
    orderId: 1010,
    orderNo: '202611240010',
    userId: 4,
    merchantId: 8,
    shopName: '一食堂窗口',
    items: [{ foodId: 1, foodName: '黄焖鸡米饭', unitPrice: 18, quantity: 2, amount: 36 }],
    totalAmount: 36,
    payAmount: 36,
    deliveryType: 2,
    deliveryAddress: '北区3号宿舍楼 214',
    remark: null,
    status: 'COMPLETED',
    cancelReason: null,
    paidAt: shift(-125),
    acceptedAt: shift(-124.5),
    completedAt: shift(-124),
    cancelledAt: null,
    createdAt: shift(-125),
  },
];

const inboxMessages = [
  {
    id: 1,
    userId: 1,
    msgType: 'FRIEND',
    title: '新的好友申请',
    content: '「大熊」请求添加你为好友，留言：一起吃饭吗？我常去北区烧烤。请到「好友与聊天 → 好友申请」处理。',
    refType: 'FRIEND_REQUEST',
    refId: 201,
    isRead: 0,
    createdAt: shift(-6),
  },
  {
    id: 2,
    userId: 1,
    msgType: 'ORDER',
    title: '订单已接单',
    content: '你的订单 202611240003 已被商家接单，正在准备中。',
    refType: 'ORDER',
    refId: 1003,
    isRead: 0,
    createdAt: shift(-4),
  },
];

const friendRequests = [
  {
    id: 201,
    fromUserId: 4,
    toUserId: 1,
    message: '一起吃饭吗？我常去北区烧烤。',
    status: 0,
    createdAt: shift(-6),
    handledAt: null,
  },
];
const friendPairs = [
  { userId: 1, friendId: 2, createdAt: shift(-500) },
  { userId: 1, friendId: 3, createdAt: shift(-400) },
  { userId: 2, friendId: 1, createdAt: shift(-500) },
  { userId: 3, friendId: 1, createdAt: shift(-400) },
];
const blacklist = [
  { userId: 1, blockedUserId: 5, blockedAt: shift(-100) },
];

let messageSeq = 100;
const sessions = [
  {
    sessionId: 101,
    sessionType: 1,
    members: [1, 2],
    messages: [
      { msgId: 'm1', clientMsgId: null, sessionId: 101, fromUserId: 2, fromNickname: '小李', msgType: 'TEXT', content: '晚上去吃黄焖鸡？', createdAt: shift(-3) },
      { msgId: 'm2', clientMsgId: null, sessionId: 101, fromUserId: 1, fromNickname: '小杨', msgType: 'TEXT', content: '可以啊，一食堂那家？', createdAt: shift(-2.8) },
      { msgId: 'm3', clientMsgId: null, sessionId: 101, fromUserId: 2, fromNickname: '小李', msgType: 'TEXT', content: '对，六点半门口见。', createdAt: shift(-2.6) },
    ],
  },
  {
    sessionId: 102,
    sessionType: 1,
    members: [1, 3],
    messages: [
      { msgId: 'm4', clientMsgId: null, sessionId: 102, fromUserId: 3, fromNickname: '阿敏', msgType: 'TEXT', content: '周末的火锅局来不来？', createdAt: shift(-10) },
    ],
  },
];

/* 私聊未读数：key 为 sessionId:userId，进入会话已读后删除 */
const sessionUnread = new Map();
const unreadKey = (sessionId, userId) => `${sessionId}:${userId}`;
const getSessionUnread = (sessionId, userId) => sessionUnread.get(unreadKey(sessionId, userId)) ?? 0;
const setSessionUnread = (sessionId, userId, count) => {
  if (count > 0) sessionUnread.set(unreadKey(sessionId, userId), count);
  else sessionUnread.delete(unreadKey(sessionId, userId));
};

const activities = [
  {
    activityId: 5,
    title: '今晚黄焖鸡拼单',
    creatorId: 1,
    creatorNickname: '小杨',
    meetTime: daysFromNow(0, 18, 30),
    meetPlace: '一食堂门口',
    foodType: '中餐',
    relatedFoodId: 1,
    relatedFoodName: '黄焖鸡米饭',
    relatedMerchantId: 8,
    maxMembers: 4,
    description: '差 2 人，AA，吃完可以一起去图书馆。',
    signupDeadline: daysFromNow(0, 17, 0),
    status: 0,
    createdAt: shift(-4),
    members: [
      { userId: 1, role: 1, status: 1, joinedAt: shift(-4) },
      { userId: 2, role: 0, status: 1, joinedAt: shift(-3) },
    ],
  },
  {
    activityId: 6,
    title: '周末火锅局',
    creatorId: 2,
    creatorNickname: '小李',
    meetTime: daysFromNow(2, 19, 0),
    meetPlace: '南门火锅店',
    foodType: '火锅',
    relatedFoodId: null,
    relatedFoodName: null,
    relatedMerchantId: null,
    maxMembers: 6,
    description: '人均 60 左右，能吃辣的和不能吃辣的各点一锅。',
    signupDeadline: daysFromNow(1, 20, 0),
    status: 0,
    createdAt: shift(-8),
    members: [
      { userId: 2, role: 1, status: 1, joinedAt: shift(-8) },
      { userId: 3, role: 0, status: 1, joinedAt: shift(-7) },
      { userId: 4, role: 0, status: 1, joinedAt: shift(-6) },
    ],
  },
  {
    activityId: 7,
    title: '奶茶拼单凑满减',
    creatorId: 3,
    creatorNickname: '阿敏',
    meetTime: daysFromNow(0, 20, 0),
    meetPlace: '南门奶茶铺',
    foodType: '饮品',
    relatedFoodId: 6,
    relatedFoodName: '杨枝甘露',
    relatedMerchantId: 10,
    maxMembers: 3,
    description: '还差 1 人凑满减，速度。',
    signupDeadline: daysFromNow(0, 19, 30),
    status: 1,
    createdAt: shift(-2),
    members: [
      { userId: 3, role: 1, status: 1, joinedAt: shift(-2) },
      { userId: 1, role: 0, status: 1, joinedAt: shift(-1.5) },
      { userId: 2, role: 0, status: 1, joinedAt: shift(-1.2) },
    ],
  },
  {
    activityId: 8,
    title: '烧烤之夜',
    creatorId: 4,
    creatorNickname: '大熊',
    meetTime: daysFromNow(-2, 20, 30),
    meetPlace: '北区夜市 6 号摊',
    foodType: '烧烤',
    relatedFoodId: 10,
    relatedFoodName: '烤鸡翅',
    relatedMerchantId: 14,
    maxMembers: 4,
    description: '已经结束，感谢各位，下次再约。',
    signupDeadline: daysFromNow(-3, 22, 0),
    status: 3,
    createdAt: shift(-72),
    members: [
      { userId: 4, role: 1, status: 1, joinedAt: shift(-72) },
      { userId: 1, role: 0, status: 1, joinedAt: shift(-70) },
      { userId: 2, role: 0, status: 1, joinedAt: shift(-69) },
      { userId: 3, role: 0, status: 1, joinedAt: shift(-68) },
    ],
  },
  {
    activityId: 9,
    title: '早餐拼单',
    creatorId: 1,
    creatorNickname: '小杨',
    meetTime: daysFromNow(-1, 7, 30),
    meetPlace: '一食堂门口',
    foodType: '早餐',
    relatedFoodId: null,
    relatedFoodName: null,
    relatedMerchantId: null,
    maxMembers: 3,
    description: '起不来，取消了。',
    signupDeadline: daysFromNow(-2, 22, 0),
    status: 4,
    createdAt: shift(-40),
    members: [{ userId: 1, role: 1, status: 1, joinedAt: shift(-40) }],
  },
  {
    activityId: 10,
    title: '明晚烤肉局',
    creatorId: 4,
    creatorNickname: '大熊',
    meetTime: daysFromNow(1, 19, 0),
    meetPlace: '北区夜市 6 号摊',
    foodType: '烧烤',
    relatedFoodId: 10,
    relatedFoodName: '烤鸡翅',
    relatedMerchantId: 14,
    maxMembers: 6,
    description: '报名已截止，已报名的同学明晚准时见。',
    signupDeadline: daysFromNow(-1, 20, 0),
    status: 5,
    createdAt: shift(-10),
    members: [
      { userId: 4, role: 1, status: 1, joinedAt: shift(-10) },
      { userId: 1, role: 0, status: 1, joinedAt: shift(-9) },
    ],
  },
];

const feedbacks = [
  { feedbackId: 1, activityId: 8, fromUserId: 1, fromNickname: '小杨', toUserId: null, score: 5, content: '组织得很好，下次还来。', createdAt: shift(-40) },
  { feedbackId: 2, activityId: 8, fromUserId: 2, fromNickname: '小李', toUserId: 4, score: 5, content: '大熊很靠谱，准时。', createdAt: shift(-39) },
];

/* ------------------------------ 查询辅助 ------------------------------ */

const findUser = (id) => users.find((user) => user.id === id);
const publicUser = (user) =>
  user
    ? {
        id: user.id,
        nickname: user.nickname,
        avatarUrl: user.avatarUrl,
        phone: user.phone,
        email: user.email,
        roleId: user.roleId,
        status: user.status,
      }
    : null;

function userFromRequest(req) {
  const header = req.headers.authorization || '';
  const match = /^Bearer\s+demo-token-(\d+)$/.exec(header);
  if (!match) return null;
  return findUser(Number(match[1])) ?? null;
}

function foodVO(food) {
  return { ...food };
}

function isFriend(userId, friendId) {
  return friendPairs.some((pair) => pair.userId === userId && pair.friendId === friendId);
}

function activityVO(activity, viewer) {
  const members = (activity.members ?? []).filter((member) => member.status === 1);
  const joined = viewer ? members.some((member) => member.userId === viewer.id) : false;
  return {
    activityId: activity.activityId,
    title: activity.title,
    creatorId: activity.creatorId,
    creatorNickname: activity.creatorNickname,
    meetTime: activity.meetTime,
    meetPlace: activity.meetPlace,
    foodType: activity.foodType,
    relatedFoodId: activity.relatedFoodId,
    relatedFoodName: activity.relatedFoodName,
    relatedMerchantId: activity.relatedMerchantId,
    maxMembers: activity.maxMembers,
    currentMembers: members.length,
    description: activity.description,
    signupDeadline: activity.signupDeadline,
    status: activity.status,
    joined,
    isCreator: viewer ? activity.creatorId === viewer.id : false,
  };
}

function activityDetail(activity, viewer) {
  const members = (activity.members ?? [])
    .filter((member) => member.status !== 3)
    .map((member) => {
      const user = findUser(member.userId);
      return {
        userId: member.userId,
        nickname: user?.nickname ?? `用户 ${member.userId}`,
        avatarUrl: user?.avatarUrl ?? null,
        role: member.role,
        status: member.status,
        joinedAt: member.joinedAt,
      };
    });
  return { ...activityVO(activity, viewer), members };
}

/** 对齐后端的到点懒更新：报名截止 → 已截止，开饭时间到 → 已结束。 */
function refreshActivity(activity) {
  if (!activity || activity.status === 3 || activity.status === 4) return activity;
  const current = Date.now();
  const meetAt = new Date(activity.meetTime).getTime();
  if (!Number.isNaN(meetAt) && current >= meetAt) {
    activity.status = 3;
    return activity;
  }
  if ((activity.status === 0 || activity.status === 1) && activity.signupDeadline) {
    const deadlineAt = new Date(activity.signupDeadline).getTime();
    if (!Number.isNaN(deadlineAt) && current >= deadlineAt) activity.status = 5;
  }
  return activity;
}

const refreshActivities = () => activities.forEach(refreshActivity);

function orderSummary(order) {
  return {
    orderId: order.orderId,
    orderNo: order.orderNo,
    merchantId: order.merchantId,
    shopName: order.shopName,
    payAmount: order.payAmount,
    deliveryType: order.deliveryType,
    status: order.status,
    createdAt: order.createdAt,
  };
}

function favoriteVO(item) {
  if (item.targetType === 1) {
    const food = foods.find((entry) => entry.id === item.targetId);
    if (!food) return null;
    return {
      favoriteId: item.favoriteId,
      targetType: 1,
      targetId: food.id,
      title: food.name,
      subTitle: `${food.shopName} · ${food.campusArea ?? '校园'}`,
      coverUrl: food.coverUrl,
      price: food.price,
      avgScore: food.avgScore,
      status: food.status,
      createdAt: item.createdAt,
    };
  }
  const merchant = merchants.find((entry) => entry.id === item.targetId);
  if (!merchant) return null;
  return {
    favoriteId: item.favoriteId,
    targetType: 2,
    targetId: merchant.id,
    title: merchant.shopName,
    subTitle: merchant.campusArea,
    coverUrl: merchant.logoUrl,
    price: null,
    avgScore: null,
    status: merchant.status,
    createdAt: item.createdAt,
  };
}

function profileVO(user) {
  return {
    id: user.id,
    phone: user.phone ?? null,
    email: user.email ?? null,
    nickname: user.nickname,
    avatarUrl: user.avatarUrl ?? null,
    gender: user.gender ?? 0,
    school: user.school ?? null,
    major: user.major ?? null,
    bio: user.bio ?? null,
    privacyFeed: user.privacyFeed ?? 1,
    privacyAddFriend: user.privacyAddFriend ?? 1,
    roleId: user.roleId,
    status: user.status,
    tasteTags: user.tasteTags ?? null,
    dislikeIngredients: user.dislikeIngredients ?? null,
  };
}

/* ------------------------------ API 主体 ------------------------------ */

async function readBody(req) {
  const chunks = [];
  for await (const chunk of req) chunks.push(chunk);
  if (!chunks.length) return {};
  try {
    return JSON.parse(Buffer.concat(chunks).toString('utf8'));
  } catch {
    return {};
  }
}

async function handleApi(req, res, url) {
  const method = req.method || 'GET';
  let pathname = url.pathname;
  if (pathname.startsWith('/api')) pathname = pathname.slice(4) || '/';
  const body = ['POST', 'PUT', 'DELETE'].includes(method) ? await readBody(req) : {};
  const query = Object.fromEntries(url.searchParams.entries());
  const user = userFromRequest(req);

  const requireUser = () => {
    if (!user) {
      fail(res, 401, '未登录或 Token 缺失');
      return false;
    }
    return true;
  };

  /* -------- 认证 -------- */

  if (pathname === '/auth/code' && method === 'POST') {
    const target = String(body.target ?? '').trim().toLowerCase();
    if (!target || body.scene !== 'REGISTER') return fail(res, 400, '注册验证码参数错误');
    const now = Date.now();
    const previous = registrationCodes.get(target);
    if (previous && now - previous.sentAt < 60000) return fail(res, 400, '请稍后重新获取验证码');
    const code = String(randomInt(1000000)).padStart(6, '0');
    registrationCodes.set(target, { code, sentAt: now });
    console.log('[demo] 注册验证码', target, code);
    return ok(res, { expireIn: 300, resendAfter: 60, demo: true });
  }

  if (pathname === '/auth/register' && method === 'POST') {
    const nickname = String(body.nickname ?? '').trim();
    const phone = String(body.phone ?? '').trim();
    const email = String(body.email ?? '').trim();
    const password = String(body.password ?? '');
    if (!nickname || !password) return fail(res, 400, '昵称和密码不能为空');
    if (!phone && !email) return fail(res, 400, '手机号和邮箱至少填一个');
    if (users.some((entry) => (phone && entry.phone === phone) || (email && entry.email === email))) {
      return fail(res, 400, '手机号或邮箱已被注册');
    }
    const target = phone || email.toLowerCase();
    const expected = registrationCodes.get(target);
    if (!expected || expected.code !== body.code || Date.now() - expected.sentAt >= 300000) {
      return fail(res, 400, '验证码无效或已过期');
    }
    registrationCodes.delete(target);
    const id = Math.max(...users.map((entry) => entry.id)) + 1;
    const created = {
      id,
      nickname,
      phone: phone || null,
      email: email || null,
      password,
      avatarUrl: null,
      gender: 0,
      school: null,
      major: null,
      bio: null,
      privacyFeed: 1,
      privacyAddFriend: 1,
      roleId: 1,
      status: 1,
      tasteTags: null,
      dislikeIngredients: null,
    };
    users.push(created);
    return ok(res, { id, nickname, roleId: 1 });
  }

  if (pathname === '/auth/login' && method === 'POST') {
    const username = String(body.username ?? '').trim();
    const password = String(body.password ?? '');
    const found = users.find(
      (entry) => entry.phone === username || entry.email === username,
    );
    if (!found || found.password !== password) return fail(res, 400, '账号或密码错误');
    if (found.status === 0) return fail(res, 400, '账号已被封禁');
    return ok(res, {
      id: found.id,
      nickname: found.nickname,
      roleId: found.roleId,
      token: `demo-token-${found.id}`,
    });
  }

  /* -------- 站内信 -------- */

  if (pathname === '/user/inbox' && method === 'GET') {
    if (!requireUser()) return;
    let list = inboxMessages.filter((entry) => entry.userId === user.id);
    if (query.msgType) list = list.filter((entry) => entry.msgType === query.msgType);
    if (query.unreadOnly === 'true') list = list.filter((entry) => entry.isRead === 0);
    list = list.slice().sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
    return ok(res, paginate(list, query.page, query.size));
  }

  if (pathname === '/user/inbox/unread-count' && method === 'GET') {
    if (!requireUser()) return;
    return ok(res, inboxMessages.filter((entry) => entry.userId === user.id && entry.isRead === 0).length);
  }

  if (pathname === '/user/inbox/read-all' && method === 'PUT') {
    if (!requireUser()) return;
    for (const entry of inboxMessages) {
      if (entry.userId === user.id) entry.isRead = 1;
    }
    return ok(res, undefined);
  }

  const inboxRead = /^\/user\/inbox\/(\d+)\/read$/.exec(pathname);
  if (inboxRead && method === 'PUT') {
    if (!requireUser()) return;
    const entry = inboxMessages.find((row) => row.id === Number(inboxRead[1]) && row.userId === user.id);
    if (!entry) return fail(res, 400, '消息不存在');
    entry.isRead = 1;
    return ok(res, undefined);
  }

  /* -------- 个人中心 -------- */

  if (pathname === '/user/profile' && method === 'GET') {
    if (!requireUser()) return;
    return ok(res, profileVO(user));
  }

  if (pathname === '/user/profile' && method === 'PUT') {
    if (!requireUser()) return;
    const fields = [
      'nickname',
      'gender',
      'avatarUrl',
      'school',
      'major',
      'tasteTags',
      'dislikeIngredients',
      'bio',
      'privacyFeed',
      'privacyAddFriend',
    ];
    for (const field of fields) {
      if (body[field] !== undefined && body[field] !== null) user[field] = body[field];
    }
    return ok(res, profileVO(user));
  }

  if (pathname === '/user/favorites/status' && method === 'GET') {
    if (!requireUser()) return;
    return ok(res, favorites.some(item => item.userId === user.id && item.targetType === Number(query.targetType) && item.targetId === Number(query.targetId)));
  }
  if (method === 'GET' && ['/user/notices', '/food/banners', '/food/campaigns'].includes(pathname)) return ok(res, []);

  if (pathname === '/user/favorites' && method === 'GET') {
    if (!requireUser()) return;
    let list = favorites.filter((item) => item.userId === user.id);
    if (query.targetType) list = list.filter((item) => item.targetType === Number(query.targetType));
    const vos = list
      .slice()
      .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt))
      .map(favoriteVO)
      .filter(Boolean);
    return ok(res, paginate(vos, query.page, query.size));
  }

  if (pathname === '/user/favorites' && method === 'POST') {
    if (!requireUser()) return;
    const targetId = Number(body.targetId);
    const targetType = Number(body.targetType);
    if (!targetId || ![1, 2].includes(targetType)) return fail(res, 400, '收藏参数不正确');
    const existing = favorites.find(
      (item) => item.userId === user.id && item.targetId === targetId && item.targetType === targetType,
    );
    if (!existing) {
      favorites.push({
        favoriteId: favorites.length + 20,
        userId: user.id,
        targetId,
        targetType,
        createdAt: now(),
      });
    }
    return ok(res, { targetType, targetId, favorited: true });
  }

  if (pathname === '/user/favorites' && method === 'DELETE') {
    if (!requireUser()) return;
    const targetId = Number(body.targetId);
    const targetType = Number(body.targetType);
    const index = favorites.findIndex(
      (item) => item.userId === user.id && item.targetId === targetId && item.targetType === targetType,
    );
    if (index >= 0) favorites.splice(index, 1);
    return ok(res, { targetType, targetId, favorited: false });
  }

  if (pathname === '/user/reminders' && method === 'GET') {
    if (!requireUser()) return;
    const flags = reminders.get(user.id) ?? { CAMPAIGN: true, FRIEND_FEED: true, ORDER: true };
    return ok(res, [
      { remindType: 'CAMPAIGN', label: '优惠活动', channel: 'INBOX', enabled: flags.CAMPAIGN },
      { remindType: 'FRIEND_FEED', label: '好友动态', channel: 'INBOX', enabled: flags.FRIEND_FEED },
      { remindType: 'ORDER', label: '订单状态', channel: 'INBOX', enabled: flags.ORDER },
    ]);
  }

  if (pathname === '/user/reminders' && method === 'PUT') {
    if (!requireUser()) return;
    const type = String(body.remindType ?? '');
    if (!['CAMPAIGN', 'FRIEND_FEED', 'ORDER'].includes(type)) return fail(res, 400, '提醒类型不正确');
    const flags = reminders.get(user.id) ?? { CAMPAIGN: true, FRIEND_FEED: true, ORDER: true };
    flags[type] = Boolean(body.enabled);
    reminders.set(user.id, flags);
    const labels = { CAMPAIGN: '优惠活动', FRIEND_FEED: '好友动态', ORDER: '订单状态' };
    return ok(res, {
      remindType: type,
      label: labels[type],
      channel: body.channel || 'INBOX',
      enabled: flags[type],
    });
  }

  if (pathname === '/user/feeds' && method === 'GET') {
    if (!requireUser()) return;
    const list = feeds
      .filter((feed) => feed.userId === user.id)
      .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
    return ok(res, paginate(list, query.page, query.size));
  }

  if (pathname === '/user/feeds' && method === 'POST') {
    if (!requireUser()) return;
    const content = String(body.content ?? '').trim();
    if (!content) return fail(res, 400, '动态内容不能为空');
    if (content.length > 1000) return fail(res, 400, '动态内容不能超过 1000 字');
    const feed = {
      feedId: feeds.length + 1,
      userId: user.id,
      content,
      images: Array.isArray(body.images) ? body.images.slice(0, 9) : [],
      privacy: body.privacy ?? 1,
      likeCount: 0,
      commentCount: 0,
      createdAt: now(),
    };
    feeds.push(feed);
    return ok(res, { feedId: feed.feedId, auditStatus: 0 });
  }

  const feedDelete = /^\/user\/feeds\/(\d+)$/.exec(pathname);
  if (feedDelete && method === 'DELETE') {
    if (!requireUser()) return;
    const feedId = Number(feedDelete[1]);
    const index = feeds.findIndex((feed) => feed.feedId === feedId && feed.userId === user.id);
    if (index < 0) return fail(res, 400, '动态不存在');
    feeds.splice(index, 1);
    return ok(res, undefined);
  }

  /* -------- 美食 -------- */

  if (pathname === '/food/categories' && method === 'GET') return ok(res, categories);

  if (pathname === '/food/list' && method === 'GET') {
    let list = foods.filter((food) => food.status === 1);
    if (query.categoryId) list = list.filter((food) => food.categoryId === Number(query.categoryId));
    if (query.merchantId) list = list.filter((food) => food.merchantId === Number(query.merchantId));
    if (query.campusArea) list = list.filter((food) => food.campusArea === query.campusArea);
    list = list.slice().sort((a, b) => b.salesCount - a.salesCount);
    return ok(res, paginate(list.map(foodVO), query.page, query.size));
  }

  if (pathname === '/food/search' && method === 'GET') {
    const keyword = String(query.keyword ?? '').trim();
    if (!keyword) return fail(res, 400, '请输入搜索关键词');
    const list = foods
      .filter((food) => food.status === 1)
      .filter((food) => food.name.includes(keyword) || food.shopName.includes(keyword));
    return ok(res, paginate(list.map(foodVO), query.page, query.size));
  }

  if (pathname === '/food/recommend' && method === 'GET') {
    if (!requireUser()) return;
    const limit = Math.min(20, Math.max(1, Number(query.limit) || 8));
    const taste = String(user.tasteTags ?? '')
      .split(/[,，]/)
      .map((tag) => tag.trim())
      .filter(Boolean);
    const list = foods
      .filter((food) => food.status === 1 && food.stock > 0)
      .map((food, index) => ({
        score: Math.max(0.35, 0.92 - index * 0.03),
        recommendTags: food.recommendTag || food.tasteTags?.split(',')[0] || '猜你喜欢',
        food,
        match: taste.some((tag) => (food.tasteTags ?? '').includes(tag)),
      }))
      .sort((a, b) => Number(b.match) - Number(a.match) || b.score - a.score)
      .slice(0, limit)
      .map(({ food, score, recommendTags }) => ({ score, recommendTags, food }));
    return ok(res, list);
  }

  const reviewsMatch = /^\/food\/(\d+)\/reviews$/.exec(pathname);
  if (reviewsMatch && method === 'GET') {
    const foodId = Number(reviewsMatch[1]);
    const list = reviews
      .filter((review) => review.foodId === foodId)
      .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
    return ok(
      res,
      paginate(
        list.map((review) => ({
          id: review.id,
          userId: review.userId,
          nickname: review.nickname,
          foodId: review.foodId,
          score: review.score,
          content: review.content,
          likeCount: review.likeCount,
          createdAt: review.createdAt,
        })),
        query.page,
        query.size,
      ),
    );
  }

  if (reviewsMatch && method === 'POST') {
    if (!requireUser()) return;
    const foodId = Number(reviewsMatch[1]);
    const food = foods.find((entry) => entry.id === foodId);
    if (!food) return fail(res, 400, '美食不存在');
    const score = Number(body.score);
    if (!score || score < 1 || score > 5) return fail(res, 400, '评分必须是 1-5');
    const review = {
      id: Math.max(...reviews.map((entry) => entry.id)) + 1,
      userId: user.id,
      nickname: user.nickname,
      foodId,
      score,
      content: body.content ? String(body.content) : null,
      likeCount: 0,
      createdAt: now(),
    };
    reviews.push(review);
    const foodReviews = reviews.filter((entry) => entry.foodId === foodId);
    food.reviewCount = (food.reviewCount ?? 0) + 1;
    food.avgScore = Number(
      (foodReviews.reduce((sum, entry) => sum + entry.score, 0) / foodReviews.length).toFixed(1),
    );
    return ok(res, review);
  }

  const foodDetail = /^\/food\/(\d+)$/.exec(pathname);
  if (foodDetail && method === 'GET') {
    const food = foods.find((entry) => entry.id === Number(foodDetail[1]));
    if (!food || food.status !== 1) return fail(res, 400, '美食不存在或已下架');
    return ok(res, foodVO(food));
  }

  /* -------- 好友 / 聊天 -------- */

  if (pathname === '/social/sendFriendRequest' && method === 'POST') {
    if (!requireUser()) return;
    const toUserId = Number(body.toUserId);
    if (!toUserId) return fail(res, 400, '请选择对方');
    if (toUserId === user.id) return fail(res, 400, '不能添加自己为好友');
    if (!findUser(toUserId)) return fail(res, 400, '用户不存在');
    if (isFriend(user.id, toUserId)) return fail(res, 400, '你们已经是好友了');
    const request = {
      id: Math.max(200, ...friendRequests.map((entry) => entry.id)) + 1,
      fromUserId: user.id,
      toUserId,
      message: body.message ? String(body.message) : null,
      status: 0,
      createdAt: now(),
      handledAt: null,
    };
    friendRequests.push(request);
    const note = request.message ? `，留言：${request.message}` : '';
    inboxMessages.push({
      id: Math.max(0, ...inboxMessages.map((entry) => entry.id)) + 1,
      userId: toUserId,
      msgType: 'FRIEND',
      title: '新的好友申请',
      content: `「${user.nickname}」请求添加你为好友${note}。请到「好友与聊天 → 好友申请」处理。`,
      refType: 'FRIEND_REQUEST',
      refId: request.id,
      isRead: 0,
      createdAt: now(),
    });
    notifyUser(toUserId, {
      type: 'FRIEND_REQUEST',
      requestId: request.id,
      fromUserId: user.id,
      fromNickname: user.nickname,
      message: request.message,
    });
    return ok(res, { ...request, fromNickname: user.nickname });
  }

  if (pathname === '/social/handleFriendRequest' && method === 'POST') {
    if (!requireUser()) return;
    const id = Number(body.id);
    const status = Number(body.status);
    if (![1, 2].includes(status)) return fail(res, 400, 'status 只能是 1 或 2');
    const request = friendRequests.find((entry) => entry.id === id && entry.toUserId === user.id);
    if (!request) return fail(res, 400, '好友申请不存在');
    request.status = status;
    request.handledAt = now();
    for (const entry of inboxMessages) {
      if (entry.userId === user.id && entry.refType === 'FRIEND_REQUEST' && entry.refId === request.id) {
        entry.isRead = 1;
      }
    }
    if (status === 1 && !isFriend(request.fromUserId, request.toUserId)) {
      friendPairs.push(
        { userId: request.fromUserId, friendId: request.toUserId, createdAt: now() },
        { userId: request.toUserId, friendId: request.fromUserId, createdAt: now() },
      );
    }
    inboxMessages.push({
      id: Math.max(0, ...inboxMessages.map((entry) => entry.id)) + 1,
      userId: request.fromUserId,
      msgType: 'FRIEND',
      title: status === 1 ? '好友申请已通过' : '好友申请被拒绝',
      content:
        status === 1
          ? `「${user.nickname}」已同意你的好友申请，快去打个招呼吧。`
          : `「${user.nickname}」拒绝了你的好友申请。`,
      refType: 'FRIEND_REQUEST',
      refId: request.id,
      isRead: 0,
      createdAt: now(),
    });
    notifyUser(request.fromUserId, {
      type: 'FRIEND_REQUEST_RESULT',
      requestId: request.id,
      fromUserId: user.id,
      fromNickname: user.nickname,
      accepted: status === 1,
      title: status === 1 ? '好友申请已通过' : '好友申请被拒绝',
      content:
        status === 1
          ? `「${user.nickname}」已同意你的好友申请，快去打个招呼吧。`
          : `「${user.nickname}」拒绝了你的好友申请。`,
    });
    const from = findUser(request.fromUserId);
    return ok(res, { ...request, fromNickname: from?.nickname ?? null });
  }

  if (pathname === '/social/friends' && method === 'GET') {
    if (!requireUser()) return;
    const list = friendPairs
      .filter((pair) => pair.userId === user.id)
      .map((pair) => findUser(pair.friendId))
      .filter(Boolean)
      .map((friend) => ({
        id: friend.id,
        nickname: friend.nickname,
        avatarUrl: friend.avatarUrl,
      }));
    return ok(res, list);
  }

  if (pathname === '/social/friend-requests/inbox' && method === 'GET') {
    if (!requireUser()) return;
    const list = friendRequests
      .filter((entry) => entry.toUserId === user.id && entry.status === 0)
      .map((entry) => ({
        ...entry,
        fromNickname: findUser(entry.fromUserId)?.nickname ?? null,
      }));
    return ok(res, list);
  }

  const friendDelete = /^\/social\/friends\/(\d+)\/delete$/.exec(pathname);
  if (friendDelete && method === 'POST') {
    if (!requireUser()) return;
    const friendId = Number(friendDelete[1]);
    for (let i = friendPairs.length - 1; i >= 0; i -= 1) {
      const pair = friendPairs[i];
      if (
        (pair.userId === user.id && pair.friendId === friendId) ||
        (pair.userId === friendId && pair.friendId === user.id)
      ) {
        friendPairs.splice(i, 1);
      }
    }
    return ok(res, undefined);
  }

  if (pathname === '/social/sessions' && method === 'POST') {
    if (!requireUser()) return;
    const peerUserId = Number(body.peerUserId);
    const sessionType = Number(body.sessionType ?? 1);
    if (!peerUserId || peerUserId === user.id) return fail(res, 400, '会话对象不正确');
    if (sessionType !== 1) return fail(res, 400, '暂时只支持私聊');
    const peer = findUser(peerUserId);
    if (!peer) return fail(res, 400, '用户不存在');
    let session = sessions.find(
      (entry) =>
        entry.sessionType === 1 &&
        entry.members.includes(user.id) &&
        entry.members.includes(peerUserId),
    );
    if (!session) {
      session = {
        sessionId: Math.max(...sessions.map((entry) => entry.sessionId)) + 1,
        sessionType: 1,
        members: [user.id, peerUserId],
        messages: [],
      };
      sessions.push(session);
    }
    return ok(res, {
      sessionId: session.sessionId,
      sessionType: session.sessionType,
      peerUserId: peer.id,
      peerNickname: peer.nickname,
      peerAvatarUrl: peer.avatarUrl,
    });
  }

  if (pathname === '/social/sessions' && method === 'GET') {
    if (!requireUser()) return;
    const list = sessions
      .filter((entry) => entry.members.includes(user.id))
      .map((entry) => {
        const peerId = entry.members.find((memberId) => memberId !== user.id);
        const peer = peerId ? findUser(peerId) : null;
        const last = entry.messages[entry.messages.length - 1];
        return {
          sessionId: entry.sessionId,
          sessionType: entry.sessionType,
          title: entry.title ?? null,
          memberCount: entry.members.length,
          peerUserId: peer?.id ?? null,
          peerNickname: peer?.nickname ?? null,
          peerAvatarUrl: peer?.avatarUrl ?? null,
          unreadCount: getSessionUnread(entry.sessionId, user.id),
          lastMsgPreview: last ? (last.msgType === 'IMAGE' ? '[图片]' : last.content) : null,
          lastMsgAt: last?.createdAt ?? null,
          createdAt: entry.messages[0]?.createdAt ?? now(),
        };
      })
      .sort((a, b) => new Date(b.lastMsgAt ?? b.createdAt) - new Date(a.lastMsgAt ?? a.createdAt));
    return ok(res, list);
  }

  if (pathname === '/social/unread-count' && method === 'GET') {
    if (!requireUser()) return;
    let total = 0;
    for (const entry of sessions) {
      if (entry.members.includes(user.id)) total += getSessionUnread(entry.sessionId, user.id);
    }
    return ok(res, total);
  }

  if (pathname === '/social/unread-by-peer' && method === 'GET') {
    if (!requireUser()) return;
    const list = sessions
      .filter((entry) => entry.members.includes(user.id))
      .map((entry) => ({
        sessionId: entry.sessionId,
        peerUserId: entry.members.find((memberId) => memberId !== user.id) ?? null,
        unreadCount: getSessionUnread(entry.sessionId, user.id),
      }))
      .filter((row) => row.unreadCount > 0 && row.peerUserId != null);
    return ok(res, list);
  }

  const sessionRead = /^\/social\/sessions\/(\d+)\/read$/.exec(pathname);
  if (sessionRead && method === 'POST') {
    if (!requireUser()) return;
    setSessionUnread(Number(sessionRead[1]), user.id, 0);
    return ok(res, undefined);
  }

  const messagesMatch = /^\/social\/sessions\/(\d+)\/messages$/.exec(pathname);
  if (messagesMatch && method === 'GET') {
    if (!requireUser()) return;
    const sessionId = Number(messagesMatch[1]);
    const session = sessions.find((entry) => entry.sessionId === sessionId);
    if (!session || !session.members.includes(user.id)) return fail(res, 400, '会话不存在');
    let list = session.messages.slice();
    if (query.beforeMsgId) {
      const index = list.findIndex((message) => message.msgId === query.beforeMsgId);
      if (index >= 0) list = list.slice(0, index);
    }
    const size = Number(query.size) || 20;
    const hasMore = list.length > size;
    return ok(res, { sessionId, hasMore, list: list.slice(-size) });
  }

  if (messagesMatch && method === 'POST') {
    if (!requireUser()) return;
    const sessionId = Number(messagesMatch[1]);
    const session = sessions.find((entry) => entry.sessionId === sessionId);
    if (!session || !session.members.includes(user.id)) return fail(res, 400, '会话不存在');
    const content = String(body.content ?? '').trim();
    if (!content) return fail(res, 400, '消息不能为空');
    const message = {
      msgId: `m${++messageSeq}`,
      clientMsgId: body.clientMsgId ?? null,
      sessionId,
      fromUserId: user.id,
      fromNickname: user.nickname,
      msgType: body.msgType || 'TEXT',
      content,
      createdAt: now(),
    };
    session.messages.push(message);
    if (session.sessionType === 1) {
      for (const memberId of session.members) {
        if (memberId !== user.id) {
          setSessionUnread(sessionId, memberId, getSessionUnread(sessionId, memberId) + 1);
        }
      }
    }
    for (const memberId of session.members) {
      if (memberId === user.id) continue;
      notifyUser(memberId, {
        type: 'CHAT_MESSAGE',
        sessionId,
        sessionType: session.sessionType,
        msgId: message.msgId,
        clientMsgId: message.clientMsgId,
        fromUserId: user.id,
        fromNickname: user.nickname,
        fromAvatarUrl: user.avatarUrl ?? null,
        msgType: message.msgType,
        content: message.content,
        createdAt: message.createdAt,
      });
    }
    return ok(res, message);
  }

  if (pathname === '/social/blacklist' && method === 'POST') {
    if (!requireUser()) return;
    const userId = Number(body.userId);
    if (!findUser(userId)) return fail(res, 400, '用户不存在');
    if (!blacklist.some((entry) => entry.userId === user.id && entry.blockedUserId === userId)) {
      blacklist.push({ userId: user.id, blockedUserId: userId, blockedAt: now() });
    }
    for (let i = friendPairs.length - 1; i >= 0; i -= 1) {
      const pair = friendPairs[i];
      if (
        (pair.userId === user.id && pair.friendId === userId) ||
        (pair.userId === userId && pair.friendId === user.id)
      ) {
        friendPairs.splice(i, 1);
      }
    }
    return ok(res, { userId, blocked: true });
  }

  const unblockMatch = /^\/social\/blacklist\/(\d+)$/.exec(pathname);
  if (unblockMatch && method === 'DELETE') {
    if (!requireUser()) return;
    const userId = Number(unblockMatch[1]);
    const index = blacklist.findIndex(
      (entry) => entry.userId === user.id && entry.blockedUserId === userId,
    );
    if (index >= 0) blacklist.splice(index, 1);
    return ok(res, undefined);
  }

  if (pathname === '/social/blacklist' && method === 'GET') {
    if (!requireUser()) return;
    const list = blacklist
      .filter((entry) => entry.userId === user.id)
      .map((entry) => {
        const blocked = findUser(entry.blockedUserId);
        return {
          userId: entry.blockedUserId,
          nickname: blocked?.nickname ?? `用户 ${entry.blockedUserId}`,
          avatarUrl: blocked?.avatarUrl ?? null,
          blockedAt: entry.blockedAt,
        };
      });
    return ok(res, list);
  }

  /* -------- 拼单约饭 -------- */

  if (pathname === '/social/meal-activities' && method === 'GET') {
    refreshActivities();
    let list = activities.slice();
    if (query.status !== undefined && query.status !== '') {
      list = list.filter((activity) => activity.status === Number(query.status));
    }
    if (query.foodType) {
      list = list.filter((activity) => (activity.foodType ?? '').includes(query.foodType));
    }
    if (query.mine === 'true' && user) {
      list = list.filter((activity) => activity.creatorId === user.id);
    }
    if (query.joined === 'true' && user) {
      list = list.filter((activity) =>
        activity.members.some((member) => member.userId === user.id && member.status === 1),
      );
    }
    list = list
      .slice()
      .sort((a, b) => Number(b.status === 0) - Number(a.status === 0) || new Date(b.meetTime) - new Date(a.meetTime));
    return ok(res, paginate(list.map((activity) => activityVO(activity, user)), query.page, query.size));
  }

  if (pathname === '/social/meal-activities' && method === 'POST') {
    if (!requireUser()) return;
    const title = String(body.title ?? '').trim();
    const meetTime = String(body.meetTime ?? '');
    const meetPlace = String(body.meetPlace ?? '').trim();
    const maxMembers = Number(body.maxMembers);
    if (!title || !meetTime || !meetPlace) return fail(res, 400, '活动名称、时间、地点都要填');
    if (!maxMembers || maxMembers < 2 || maxMembers > 50) return fail(res, 400, '人数上限 2-50');
    const signupDeadline = body.signupDeadline || null;
    const deadlineAt = signupDeadline ? new Date(signupDeadline).getTime() : NaN;
    const initialStatus = Number.isFinite(deadlineAt) && Date.now() >= deadlineAt ? 5 : 0;
    const activity = {
      activityId: Math.max(...activities.map((entry) => entry.activityId)) + 1,
      title,
      creatorId: user.id,
      creatorNickname: user.nickname,
      meetTime,
      meetPlace,
      foodType: body.foodType || null,
      relatedFoodId: body.relatedFoodId ?? null,
      relatedFoodName: body.relatedFoodId
        ? foods.find((food) => food.id === Number(body.relatedFoodId))?.name ?? null
        : null,
      relatedMerchantId: body.relatedMerchantId ?? null,
      maxMembers,
      description: body.description || null,
      signupDeadline,
      status: initialStatus,
      createdAt: now(),
      members: [{ userId: user.id, role: 1, status: 1, joinedAt: now() }],
    };
    activities.push(activity);
    return ok(res, {
      activityId: activity.activityId,
      status: initialStatus,
      currentMembers: 1,
      createdAt: activity.createdAt,
    });
  }

  const activityMatch = /^\/social\/meal-activities\/(\d+)$/.exec(pathname);
  if (activityMatch && method === 'GET') {
    refreshActivities();
    const activity = activities.find((entry) => entry.activityId === Number(activityMatch[1]));
    if (!activity || activity.status === 4) return fail(res, 400, '活动不存在或已取消');
    return ok(res, activityDetail(activity, user));
  }

  const activityAction = /^\/social\/meal-activities\/(\d+)\/(join|quit|cancel|feedback)$/.exec(pathname);
  if (activityAction && method === 'POST') {
    if (!requireUser()) return;
    refreshActivities();
    const activity = activities.find((entry) => entry.activityId === Number(activityAction[1]));
    if (!activity) return fail(res, 400, '活动不存在');
    const action = activityAction[2];

    if (action === 'join') {
      if (activity.creatorId === user.id) return fail(res, 400, '不能报名自己发起的活动');
      if (activity.status === 5) return fail(res, 400, '报名已截止');
      const member = activity.members.find((entry) => entry.userId === user.id);
      if (member && member.status === 1) return fail(res, 400, '已经报名过了');
      if (activity.status !== 0) return fail(res, 400, '活动不在报名中');
      if (activity.members.filter((entry) => entry.status === 1).length >= activity.maxMembers) {
        return fail(res, 400, '人数已满');
      }
      if (member) {
        member.status = 1;
        member.joinedAt = now();
      } else {
        activity.members.push({ userId: user.id, role: 0, status: 1, joinedAt: now() });
      }
      const count = activity.members.filter((entry) => entry.status === 1).length;
      if (count >= activity.maxMembers) activity.status = 1;
      return ok(res, { activityId: activity.activityId, joined: true, currentMembers: count, status: activity.status });
    }

    if (action === 'quit') {
      if (activity.creatorId === user.id) return fail(res, 400, '发起人请取消活动');
      const member = activity.members.find((entry) => entry.userId === user.id && entry.status === 1);
      if (!member) return fail(res, 400, '你还没有报名');
      member.status = 2;
      const count = activity.members.filter((entry) => entry.status === 1).length;
      if (activity.status === 1) activity.status = 0;
      return ok(res, { activityId: activity.activityId, joined: false, currentMembers: count, status: activity.status });
    }

    if (action === 'cancel') {
      if (activity.creatorId !== user.id) return fail(res, 400, '只有发起人可以取消');
      activity.status = 4;
      return ok(res, { activityId: activity.activityId, status: 4 });
    }

    if (action === 'feedback') {
      const isMember = activity.members.some(
        (entry) => entry.userId === user.id && entry.status === 1,
      );
      if (!isMember) return fail(res, 400, '只有参加过活动的人可以反馈');
      const score = Number(body.score);
      if (!score || score < 1 || score > 5) return fail(res, 400, '评分 1-5');
      const feedback = {
        feedbackId: feedbacks.length + 1,
        activityId: activity.activityId,
        fromUserId: user.id,
        fromNickname: user.nickname,
        toUserId: body.toUserId ? Number(body.toUserId) : null,
        score,
        content: body.content || null,
        createdAt: now(),
      };
      feedbacks.push(feedback);
      return ok(res, { feedbackId: feedback.feedbackId, activityId: activity.activityId });
    }
  }

  const membersMatch = /^\/social\/meal-activities\/(\d+)\/members$/.exec(pathname);
  if (membersMatch && method === 'GET') {
    refreshActivities();
    const activity = activities.find((entry) => entry.activityId === Number(membersMatch[1]));
    if (!activity) return fail(res, 400, '活动不存在');
    const list = activity.members
      .filter((entry) => entry.status !== 3)
      .map((entry) => {
        const memberUser = findUser(entry.userId);
        return {
          userId: entry.userId,
          nickname: memberUser?.nickname ?? `用户 ${entry.userId}`,
          avatarUrl: memberUser?.avatarUrl ?? null,
          role: entry.role,
          status: entry.status,
          joinedAt: entry.joinedAt,
        };
      });
    return ok(res, list);
  }

  const removeMemberMatch = /^\/social\/meal-activities\/(\d+)\/members\/(\d+)$/.exec(pathname);
  if (removeMemberMatch && method === 'DELETE') {
    if (!requireUser()) return;
    refreshActivities();
    const activity = activities.find((entry) => entry.activityId === Number(removeMemberMatch[1]));
    if (!activity) return fail(res, 400, '活动不存在');
    if (activity.creatorId !== user.id) return fail(res, 400, '只有发起人可以移出成员');
    const targetId = Number(removeMemberMatch[2]);
    const member = activity.members.find((entry) => entry.userId === targetId && entry.status === 1);
    if (!member) return fail(res, 400, '成员不存在');
    member.status = 3;
    const count = activity.members.filter((entry) => entry.status === 1).length;
    if (activity.status === 1) activity.status = 0;
    return ok(res, { activityId: activity.activityId, userId: targetId, currentMembers: count });
  }

  const feedbackMatch = /^\/social\/meal-activities\/(\d+)\/feedback$/.exec(pathname);
  if (feedbackMatch && method === 'GET') {
    if (!requireUser()) return;
    refreshActivities();
    const activityId = Number(feedbackMatch[1]);
    const activity = activities.find((entry) => entry.activityId === activityId);
    if (!activity) return fail(res, 400, '活动不存在');
    const isMember = activity.members.some(
      (entry) => entry.userId === user.id && entry.status === 1,
    );
    if (!isMember) return fail(res, 400, '只有参加过活动的人可以查看反馈');
    return ok(res, feedbacks.filter((entry) => entry.activityId === activityId));
  }

  /* -------- 商家 -------- */

  if (pathname === '/merchant/list' && method === 'GET') {
    return ok(
      res,
      merchants.filter((merchant) => merchant.auditStatus === 1 && merchant.status === 1),
    );
  }

  const merchantGet = /^\/merchant\/get\/(\d+)$/.exec(pathname);
  if (merchantGet && method === 'GET') {
    const merchant = merchants.find((entry) => entry.id === Number(merchantGet[1]));
    return ok(res, merchant ?? null);
  }

  if (pathname === '/merchant/mine' && method === 'GET') {
    if (!requireUser()) return;
    return ok(res, merchants.filter((merchant) => merchant.ownerUserId === user.id));
  }

  if (pathname === '/merchant/insert' && method === 'POST') {
    if (!requireUser()) return;
    const merchant = {
      id: Math.max(...merchants.map((entry) => entry.id)) + 1,
      ownerUserId: user.id,
      shopName: String(body.shopName ?? '').trim(),
      campusArea: String(body.campusArea ?? '').trim(),
      address: String(body.address ?? '').trim(),
      contactPhone: String(body.contactPhone ?? '').trim(),
      logoUrl: body.logoUrl || null,
      description: body.description || null,
      licenseImgUrl: body.licenseImgUrl || null,
      auditStatus: 0,
      auditRemark: null,
      auditedAt: null,
      auditedBy: null,
      status: 0,
      settledAt: null,
      createdAt: now(),
      updatedAt: now(),
      deleted: 0,
    };
    if (!merchant.shopName || !merchant.campusArea || !merchant.address) {
      return fail(res, 400, '店铺名称、区域、地址都要填');
    }
    merchants.push(merchant);
    return ok(res, 1);
  }

  if (pathname === '/merchant/update' && method === 'PUT') {
    if (!requireUser()) return;
    const merchant = merchants.find(
      (entry) => entry.id === Number(body.id) && entry.ownerUserId === user.id,
    );
    if (!merchant) return fail(res, 400, '店铺不存在');
    for (const field of ['shopName', 'campusArea', 'address', 'contactPhone', 'logoUrl', 'description', 'licenseImgUrl']) {
      if (body[field] !== undefined) merchant[field] = body[field];
    }
    merchant.updatedAt = now();
    return ok(res, 1);
  }

  const merchantDelete = /^\/merchant\/delete\/(\d+)$/.exec(pathname);
  if (merchantDelete && method === 'PUT') {
    if (!requireUser()) return;
    const id = Number(merchantDelete[1]);
    const index = merchants.findIndex((entry) => entry.id === id && entry.ownerUserId === user.id);
    if (index < 0) return fail(res, 400, '店铺不存在');
    merchants.splice(index, 1);
    return ok(res, 1);
  }

  if (pathname === '/merchant/listByCondition' && method === 'POST') {
    let list = merchants.slice();
    if (body.shopName) list = list.filter((merchant) => merchant.shopName.includes(body.shopName));
    if (body.shopAddress) list = list.filter((merchant) => (merchant.address ?? '').includes(body.shopAddress));
    if (body.auditStatus !== undefined && body.auditStatus !== null) {
      list = list.filter((merchant) => merchant.auditStatus === Number(body.auditStatus));
    }
    if (body.status !== undefined && body.status !== null) {
      list = list.filter((merchant) => merchant.status === Number(body.status));
    }
    return ok(res, list);
  }

  if (pathname === '/merchant/foods/save' && method === 'POST') {
    if (!requireUser()) return;
    const shop = merchants.find(
      (merchant) => merchant.ownerUserId === user.id && merchant.auditStatus === 1,
    );
    if (!shop) return fail(res, 400, '还没有审核通过的店铺');
    const food = {
      id: Math.max(...foods.map((entry) => entry.id)) + 1,
      merchantId: shop.id,
      shopName: shop.shopName,
      campusArea: shop.campusArea,
      categoryId: body.categoryId ?? null,
      name: String(body.name ?? '').trim(),
      foodType: '中餐',
      price: Number(body.price) || 0,
      stock: Number(body.stock) || 0,
      description: body.description || null,
      coverUrl: body.coverUrl || null,
      avgScore: null,
      reviewCount: 0,
      salesCount: 0,
      recommendTag: null,
      status: 1,
      tasteTags: body.tasteTags || null,
      ingredients: body.ingredients || null,
    };
    if (!food.name || food.price <= 0) return fail(res, 400, '菜品名称和价格不能为空');
    foods.push(food);
    return ok(res, food.id);
  }

  const foodUpdate = /^\/merchant\/foods\/update\/(\d+)$/.exec(pathname);
  if (foodUpdate && method === 'PUT') {
    if (!requireUser()) return;
    const food = foods.find((entry) => entry.id === Number(foodUpdate[1]));
    if (!food) return fail(res, 400, '菜品不存在');
    const shop = merchants.find((merchant) => merchant.id === food.merchantId);
    if (!shop || shop.ownerUserId !== user.id) return fail(res, 400, '没有权限');
    for (const field of ['name', 'price', 'stock', 'description', 'coverUrl', 'categoryId', 'tasteTags', 'ingredients']) {
      if (body[field] !== undefined) food[field] = body[field];
    }
    return ok(res, undefined);
  }

  const foodAction = /^\/merchant\/foods\/(delete|onshelf|offshelf)\/(\d+)$/.exec(pathname);
  if (foodAction && method === 'PUT') {
    if (!requireUser()) return;
    const food = foods.find((entry) => entry.id === Number(foodAction[2]));
    if (!food) return fail(res, 400, '菜品不存在');
    const shop = merchants.find((merchant) => merchant.id === food.merchantId);
    if (!shop || shop.ownerUserId !== user.id) return fail(res, 400, '没有权限');
    if (foodAction[1] === 'delete') {
      const index = foods.findIndex((entry) => entry.id === food.id);
      foods.splice(index, 1);
    } else if (foodAction[1] === 'onshelf') {
      food.status = 1;
    } else {
      food.status = 2;
    }
    return ok(res, undefined);
  }

  if (pathname === '/merchant/foods/mine' && method === 'GET') {
    if (!requireUser()) return;
    const myShops = merchants.filter((merchant) => merchant.ownerUserId === user.id).map((merchant) => merchant.id);
    let list = foods.filter((food) => myShops.includes(food.merchantId));
    if (query.status) list = list.filter((food) => food.status === Number(query.status));
    if (query.categoryId) list = list.filter((food) => food.categoryId === Number(query.categoryId));
    if (query.merchantId) list = list.filter((food) => food.merchantId === Number(query.merchantId));
    return ok(res, paginate(list.map(foodVO), query.page, query.size));
  }

  const merchantFood = /^\/merchant\/foods\/(\d+)$/.exec(pathname);
  if (merchantFood && method === 'GET') {
    const food = foods.find((entry) => entry.id === Number(merchantFood[1]));
    if (!food) return fail(res, 400, '菜品不存在');
    return ok(res, foodVO(food));
  }

  const merchantFoodReviews = /^\/merchant\/foods\/(\d+)\/reviews$/.exec(pathname);
  if (merchantFoodReviews && method === 'GET') {
    const foodId = Number(merchantFoodReviews[1]);
    const list = reviews
      .filter((review) => review.foodId === foodId)
      .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
    return ok(res, paginate(list, query.page, query.size));
  }

  /* -------- 订单 -------- */

  if (pathname === '/order/orders' && method === 'POST') {
    if (!requireUser()) return;
    const items = Array.isArray(body.items) ? body.items : [];
    if (!items.length) return fail(res, 400, '订单不能为空');
    const lines = [];
    let merchantId = null;
    for (const item of items) {
      const food = foods.find((entry) => entry.id === Number(item.foodId));
      if (!food) return fail(res, 400, '菜品不存在');
      if (merchantId === null) merchantId = food.merchantId;
      if (food.merchantId !== merchantId) return fail(res, 400, '菜品必须来自同一家店');
      const quantity = Number(item.quantity) || 1;
      lines.push({
        foodId: food.id,
        foodName: food.name,
        unitPrice: food.price,
        quantity,
        amount: Number((food.price * quantity).toFixed(2)),
      });
    }
    if (Number(body.deliveryType) === 2 && !String(body.deliveryAddress ?? '').trim()) {
      return fail(res, 400, '配送到寝需要填写地址');
    }
    const merchant = merchants.find((entry) => entry.id === merchantId);
    const total = lines.reduce((sum, line) => sum + line.amount, 0);
    const orderId = Math.max(...orders.map((entry) => entry.orderId)) + 1;
    const order = {
      orderId,
      orderNo: String(Date.now()),
      userId: user.id,
      merchantId,
      shopName: merchant?.shopName ?? '',
      items: lines,
      totalAmount: total,
      payAmount: total,
      deliveryType: Number(body.deliveryType) || 1,
      deliveryAddress: body.deliveryAddress || null,
      remark: body.remark || null,
      status: 'PAID',
      cancelReason: null,
      paidAt: now(),
      acceptedAt: null,
      completedAt: null,
      cancelledAt: null,
      createdAt: now(),
    };
    orders.push(order);
    return ok(res, { orderId, orderNo: order.orderNo, status: 'PAID', payAmount: total });
  }

  if (pathname === '/order/orders' && method === 'GET') {
    if (!requireUser()) return;
    let list = orders.filter((order) => order.userId === user.id);
    if (query.status === 'ONGOING') {
      list = list.filter((order) => ['PAID', 'ACCEPTED', 'DELIVERING'].includes(order.status));
    } else if (query.status) {
      list = list.filter((order) => order.status === query.status);
    }
    list = list.slice().sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
    return ok(res, paginate(list.map(orderSummary), query.page, query.size));
  }

  if (pathname === '/order/merchant/orders/stats' && method === 'GET') {
    if (!requireUser()) return;
    const myShops = merchants.filter((merchant) => merchant.ownerUserId === user.id).map((merchant) => merchant.id);
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    const toDate = parseDateOnly(query.to, today);
    const fromDate = parseDateOnly(query.from, new Date(toDate.getTime() - 6 * 86400000));
    if (fromDate.getTime() > toDate.getTime()) return fail(res, 400, '开始日期不能晚于结束日期');
    if (Math.round((toDate.getTime() - fromDate.getTime()) / 86400000) > 365) {
      return fail(res, 400, '统计跨度不能超过 366 天');
    }

    const start = fromDate.getTime();
    const end = toDate.getTime() + 86400000;
    const validStatuses = ['PAID', 'ACCEPTED', 'DELIVERING', 'COMPLETED'];
    const scoped = orders.filter(
      (order) =>
        myShops.includes(order.merchantId) &&
        validStatuses.includes(order.status) &&
        new Date(order.createdAt).getTime() >= start &&
        new Date(order.createdAt).getTime() < end,
    );

    const dailyMap = new Map();
    for (let time = start; time < end; time += 86400000) {
      const key = dateOnly(new Date(time));
      dailyMap.set(key, { statDate: key, orderCount: 0, payAmount: 0 });
    }
    let payAmount = 0;
    for (const order of scoped) {
      payAmount += order.payAmount;
      const row = dailyMap.get(String(order.createdAt).slice(0, 10));
      if (row) {
        row.orderCount += 1;
        row.payAmount = Number((row.payAmount + order.payAmount).toFixed(2));
      }
    }

    const categoryMap = new Map();
    const foodMap = new Map();
    for (const order of scoped) {
      for (const item of order.items ?? []) {
        const food = foods.find((entry) => entry.id === item.foodId);
        const categoryName = food ? categoryNameOf(food.categoryId) : '未分类';
        const category = categoryMap.get(categoryName) ?? { categoryName, quantity: 0, amount: 0 };
        category.quantity += item.quantity;
        category.amount = Number((category.amount + item.amount).toFixed(2));
        categoryMap.set(categoryName, category);

        const foodKey = item.foodId ?? item.foodName;
        const row =
          foodMap.get(foodKey) ?? {
            foodId: item.foodId,
            foodName: item.foodName,
            categoryName,
            orderCount: 0,
            quantity: 0,
            amount: 0,
            orderIds: new Set(),
          };
        row.quantity += item.quantity;
        row.amount = Number((row.amount + item.amount).toFixed(2));
        row.orderIds.add(order.orderId);
        row.orderCount = row.orderIds.size;
        foodMap.set(foodKey, row);
      }
    }

    const categories = [...categoryMap.values()].sort((a, b) => b.quantity - a.quantity);
    const foodsDetail = [...foodMap.values()]
      .map(({ orderIds, ...rest }) => rest)
      .sort((a, b) => b.quantity - a.quantity || b.amount - a.amount);
    const pendingCount = orders.filter(
      (order) => myShops.includes(order.merchantId) && order.status === 'PAID',
    ).length;
    return ok(res, {
      from: dateOnly(fromDate),
      to: dateOnly(toDate),
      orderCount: scoped.length,
      payAmount: Number(payAmount.toFixed(2)),
      pendingCount,
      daily: [...dailyMap.values()],
      categories,
      topFoods: foodsDetail.slice(0, 8),
      foods: foodsDetail,
    });
  }

  if (pathname === '/order/merchant/orders' && method === 'GET') {
    if (!requireUser()) return;
    const myShops = merchants.filter((merchant) => merchant.ownerUserId === user.id).map((merchant) => merchant.id);
    let list = orders.filter((order) => myShops.includes(order.merchantId));
    if (query.status) list = list.filter((order) => order.status === query.status);
    list = list.slice().sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
    return ok(res, paginate(list.map(orderSummary), query.page, query.size));
  }

  const orderDetail = /^\/order\/orders\/(\d+)$/.exec(pathname);
  if (orderDetail && method === 'GET') {
    if (!requireUser()) return;
    const order = orders.find(
      (entry) => entry.orderId === Number(orderDetail[1]) && entry.userId === user.id,
    );
    if (!order) return fail(res, 400, '订单不存在');
    return ok(res, order);
  }

  const merchantOrderAction = /^\/order\/merchant\/orders\/(\d+)\/(accept|deliver|cancel|complete)$/.exec(pathname);
  if (merchantOrderAction && method === 'POST') {
    if (!requireUser()) return;
    const order = orders.find((entry) => entry.orderId === Number(merchantOrderAction[1]));
    if (!order) return fail(res, 400, '订单不存在');
    const shop = merchants.find((merchant) => merchant.id === order.merchantId);
    if (!shop || shop.ownerUserId !== user.id) return fail(res, 400, '没有权限');
    const action = merchantOrderAction[2];
    if (action === 'accept') {
      if (order.status !== 'PAID') return fail(res, 400, '当前状态不能接单');
      order.status = 'ACCEPTED';
      order.acceptedAt = now();
    }
    if (action === 'deliver') {
      if (order.status !== 'ACCEPTED') return fail(res, 400, '只有已接单的订单可以开始配送');
      order.status = 'DELIVERING';
    }
    if (action === 'complete') {
      if (order.status !== 'DELIVERING') return fail(res, 400, '只有配送中的订单可以完成');
      order.status = 'COMPLETED';
      order.completedAt = now();
    }
    if (action === 'cancel') {
      if (!['PAID', 'ACCEPTED'].includes(order.status)) return fail(res, 400, '当前状态不能取消');
      order.status = 'CANCELLED';
      order.cancelledAt = now();
      order.cancelReason = '商家取消';
    }
    return ok(res, undefined);
  }

  /* -------- 平台管理 -------- */

  if (pathname === '/admin/merchants/pending' && method === 'GET') {
    if (!requireUser()) return;
    if (user.roleId !== 3) return fail(res, 403, '需要管理员权限');
    return ok(res, merchants.filter((merchant) => merchant.auditStatus === 0));
  }

  if (pathname === '/admin/merchants' && method === 'POST') {
    if (!requireUser()) return;
    if (user.roleId !== 3) return fail(res, 403, '需要管理员权限');
    const ownerUserId = Number(body.ownerUserId);
    const owner = findUser(ownerUserId);
    if (!owner) return fail(res, 400, '店主用户不存在');
    const merchant = {
      id: Math.max(...merchants.map((entry) => entry.id)) + 1,
      ownerUserId,
      shopName: String(body.shopName ?? '').trim(),
      campusArea: String(body.campusArea ?? '').trim(),
      address: String(body.address ?? '').trim(),
      contactPhone: String(body.contactPhone ?? '').trim(),
      logoUrl: body.logoUrl || null,
      description: body.description || null,
      licenseImgUrl: body.licenseImgUrl || null,
      auditStatus: 1,
      auditRemark: '管理员直接建店',
      auditedAt: now(),
      auditedBy: user.id,
      status: 1,
      settledAt: now(),
      createdAt: now(),
      updatedAt: now(),
      deleted: 0,
    };
    merchants.push(merchant);
    owner.roleId = 2;
    return ok(res, merchant);
  }

  const approveMatch = /^\/admin\/merchants\/(\d+)\/approve$/.exec(pathname);
  if (approveMatch && method === 'PUT') {
    if (!requireUser()) return;
    if (user.roleId !== 3) return fail(res, 403, '需要管理员权限');
    const merchant = merchants.find((entry) => entry.id === Number(approveMatch[1]));
    if (!merchant) return fail(res, 400, '店铺不存在');
    merchant.auditStatus = 1;
    merchant.auditRemark = query.auditRemark || null;
    merchant.auditedAt = now();
    merchant.auditedBy = user.id;
    merchant.status = 1;
    merchant.settledAt = now();
    merchant.updatedAt = now();
    const owner = findUser(merchant.ownerUserId);
    if (owner) owner.roleId = 2;
    return ok(res, merchant);
  }

  const rejectMatch = /^\/admin\/merchants\/(\d+)\/reject$/.exec(pathname);
  if (rejectMatch && method === 'PUT') {
    if (!requireUser()) return;
    if (user.roleId !== 3) return fail(res, 403, '需要管理员权限');
    const merchant = merchants.find((entry) => entry.id === Number(rejectMatch[1]));
    if (!merchant) return fail(res, 400, '店铺不存在');
    if (!body.reason) return fail(res, 400, '驳回原因必须填写');
    merchant.auditStatus = 2;
    merchant.auditRemark = String(body.reason);
    merchant.auditedAt = now();
    merchant.auditedBy = user.id;
    merchant.updatedAt = now();
    return ok(res, merchant);
  }

  if (pathname === '/admin/users' && method === 'GET') {
    if (!requireUser()) return;
    if (user.roleId !== 3) return fail(res, 403, '需要管理员权限');
    let list = users.slice();
    if (query.keyword) {
      const keyword = String(query.keyword);
      list = list.filter(
        (entry) =>
          entry.nickname.includes(keyword) ||
          (entry.phone ?? '').includes(keyword) ||
          (entry.email ?? '').includes(keyword),
      );
    }
    if (query.status !== undefined && query.status !== '') {
      list = list.filter((entry) => entry.status === Number(query.status));
    }
    return ok(
      res,
      paginate(
        list.map((entry) => ({
          id: entry.id,
          nickname: entry.nickname,
          phone: entry.phone,
          email: entry.email,
          roleId: entry.roleId,
          status: entry.status,
        })),
        query.page,
        query.size,
      ),
    );
  }

  return fail(res, 404, `接口不存在：${method} ${pathname}`);
}

/* ------------------------------ 静态文件 + 入口 ------------------------------ */

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.ico': 'image/x-icon',
  '.json': 'application/json; charset=utf-8',
  '.woff2': 'font/woff2',
};

function serveStatic(req, res, url) {
  if (req.method !== 'GET' && req.method !== 'HEAD') return fail(res, 405, 'Method Not Allowed');
  let pathname = decodeURIComponent(url.pathname);
  if (pathname === '/') pathname = '/index.html';
  const target = path.normalize(path.join(DIST, pathname));
  if (!target.startsWith(DIST)) return fail(res, 403, 'Forbidden');

  let file = target;
  if (!fs.existsSync(file) || fs.statSync(file).isDirectory()) {
    file = path.join(DIST, 'index.html');
  }
  if (!fs.existsSync(file)) {
    res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
    res.end('前端还没构建：先运行 npm run build');
    return;
  }
  res.writeHead(200, {
    'Content-Type': MIME[path.extname(file).toLowerCase()] || 'application/octet-stream',
    'Cache-Control': file.endsWith('index.html') ? 'no-cache' : 'public, max-age=3600',
  });
  fs.createReadStream(file).pipe(res);
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);

  if (req.method === 'OPTIONS') {
    res.writeHead(204, {
      'Access-Control-Allow-Origin': '*',
      'Access-Control-Allow-Headers': 'Content-Type, Authorization',
      'Access-Control-Allow-Methods': 'GET, POST, PUT, DELETE, OPTIONS',
    });
    res.end();
    return;
  }

  // 仅用于本地截图 / 演示：写入演示账号的 localStorage 后跳到目标页
  if (url.pathname === '/__demo/login') {
    const role = url.searchParams.get('role') || 'student';
    const accounts = {
      student: { id: 1, nickname: '小杨', roleId: 1 },
      merchant: { id: 8, nickname: '一食堂窗口', roleId: 2 },
      admin: { id: 9, nickname: '平台管理员', roleId: 3 },
    };
    const account = accounts[role] || accounts.student;
    const next = url.searchParams.get('next') || '/';
    const safeNext = next.startsWith('/') && !next.startsWith('//') ? next : '/';
    const token = `demo-token-${account.id}`;
    const userJson = JSON.stringify(account);
    res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-store' });
    res.end(`<!doctype html><meta charset="utf-8"><title>demo login</title>
<script>
localStorage.setItem('campus_food_token', ${JSON.stringify(token)});
localStorage.setItem('campus_food_user', ${JSON.stringify(userJson)});
location.replace(${JSON.stringify(safeNext)});
</script>`);
    return;
  }

  if (url.pathname === '/api' || url.pathname.startsWith('/api/')) {
    try {
      await handleApi(req, res, url);
    } catch (error) {
      console.error(error);
      if (!res.headersSent) fail(res, 500, '模拟服务内部错误');
    }
    return;
  }

  if (fs.existsSync(DIST)) {
    serveStatic(req, res, url);
    return;
  }

  if (url.pathname === '/') {
    res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
    res.end('<h1>校园食光模拟接口</h1><p>API 已启动：http://localhost:' + PORT + '/api/food/list</p>');
    return;
  }

  fail(res, 404, 'Not Found');
});

/* ------------------------------ WebSocket 实时通知 ------------------------------ */

const wsClients = new Map();

function wsSendText(socket, text) {
  const payload = Buffer.from(text, 'utf8');
  let header;
  if (payload.length < 126) {
    header = Buffer.from([0x81, payload.length]);
  } else if (payload.length < 65536) {
    header = Buffer.alloc(4);
    header[0] = 0x81;
    header[1] = 126;
    header.writeUInt16BE(payload.length, 2);
  } else {
    header = Buffer.alloc(10);
    header[0] = 0x81;
    header[1] = 127;
    header.writeBigUInt64BE(BigInt(payload.length), 2);
  }
  try {
    socket.write(Buffer.concat([header, payload]));
    return true;
  } catch {
    return false;
  }
}

/** 向某个用户的全部 WebSocket 连接推送 JSON 事件 */
function notifyUser(userId, payload) {
  const clients = wsClients.get(Number(userId));
  if (!clients || clients.size === 0) return;
  const text = JSON.stringify(payload);
  for (const socket of [...clients]) {
    if (socket.destroyed) {
      clients.delete(socket);
      continue;
    }
    if (!wsSendText(socket, text)) {
      clients.delete(socket);
      try {
        socket.destroy();
      } catch {
        // 连接已断开时忽略
      }
    }
  }
  if (clients.size === 0) wsClients.delete(Number(userId));
}

server.on('upgrade', (req, socket) => {
  const url = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);
  if (url.pathname !== '/api/ws/notifications') {
    socket.write('HTTP/1.1 404 Not Found\r\nConnection: close\r\n\r\n');
    socket.destroy();
    return;
  }
  const token = url.searchParams.get('token') || '';
  const match = /^demo-token-(\d+)$/.exec(token);
  const user = match ? findUser(Number(match[1])) : null;
  if (!user) {
    socket.write('HTTP/1.1 401 Unauthorized\r\nConnection: close\r\n\r\n');
    socket.destroy();
    return;
  }
  const key = req.headers['sec-websocket-key'];
  if (!key) {
    socket.destroy();
    return;
  }
  const accept = createHash('sha1')
    .update(`${key}258EAFA5-E914-47DA-95CA-C5AB0DC85B11`)
    .digest('base64');
  socket.write(
    [
      'HTTP/1.1 101 Switching Protocols',
      'Upgrade: websocket',
      'Connection: Upgrade',
      `Sec-WebSocket-Accept: ${accept}`,
      '',
      '',
    ].join('\r\n'),
  );
  socket.setNoDelay(true);

  const clients = wsClients.get(user.id) ?? new Set();
  clients.add(socket);
  wsClients.set(user.id, clients);

  let buffer = Buffer.alloc(0);
  let cleaned = false;
  const cleanup = () => {
    if (cleaned) return;
    cleaned = true;
    const set = wsClients.get(user.id);
    if (set) {
      set.delete(socket);
      if (set.size === 0) wsClients.delete(user.id);
    }
  };
  socket.on('close', cleanup);
  socket.on('error', cleanup);
  socket.on('data', (chunk) => {
    buffer = Buffer.concat([buffer, chunk]);
    while (buffer.length >= 2) {
      const b1 = buffer[1];
      const opcode = buffer[0] & 0x0f;
      const masked = (b1 & 0x80) !== 0;
      let length = b1 & 0x7f;
      let offset = 2;
      if (length === 126) {
        if (buffer.length < 4) return;
        length = buffer.readUInt16BE(2);
        offset = 4;
      } else if (length === 127) {
        if (buffer.length < 10) return;
        const big = buffer.readBigUInt64BE(2);
        if (big > 1048576n) {
          socket.destroy();
          return;
        }
        length = Number(big);
        offset = 10;
      }
      let mask;
      if (masked) {
        if (buffer.length < offset + 4) return;
        mask = buffer.subarray(offset, offset + 4);
        offset += 4;
      }
      if (buffer.length < offset + length) return;
      let payload = buffer.subarray(offset, offset + length);
      if (masked) {
        payload = Buffer.from(payload);
        for (let i = 0; i < payload.length; i += 1) payload[i] ^= mask[i % 4];
      }
      buffer = buffer.subarray(offset + length);
      if (opcode === 0x8) {
        try {
          socket.write(Buffer.from([0x88, 0x00]));
        } catch {
          // 连接已断开时忽略
        }
        socket.end();
        cleanup();
        return;
      }
      if (opcode === 0x9) {
        const pong = Buffer.concat([Buffer.from([0x8a, payload.length]), payload]);
        try {
          socket.write(pong);
        } catch {
          // 连接已断开时忽略
        }
        continue;
      }
      if (opcode !== 0x1) continue;
      try {
        const data = JSON.parse(payload.toString('utf8'));
        if (data && data.type === 'PING') {
          wsSendText(socket, JSON.stringify({ type: 'PONG' }));
        }
      } catch {
        // 忽略无法解析的客户端消息
      }
    }
  });
});

server.listen(PORT, '127.0.0.1', () => {
  console.log(`[campus-food] demo server: http://127.0.0.1:${PORT}`);
  console.log(`[campus-food] API base:    http://127.0.0.1:${PORT}/api`);
  if (fs.existsSync(DIST)) console.log(`[campus-food] static dist:  http://127.0.0.1:${PORT}`);
});
