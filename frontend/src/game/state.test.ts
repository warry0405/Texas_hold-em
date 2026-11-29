import { describe, expect, it } from 'vitest'
import { actionPayload, acceptVersion, connectionAfterClose, RoomContext } from './state'
import type { LegalActions } from '../contracts/generated/contracts'

const legal: LegalActions = {
  types: ['BET', 'RAISE', 'CALL', 'FOLD', 'ALL_IN'],
  callCost: 20,
  minBetTo: 20,
  minRaiseTo: 60,
  maxRaiseTo: 1000,
}
describe('Server-authoritative action and room boundaries', () => {
  it('sends raiseTo only for BET/RAISE and preserves accumulated target', () => {
    expect(actionPayload('RAISE', legal, 60)).toEqual({ actionType: 'RAISE', raiseTo: 60 })
    expect(actionPayload('CALL', legal, 300)).toEqual({ actionType: 'CALL' })
    expect(actionPayload('ALL_IN', legal, 1000)).toEqual({ actionType: 'ALL_IN' })
  })
  it('rejects fractional, under-minimum, over-maximum and unavailable actions', () => {
    for (const amount of [59, 1001, 60.5, NaN])
      expect(() => actionPayload('RAISE', legal, amount)).toThrow()
    expect(() => actionPayload('CHECK', legal)).toThrow()
    expect(actionPayload('BET', legal, 20)).toEqual({ actionType: 'BET', raiseTo: 20 })
    expect(actionPayload('RAISE', legal, 1000)).toEqual({ actionType: 'RAISE', raiseTo: 1000 })
  })
  it('does not let a delayed HTTP snapshot overwrite newer WS state', () => {
    expect(acceptVersion(9, 8)).toBe(false)
    expect(acceptVersion(9, 9)).toBe(true)
    expect(acceptVersion(9, 10)).toBe(true)
  })
  it('stops reconnecting a connection replaced with close 4001', () => {
    expect(connectionAfterClose(4001)).toEqual({ status: 'REPLACED', reconnect: false })
    expect(connectionAfterClose(4003)).toEqual({ status: 'SESSION_EXPIRED', reconnect: false })
    expect(connectionAfterClose(1006)).toEqual({ status: 'RECONNECTING', reconnect: true })
  })
  it('ignores old leave receipts and ACK after rejoining the same room', () => {
    const context = new RoomContext()
    const first = context.enter('room')
    context.request('leave-old')
    expect(context.finishLeave('room', 'leave-old')).toBe(true)
    expect(context.matches('room', first)).toBe(false)
    const second = context.enter('room')
    expect(second).toBeGreaterThan(first)
    expect(context.finishLeave('room', 'leave-old')).toBe(false)
    expect(context.acceptsRequest('leave-old')).toBe(false)
    expect(context.matches('room', second)).toBe(true)
  })
})
