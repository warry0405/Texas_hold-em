import { describe, expect, it } from 'vitest'
import { isServerMessage, validateModel } from './messageValidation'

const ready = {
  protocolVersion: '1.0',
  type: 'CONNECTION_READY',
  requestId: null,
  roomId: null,
  stateVersion: null,
  serverTime: '2026-10-18T02:00:00.000Z',
  data: { userId: '101', currentRoomId: null },
}
const ack = {
  protocolVersion: '1.0',
  type: 'COMMAND_ACK',
  requestId: 'a0000000-0000-4000-8000-000000000001',
  roomId: 'a0000000-0000-4000-8000-000000000002',
  stateVersion: 1,
  serverTime: '2026-10-18T02:00:00.000Z',
  data: { status: 'ACCEPTED', code: 'OK', message: '已受理', acceptedVersion: 1 },
}
describe('Draft 2020-12 event validation', () => {
  it('accepts real event shape and rejects unknown extra fields', () => {
    expect(isServerMessage(ready)).toBe(true)
    expect(isServerMessage({ ...ready, internalDeck: ['As'] })).toBe(false)
    expect(isServerMessage({ ...ready, serverTime: 'not-a-date' })).toBe(false)
  })
  it('enforces original conditional ACK rules not expressible by generated TS', () => {
    expect(isServerMessage(ack)).toBe(true)
    expect(isServerMessage({ ...ack, data: { ...ack.data, acceptedVersion: null } })).toBe(false)
    expect(isServerMessage({ ...ack, stateVersion: null })).toBe(false)
  })
  it('rejects future capacities and malformed demo sessions', () => {
    expect(
      validateModel('DemoCreateRoomRequest', {
        name: '练习桌',
        mode: 'HUMAN_VS_BOT',
        tableCapacity: 2,
      }),
    ).toBe(true)
    expect(
      validateModel('DemoCreateRoomRequest', {
        name: '练习桌',
        mode: 'HUMAN_VS_BOT',
        tableCapacity: 6,
      }),
    ).toBe(false)
    expect(
      validateModel('DemoSession', { userId: 101, nickname: '旅人', currentRoomId: null }),
    ).toBe(false)
  })
})
