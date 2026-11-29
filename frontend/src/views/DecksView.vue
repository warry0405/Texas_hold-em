<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { api, ApiError } from '../api/client'
import type { DeckDetail, DeckSummary } from '../formal/types'

const decks = ref<DeckSummary[]>([])
const error = ref('')
const notice = ref('')
const busy = ref(false)
const editing = reactive({
  id: null as string | null,
  version: 0,
  name: '',
  description: '',
  order: '',
})

async function load() {
  try {
    const page = await api.get<{ items: DeckSummary[] }>('/deck-templates?page=1&pageSize=50')
    decks.value = page.items
    if (!editing.order) await resetForm()
  } catch (failure) {
    error.value = failure instanceof ApiError ? failure.message : '加载牌组失败'
  }
}

async function resetForm() {
  try {
    const system = await api.get<DeckDetail>('/deck-templates/101')
    editing.id = null
    editing.version = 0
    editing.name = '我的牌组'
    editing.description = ''
    editing.order = system.cardOrder.join(' ')
  } catch (failure) {
    error.value = failure instanceof ApiError ? failure.message : '加载系统模板失败'
  }
}

async function edit(deck: DeckSummary) {
  if (deck.isSystem) return
  try {
    const detail = await api.get<DeckDetail>(`/deck-templates/${deck.deckTemplateId}`)
    editing.id = detail.deckTemplateId
    editing.version = detail.version
    editing.name = detail.name
    editing.description = detail.description
    editing.order = detail.cardOrder.join(' ')
    notice.value = ''
    error.value = ''
  } catch (failure) {
    error.value = failure instanceof ApiError ? failure.message : '加载模板失败'
  }
}

async function save() {
  busy.value = true
  error.value = ''
  notice.value = ''
  const cardOrder = editing.order.split(/[\s,]+/).filter(Boolean)
  try {
    if (editing.id) {
      const saved = await api.patch<{ version: number }>(`/deck-templates/${editing.id}`, {
        name: editing.name.trim(),
        description: editing.description.trim(),
        cardOrder,
        expectedVersion: editing.version,
      })
      editing.version = saved.version
      notice.value = '模板已保存'
    } else {
      await api.post('/deck-templates', {
        name: editing.name.trim(),
        description: editing.description.trim(),
        cardOrder,
      })
      notice.value = '模板已创建'
      await resetForm()
    }
    await load()
  } catch (failure) {
    error.value = failure instanceof ApiError ? failure.message : '保存失败'
  } finally {
    busy.value = false
  }
}

async function remove(deck: DeckSummary) {
  if (!window.confirm(`删除模板「${deck.name}」？`)) return
  try {
    await api.delete(`/deck-templates/${deck.deckTemplateId}`)
    if (editing.id === deck.deckTemplateId) await resetForm()
    await load()
  } catch (failure) {
    error.value = failure instanceof ApiError ? failure.message : '删除失败'
  }
}

onMounted(load)
</script>

<template>
  <div class="f-panel">
    <div class="f-table-meta">
      <div>
        <h2>牌组模板</h2>
        <p class="f-muted">系统模板只读；个人模板最多 20 个，必须包含完整且不重复的 52 张牌。</p>
      </div>
      <button class="f-gold" type="button" @click="resetForm">新建模板</button>
    </div>
    <p v-if="error" class="f-error">{{ error }}</p>
    <p v-if="notice" class="f-notice">{{ notice }}</p>
    <div class="f-deck-list" style="margin-top: 14px">
      <div v-for="deck in decks" :key="deck.deckTemplateId" class="f-deck-item">
        <div>
          <strong>{{ deck.name }}</strong>
          <span v-if="deck.isSystem" class="f-tag" style="margin-left: 10px">系统</span>
          <p class="f-muted" style="margin: 4px 0 0">{{ deck.description || '暂无说明' }}</p>
        </div>
        <div class="f-row">
          <span class="f-muted">v{{ deck.version }} · {{ deck.cardCount }} 张</span>
          <button v-if="!deck.isSystem" class="f-gold" type="button" @click="edit(deck)">编辑</button>
          <button v-if="!deck.isSystem" class="f-danger" type="button" @click="remove(deck)">删除</button>
        </div>
      </div>
    </div>
  </div>

  <div class="f-panel">
    <h2>{{ editing.id ? '编辑模板' : '新建模板' }}</h2>
    <div class="f-row">
      <label class="f-field">
        <span>名称</span>
        <input v-model="editing.name" maxlength="30" />
      </label>
      <label class="f-field">
        <span>说明</span>
        <input v-model="editing.description" maxlength="200" />
      </label>
    </div>
    <label class="f-field" style="margin-top: 14px">
      <span>卡牌顺序（52 张，用空格或逗号分隔，例如 As Kd 7h）</span>
      <textarea v-model="editing.order" spellcheck="false" />
    </label>
    <div class="f-row" style="margin-top: 14px">
      <button class="f-primary" type="button" :disabled="busy" @click="save">保存模板</button>
      <button v-if="editing.id" class="f-ghost" type="button" style="color: var(--f-green); border-color: var(--f-line)" @click="resetForm">
        取消编辑
      </button>
    </div>
  </div>
</template>
