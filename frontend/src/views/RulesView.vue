<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { api, ApiError } from '../api/client'

interface RulesData {
  ruleVersion: string
  sections: { id: string; title: string; body: string }[]
}

const data = ref<RulesData | null>(null)
const error = ref('')

onMounted(async () => {
  try {
    data.value = await api.get<RulesData>('/rules')
  } catch (failure) {
    error.value = failure instanceof ApiError ? failure.message : '加载规则失败'
  }
})
</script>

<template>
  <div class="f-panel">
    <h2>规则说明</h2>
    <p class="f-muted">规则版本 {{ data?.ruleVersion ?? '—' }} · 与引擎实现保持一致</p>
    <p v-if="error" class="f-error">{{ error }}</p>
    <article v-for="section in data?.sections ?? []" :key="section.id" class="f-rule-section">
      <h3>{{ section.title }}</h3>
      <p>{{ section.body }}</p>
    </article>
  </div>
</template>
