<script setup lang="ts">
import { computed } from 'vue'
const props = defineProps<{ card?: string | null; small?: boolean; ghost?: boolean }>()
const suits: Record<string, string> = { s: '♠', h: '♥', d: '♦', c: '♣' }
const suit = computed(() => (props.card ? suits[props.card[1] ?? ''] : ''))
const rank = computed(() => (props.card?.[0] === 'T' ? '10' : props.card?.[0]))
const red = computed(() => props.card?.endsWith('h') || props.card?.endsWith('d'))
</script>
<template>
  <span
    class="playing-card"
    :class="{ small, red, back: !card && !ghost, ghost }"
    :aria-label="card ? `${rank}${suit}` : ghost ? '待发公共牌' : '未公开底牌'"
  >
    <template v-if="card"
      ><span class="card-corner"
        >{{ rank }}<b>{{ suit }}</b></span
      ><span class="card-suit">{{ suit }}</span
      ><span class="card-corner reversed"
        >{{ rank }}<b>{{ suit }}</b></span
      ></template
    >
    <span v-else-if="!ghost" class="card-back-symbol">♠</span
    ><span v-else class="card-ghost-symbol">♢</span>
  </span>
</template>
