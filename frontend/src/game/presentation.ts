import type { HandResult, LegalActions, RoomSnapshot } from '../contracts/generated/contracts'

export type ReviewParticipant = { seat: number; nickname: string }
export type HandReview = {
  roomId: string
  matchId: string
  selfSeat: number
  participants: ReviewParticipant[]
  result: HandResult
}

/** View arithmetic only. The server remains the source of legal bounds and settlement. */
export function shortcutTarget(
  legal: LegalActions,
  streetBet: number,
  pot: number,
  fraction: number,
): number | null {
  const minimum = legal.types.includes('BET')
    ? legal.minBetTo
    : legal.types.includes('RAISE')
      ? legal.minRaiseTo
      : null
  if (minimum === null || legal.maxRaiseTo === null) return null
  const target = streetBet + legal.callCost + Math.round((pot + legal.callCost) * fraction)
  return Math.min(legal.maxRaiseTo, Math.max(minimum, target))
}

export function captureReview(
  previous: HandReview | null,
  snapshot: RoomSnapshot,
): HandReview | null {
  if (!snapshot.matchId) return null
  const sameContext =
    previous?.roomId === snapshot.roomId &&
    previous.matchId === snapshot.matchId &&
    previous.selfSeat === snapshot.selfSeat
  if (snapshot.result) {
    const participants = snapshot.seats
      .filter((seat) => seat !== null)
      .map((seat) => ({ seat: seat.seat, nickname: seat.nickname }))
    // A terminal snapshot can arrive again after seats have been released.
    // Preserve the identities captured when this hand was first settled.
    const captured =
      sameContext && previous.result.handId === snapshot.result.handId ? previous.participants : []
    return {
      roomId: snapshot.roomId,
      matchId: snapshot.matchId,
      selfSeat: snapshot.selfSeat,
      participants: [
        ...captured,
        ...participants.filter((p) => !captured.some((existing) => existing.seat === p.seat)),
      ],
      result: structuredClone(snapshot.result),
    }
  }
  return sameContext ? previous : null
}

export function resultHeading(result: HandResult, participants: ReviewParticipant[]) {
  const winners = [...new Set(result.pots.flatMap((pot) => pot.winnerSeats))]
  const names = winners
    .map((seat) => participants.find((p) => p.seat === seat)?.nickname ?? `座位 ${seat + 1}`)
    .join('、')
  if (result.pots.length > 1) return '本手底池已分配'
  if (result.endReason === 'FOLD') return `${names} 获胜 · 对手弃牌`
  if (winners.length > 1) return `${names} 平分底池`
  return `${names} 赢得本手`
}

export const handNames = ['高牌', '一对', '两对', '三条', '顺子', '同花', '葫芦', '四条', '同花顺']
export function signedChips(value: number) {
  return `${value > 0 ? '+' : ''}${value.toLocaleString()}`
}
