import type { ActionType, GAME_ACTIONCommand, LegalActions } from '../contracts/generated/contracts'
export function actionPayload(
  type: ActionType,
  legal: LegalActions,
  amount?: number,
): GAME_ACTIONCommand['payload'] {
  if (!legal.types.includes(type)) throw new Error('当前状态不允许该动作，请重新选择')
  if (type === 'BET' || type === 'RAISE') {
    const minimum = type === 'BET' ? legal.minBetTo : legal.minRaiseTo
    if (
      minimum === null ||
      legal.maxRaiseTo === null ||
      amount === undefined ||
      !Number.isSafeInteger(amount) ||
      amount < minimum ||
      amount > legal.maxRaiseTo
    )
      throw new Error(`请输入 ${minimum ?? '—'} 到 ${legal.maxRaiseTo ?? '—'} 之间的整数累计目标`)
    return { actionType: type, raiseTo: amount }
  }
  return { actionType: type }
}
export function acceptVersion(current: number | undefined, incoming: number) {
  return current === undefined || incoming >= current
}
export function connectionAfterClose(code: number): { status: string; reconnect: boolean } {
  if (code === 4001) return { status: 'REPLACED', reconnect: false }
  if (code === 4003) return { status: 'SESSION_EXPIRED', reconnect: false }
  return { status: 'RECONNECTING', reconnect: true }
}
export class RoomContext {
  private generation = 0
  private roomId: string | null = null
  private requests = new Map<string, { roomId: string; generation: number }>()
  enter(roomId: string) {
    this.roomId = roomId
    this.requests.clear()
    return ++this.generation
  }
  request(id: string) {
    if (this.roomId) this.requests.set(id, { roomId: this.roomId, generation: this.generation })
  }
  finishLeave(roomId: string, id: string) {
    const request = this.requests.get(id)
    if (!request || request.roomId !== roomId || !this.matches(roomId, request.generation))
      return false
    this.roomId = null
    this.requests.clear()
    return true
  }
  acceptsRequest(id: string) {
    const request = this.requests.get(id)
    return !!request && this.matches(request.roomId, request.generation)
  }
  matches(roomId: string, generation: number) {
    return this.roomId === roomId && this.generation === generation
  }
}
