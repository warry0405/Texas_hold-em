<script setup lang="ts">
import { computed } from 'vue'
import type { MatchResult } from '../contracts/generated/contracts'
import { handNames, resultHeading, signedChips, type HandReview } from '../game/presentation'
import CardFace from './CardFace.vue'

const props = defineProps<{
  review: HandReview
  current: boolean
  matchResult: MatchResult | null
}>()
const heading = computed(() => resultHeading(props.review.result, props.review.participants))
const winners = computed(() => new Set(props.review.result.pots.flatMap((pot) => pot.winnerSeats)))
const totalAward = computed(() =>
  props.review.result.pots.reduce((sum, pot) => sum + pot.amount, 0),
)
const selfResult = computed(() =>
  props.review.result.seatResults.find((row) => row.seat === props.review.selfSeat),
)
function name(seat: number) {
  return props.review.participants.find((p) => p.seat === seat)?.nickname ?? `座位 ${seat + 1}`
}
const matchLabel = computed(() =>
  props.matchResult?.status === 'ABORTED'
    ? '本场中止'
    : props.matchResult?.endReason === 'SURRENDER'
      ? '本场认输结束'
      : props.matchResult?.endReason === 'DISCONNECT'
        ? '本场因断线结束'
        : '本场比赛结束',
)
</script>

<template>
  <details class="hand-review" :class="{ 'current-result': current }" :open="current">
    <summary>
      <span class="review-symbol" aria-hidden="true">✦</span>
      <span class="review-summary-copy">
        <small>{{ current ? '本手结算' : '上一手回看' }} · 第 {{ review.result.handNo }} 手</small>
        <strong>{{ heading }}</strong>
      </span>
      <span
        v-if="selfResult"
        class="review-self-net"
        :class="{ positive: selfResult.netChange > 0, negative: selfResult.netChange < 0 }"
      >
        <small>你的净变化</small><b>{{ signedChips(selfResult.netChange) }}</b>
      </span>
      <span class="review-toggle" aria-hidden="true">⌄</span>
    </summary>
    <div class="review-content">
      <div class="settlement-explanation">
        <p>
          {{
            review.result.endReason === 'FOLD'
              ? '其余玩家弃牌，本手无需摊牌；未公开的底牌保持隐藏。'
              : '摊牌比牌：以服务端确认的最佳五张牌比较牌力，同牌力时按底池结果分配。'
          }}
        </p>
        <span
          >底池分配 <b>{{ totalAward.toLocaleString() }}</b></span
        >
      </div>
      <div class="review-hands">
        <article
          v-for="row in review.result.seatResults"
          :key="row.seat"
          :class="{ 'awarded-hand': winners.has(row.seat) }"
        >
          <div class="review-player-heading">
            <strong
              >{{ name(row.seat) }} <small v-if="row.seat === review.selfSeat">你</small></strong
            >
            <span
              >{{ row.handCategory === null ? '未公开牌型' : handNames[row.handCategory]
              }}<b v-if="winners.has(row.seat)">获分</b></span
            >
          </div>
          <div v-if="row.bestFive" class="best-five" :aria-label="name(row.seat) + '的最佳五张牌'">
            <CardFace v-for="card in row.bestFive" :key="card" :card="card" small />
          </div>
          <p v-else class="unrevealed-hand">底牌未公开，不推测对手牌力</p>
          <small v-if="row.bestFive" class="best-five-label">最佳五张 · 按服务端结果展示</small>
        </article>
      </div>
      <div class="settlement-ledger">
        <table>
          <caption>
            本手筹码收支
          </caption>
          <thead>
            <tr>
              <th scope="col">玩家</th>
              <th scope="col">投入</th>
              <th scope="col">退回</th>
              <th scope="col">获分</th>
              <th scope="col">净变化</th>
              <th scope="col">结束筹码</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in review.result.seatResults" :key="row.seat">
              <th scope="row">{{ name(row.seat) }}</th>
              <td>{{ row.grossContribution.toLocaleString() }}</td>
              <td>{{ row.returned.toLocaleString() }}</td>
              <td>{{ row.awarded.toLocaleString() }}</td>
              <td :class="{ positive: row.netChange > 0, negative: row.netChange < 0 }">
                {{ signedChips(row.netChange) }}
              </td>
              <td>{{ row.endStack.toLocaleString() }}</td>
            </tr>
          </tbody>
        </table>
        <p>净变化 = 获分 + 退回 − 投入；退回为未被对手匹配的筹码。</p>
      </div>
      <div class="review-pots">
        <div v-for="pot in review.result.pots" :key="pot.potIndex">
          <span
            >{{ pot.potIndex === 0 ? '主池' : `边池 ${pot.potIndex}` }} ·
            {{ pot.amount.toLocaleString() }}</span
          >
          <strong v-for="award in pot.awards" :key="award.seat"
            >{{ name(award.seat) }} 分得 {{ award.amount.toLocaleString() }}</strong
          >
        </div>
      </div>
      <section v-if="matchResult" class="match-finish">
        <strong>{{ matchLabel }}</strong>
        <p v-if="matchResult.status === 'ABORTED'">本场未决胜负，不计胜负积分。</p>
        <p v-else>
          本场获胜：{{ matchResult.winnerSeats.map(name).join('、') }}。可在操作区重新准备。
        </p>
        <div v-for="standing in matchResult.standings" :key="standing.seat">
          <span
            >{{ name(standing.seat) }} ·
            {{ standing.finishRank ? `第 ${standing.finishRank} 名` : '未定名次' }}</span
          >
          <b
            >{{ standing.currentStack.toLocaleString() }} 筹码<span v-if="standing.cashOutStack">
              · 已带走 {{ standing.cashOutStack.toLocaleString() }}</span
            ></b
          >
        </div>
      </section>
      <p class="review-footnote">
        {{
          current
            ? '换手由服务端自动推进；结果会保留在“上一手回看”。'
            : '这是上一手结算。回看不暂停当前回合；本页仅保留最近一手，刷新或离房不保存历史。'
        }}
      </p>
    </div>
  </details>
</template>
