<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { api, ApiError } from '../api/client'
import type { MatchDetail, MatchSummary } from '../formal/types'

interface HandDetail {
  summary: { handId: string; handNo: number; status: string; endReason: string | null; startedAt: string; endedAt: string | null }
  result: {
    handNo: number
    endReason: string
    board: string[]
    seatResults: { seat: number; handCategory: number | null; bestFive: string[] | null; netChange: number; endStack: number }[]
  } | null
  actions: { seq: number; seat: number; street: string; actionType: string; raiseTo: number | null; chipsPaid: number; source: string }[]
}

const matches = ref<MatchSummary[]>([])
const total = ref(0)
const selected = ref<MatchDetail | null>(null)
const hand = ref<HandDetail | null>(null)
const error = ref('')
const loading = ref(true)

const statusLabels: Record<string, string> = {
  ACTIVE: '进行中',
  COMPLETED: '已完成',
  FORFEITED: '认输/断线',
  ABORTED: '中止',
}
const actionLabels: Record<string, string> = {
  FOLD: '弃牌',
  CHECK: '过牌',
  CALL: '跟注',
  BET: '下注',
  RAISE: '加注',
  ALL_IN: '全下',
}

onMounted(async () => {
  try {
    const page = await api.get<{ items: MatchSummary[]; total: number }>('/history/matches?page=1&pageSize=20')
    matches.value = page.items
    total.value = page.total
  } catch (failure) {
    error.value = failure instanceof ApiError ? failure.message : '加载历史失败'
  } finally {
    loading.value = false
  }
})

async function openMatch(match: MatchSummary) {
  hand.value = null
  try {
    selected.value = await api.get<MatchDetail>(`/history/matches/${match.matchId}`)
  } catch (failure) {
    error.value = failure instanceof ApiError ? failure.message : '加载对局失败'
  }
}

async function openHand(handId: string) {
  try {
    hand.value = await api.get<HandDetail>(`/history/hands/${handId}`)
  } catch (failure) {
    error.value = failure instanceof ApiError ? failure.message : '加载手牌失败'
  }
}

function time(value: string | null) {
  return value ? new Date(value).toLocaleString() : '—'
}
</script>

<template>
  <div class="f-panel">
    <div class="f-table-meta">
      <div>
        <h2>对局历史</h2>
        <p class="f-muted">只显示你参与的对局，共 {{ total }} 场。</p>
      </div>
    </div>
    <p v-if="loading" class="f-muted">加载中…</p>
    <p v-if="error" class="f-error">{{ error }}</p>
    <table v-if="matches.length" class="f-table-list">
      <thead>
        <tr><th>时间</th><th>模式</th><th>结果</th><th>积分</th><th /></tr>
      </thead>
      <tbody>
        <tr v-for="match in matches" :key="match.matchId">
          <td>{{ time(match.startedAt) }}</td>
          <td>{{ match.mode === 'HUMAN_VS_BOT' ? '人机' : '真人' }}</td>
          <td>{{ statusLabels[match.status] ?? match.status }}{{ match.endReason ? ` · ${match.endReason}` : '' }}</td>
          <td>{{ match.pointsDelta > 0 ? `+${match.pointsDelta}` : '0' }}</td>
          <td><button class="f-gold" type="button" @click="openMatch(match)">查看</button></td>
        </tr>
      </tbody>
    </table>
    <p v-else-if="!loading" class="f-muted">还没有对局记录，去大厅开一桌吧。</p>
  </div>

  <div v-if="selected" class="f-panel">
    <div class="f-table-meta">
      <div>
        <h2>对局详情</h2>
        <p class="f-muted">
          {{ statusLabels[selected.summary.status] ?? selected.summary.status }} ·
          {{ time(selected.summary.startedAt) }} 开始
          <template v-if="selected.summary.endedAt"> · {{ time(selected.summary.endedAt) }} 结束</template>
        </p>
      </div>
    </div>
    <p class="f-muted">
      参与者：<span v-for="player in selected.participants" :key="player.seat" style="margin-right: 12px">
        {{ player.nickname }}{{ player.participantType === 'BOT' ? '（电脑）' : '' }}
      </span>
    </p>
    <div class="f-hand-list" style="margin-top: 14px">
      <button v-for="item in selected.hands" :key="item.handId" type="button" @click="openHand(item.handId)">
        <span>第 {{ item.handNo }} 手 · {{ item.endReason ?? item.status }}</span>
        <span class="f-muted">{{ actionLabels[item.endReason ?? ''] ?? '查看' }}</span>
      </button>
    </div>
  </div>

  <div v-if="hand" class="f-panel">
    <h2>第 {{ hand.summary.handNo }} 手</h2>
    <p class="f-muted">
      结束方式：{{ hand.summary.endReason ?? hand.summary.status }} · 公共牌：
      {{ hand.result?.board.join(' ') || '无' }}
    </p>
    <div v-if="hand.result" style="margin-top: 14px">
      <table class="f-table-list">
        <thead><tr><th>座位</th><th>牌型</th><th>最佳五张</th><th>净变化</th><th>结束筹码</th></tr></thead>
        <tbody>
          <tr v-for="row in hand.result.seatResults" :key="row.seat">
            <td>{{ row.seat + 1 }}</td>
            <td>{{ row.handCategory ?? '未公开' }}</td>
            <td>{{ row.bestFive?.join(' ') ?? '—' }}</td>
            <td>{{ row.netChange > 0 ? '+' : '' }}{{ row.netChange }}</td>
            <td>{{ row.endStack }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <h3 style="margin-top: 18px">动作</h3>
    <div class="f-actions">
      <span v-for="action in hand.actions" :key="action.seq">
        <b>{{ action.seq }} · {{ action.street }} · 座位 {{ action.seat + 1 }}</b>
        {{ actionLabels[action.actionType] ?? action.actionType }}
        <template v-if="action.raiseTo"> → {{ action.raiseTo }}</template>
        <em v-if="action.source === 'BOT'">（电脑）</em>
      </span>
      <p v-if="!hand.actions.length" class="f-muted">没有已保存的动作。</p>
    </div>
  </div>
</template>
