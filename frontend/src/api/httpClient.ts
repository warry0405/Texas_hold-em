import type {
  DemoCapabilities,
  DemoSession,
  DemoSessionRequest,
  DemoCreateRoomRequest,
  JoinRoomRequest,
  RoomJoinedData,
  RoomSnapshot,
} from '../contracts/generated/contracts'
import { validateModel } from '../ws/messageValidation'

export class ApiError extends Error {
  constructor(
    public code: string,
    message: string,
    public traceId = '',
    public status = 0,
  ) {
    super(message)
  }
}
async function request<T>(path: string, model: string, body?: unknown): Promise<T> {
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), 10_000)
  try {
    const response = await fetch('/api/demo/v1' + path, {
      method: body === undefined ? 'GET' : 'POST',
      credentials: 'same-origin',
      headers: body === undefined ? {} : { 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: controller.signal,
    })
    const envelope: unknown = await response.json()
    if (
      !envelope ||
      typeof envelope !== 'object' ||
      !('code' in envelope) ||
      !('message' in envelope) ||
      !('data' in envelope) ||
      !('traceId' in envelope)
    )
      throw new ApiError('PROTOCOL_ERROR', '服务响应格式不正确，请稍后重试')
    if (!response.ok || envelope.code !== 'OK')
      throw new ApiError(
        String(envelope.code),
        String(envelope.message),
        String(envelope.traceId),
        response.status,
      )
    if (!validateModel(model, envelope.data))
      throw new ApiError(
        'PROTOCOL_ERROR',
        '收到的房间数据不符合接口契约，请刷新核实',
        String(envelope.traceId),
      )
    return envelope.data as T
  } catch (error) {
    if (error instanceof ApiError) throw error
    throw new ApiError(
      'NETWORK_ERROR',
      '连接服务失败或请求超时。请确认本地服务已启动，然后重试；请求可能已被服务受理。',
    )
  } finally {
    clearTimeout(timer)
  }
}
export const demoApi = {
  capabilities: () => request<DemoCapabilities>('/capabilities', 'DemoCapabilities'),
  getSession: () => request<DemoSession>('/session', 'DemoSession'),
  session: (body: DemoSessionRequest) => request<DemoSession>('/session', 'DemoSession', body),
  create: (body: DemoCreateRoomRequest) =>
    request<RoomJoinedData>('/rooms', 'RoomJoinedData', body),
  join: (body: JoinRoomRequest) => request<RoomJoinedData>('/rooms/join', 'RoomJoinedData', body),
  snapshot: (roomId: string) =>
    request<RoomSnapshot>('/rooms/' + encodeURIComponent(roomId), 'RoomSnapshot'),
}
