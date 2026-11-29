import { describe, expect, it } from 'vitest'
import type { HandResult, LegalActions, RoomSnapshot } from '../contracts/generated/contracts'
import { captureReview, resultHeading, shortcutTarget } from './presentation'

const legal: LegalActions = {
  types: ['FOLD', 'CALL', 'RAISE', 'ALL_IN'],
  callCost: 20,
  minBetTo: null,
  minRaiseTo: 60,
  maxRaiseTo: 1000,
}
const result: HandResult = {
  handId: '102',
  handNo: 1,
  endReason: 'SHOWDOWN',
  board: ['Ah', 'Kh', 'Qh', 'Jh', 'Th'],
  revealedHoles: [],
  pots: [
    {
      potIndex: 0,
      capContribution: 100,
      amount: 200,
      eligibleSeats: [0, 1],
      winnerSeats: [0, 1],
      awards: [
        { seat: 0, amount: 100 },
        { seat: 1, amount: 100 },
      ],
    },
  ],
  seatResults: [0, 1].map((seat) => ({
    seat,
    startStack: 1000,
    grossContribution: 100,
    returned: 0,
    awarded: 100,
    netChange: 0,
    endStack: 1000,
    handCategory: 8,
    bestFive: ['Ah', 'Kh', 'Qh', 'Jh', 'Th'],
  })),
}
const participants = [
  { seat: 0, nickname: '甲' },
  { seat: 1, nickname: '乙' },
]
function snapshot(overrides: Partial<RoomSnapshot> = {}) {
  // Only fields consumed by the review projector; raw hole cards deliberately present.
  return {
    roomId: 'room-a',
    matchId: '101',
    selfSeat: 0,
    result,
    seats: participants.map((p) => ({ ...p, holeCards: ['2c', '3d'] })),
    ...overrides,
  } as RoomSnapshot
}
describe('Action target and receiver-specific hand review', () => {
  it('sizes pot shortcuts after calling and includes chips already on the street', () => {
    expect(shortcutTarget(legal, 20, 100, 0.5)).toBe(100)
    expect(shortcutTarget(legal, 20, 100, 1)).toBe(160)
  })
  it('clamps small pots and short-stack targets to server limits without inventing a raise', () => {
    expect(shortcutTarget(legal, 0, 5, 0.5)).toBe(60)
    expect(shortcutTarget({ ...legal, minRaiseTo: 70, maxRaiseTo: 70 }, 20, 100, 1)).toBe(70)
    expect(
      shortcutTarget({ ...legal, types: ['CALL'], minRaiseTo: null, maxRaiseTo: null }, 20, 100, 1),
    ).toBeNull()
  })
  it('uses BET limits on an unopened street', () => {
    expect(
      shortcutTarget(
        { ...legal, types: ['BET'], callCost: 0, minBetTo: 20, minRaiseTo: null },
        0,
        100,
        0.5,
      ),
    ).toBe(50)
  })
  it('keeps only the last received result and names across hands in the same match', () => {
    const review = captureReview(null, snapshot())
    expect(review?.result).toEqual(result)
    expect(captureReview(review, snapshot({ result: null, handId: '103' }))).toBe(review)
    expect(Object.keys(review!)).toEqual([
      'roomId',
      'matchId',
      'selfSeat',
      'participants',
      'result',
    ])
    expect(JSON.stringify(review)).not.toContain('holeCards')
  })
  it('clears review when room, match or own seat context changes', () => {
    const review = captureReview(null, snapshot())
    for (const change of [
      { roomId: 'room-b' },
      { matchId: '104' },
      { matchId: null },
      { selfSeat: 1 },
    ])
      expect(captureReview(review, snapshot({ ...change, result: null }))).toBeNull()
    const next = { ...result, handId: '103', handNo: 2 }
    expect(captureReview(review, snapshot({ result: next }))?.result.handId).toBe('103')
  })
  it('preserves the settled participant names when a same-hand snapshot releases a seat', () => {
    const review = captureReview(null, snapshot())
    const departed = snapshot()
    departed.seats = [departed.seats[0]!, null]
    const updated = captureReview(review, departed)
    expect(updated?.participants).toEqual(participants)
    expect(resultHeading(updated!.result, updated!.participants)).toBe('甲、乙 平分底池')
  })
  it('labels a split and a fold using server winner collections, never netChange guesses', () => {
    expect(resultHeading(result, participants)).toBe('甲、乙 平分底池')
    const fold = {
      ...result,
      endReason: 'FOLD' as const,
      pots: [{ ...result.pots[0]!, winnerSeats: [1], awards: [{ seat: 1, amount: 200 }] }],
    }
    expect(resultHeading(fold, participants)).toBe('乙 获胜 · 对手弃牌')
    expect(resultHeading({ ...fold, endReason: 'SHOWDOWN' }, participants)).toBe('乙 赢得本手')
  })
})
