<script setup lang="ts">
import { useRouter } from 'vue-router';

const router = useRouter();
</script>

<template>
  <div class="page">
    <div class="not-found">
      <span class="not-found__emoji" aria-hidden="true">🍽️</span>
      <h1>404</h1>
      <p>这道菜好像没端上来。地址可能写错了，或者页面已经被下架。</p>
      <div class="not-found__actions">
        <el-button type="primary" @click="router.push('/')">回首页</el-button>
        <el-button @click="router.back()">返回上一页</el-button>
      </div>
    </div>
  </div>
</template>
