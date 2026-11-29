import type { ClientMessage, ServerMessage } from '../contracts/generated/contracts'
import { connectionAfterClose } from '../game/state'
import { isServerMessage } from './messageValidation'

export class GameSocket {
  private socket?: WebSocket
  private revision = 0
  private reconnectTimer?: ReturnType<typeof setTimeout>
  private heartbeat?: ReturnType<typeof setInterval>
  private attempts = 0
  constructor(
    private event: (message: ServerMessage) => void,
    private status: (status: string) => void,
    private invalid: () => void,
  ) {}
  connect() {
    this.stop()
    const revision = this.revision
    this.status(this.attempts ? 'RECONNECTING' : 'CONNECTING')
    const socket = new WebSocket(
      `${location.protocol === 'https:' ? 'wss:' : 'ws:'}//${location.host}/ws/demo`,
    )
    this.socket = socket
    socket.onmessage = (event) => {
      if (revision !== this.revision) return
      let message: unknown
      try {
        message = JSON.parse(String(event.data))
      } catch {
        this.protocolError()
        return
      }
      if (!isServerMessage(message)) {
        this.protocolError()
        return
      }
      if (message.type === 'CONNECTION_READY') {
        this.attempts = 0
        this.status('LIVE')
      }
      this.event(message)
    }
    socket.onopen = () => {
      if (revision !== this.revision) return
      this.heartbeat = setInterval(
        () =>
          this.send({
            protocolVersion: '1.0',
            type: 'PING',
            requestId: crypto.randomUUID(),
            payload: { clientTime: new Date().toISOString() },
          }),
        20_000,
      )
    }
    socket.onclose = (event) => {
      if (revision !== this.revision) return
      clearInterval(this.heartbeat)
      const next = connectionAfterClose(event.code)
      this.status(next.status)
      if (next.reconnect)
        this.reconnectTimer = setTimeout(
          () => this.connect(),
          Math.min(8_000, 1000 * 2 ** this.attempts++),
        )
    }
  }
  send(message: ClientMessage): boolean {
    if (this.socket?.readyState !== WebSocket.OPEN) return false
    this.socket.send(JSON.stringify(message))
    return true
  }
  private protocolError() {
    this.stop()
    this.status('PROTOCOL_ERROR')
    this.invalid()
  }
  stop() {
    ++this.revision
    clearTimeout(this.reconnectTimer)
    clearInterval(this.heartbeat)
    this.socket?.close()
    this.socket = undefined
  }
}
