import { getAccessToken, refreshAccessToken, userManager } from './auth'

const API_URL = (import.meta.env.VITE_API_URL ?? 'http://127.0.0.1:8081').replace(/\/$/, '')

export interface Message {
  id: number
  authorName: string
  content: string
  createdAt: string
  /** Lời nhắn của người đang xem */
  mine: boolean
  /** Người đang xem xoá được (chủ lời nhắn, moderator hoặc admin) */
  canDelete: boolean
}

/** Một trang lời nhắn. `page` đếm từ 1; `totalPages` = 0 khi chưa có lời nhắn nào. */
export interface MessagePage {
  items: Message[]
  page: number
  size: number
  totalItems: number
  totalPages: number
}

export const PAGE_SIZE = 10

export interface Me {
  sub: string
  username: string | null
  name: string | null
  email: string | null
  roles: string[]
}

/** Lỗi từ API (ProblemDetail). `errors` là lỗi theo từng trường khi validate sai. */
export class ApiError extends Error {
  readonly status: number
  readonly errors: Record<string, string>

  constructor(status: number, message: string, errors: Record<string, string> = {}) {
    super(message)
    this.status = status
    this.errors = errors
  }
}

/**
 * Chỗ duy nhất gắn `Authorization: Bearer`. Có token thì luôn gửi (kể cả endpoint công khai, để API biết
 * lời nhắn nào của mình). API trả 401 thì lấy token mới một lần rồi thử lại; vẫn 401 thì coi như đã đăng xuất.
 */
async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const send = (token: string | null) => {
    const headers = new Headers(init.headers)
    if (init.body) headers.set('Content-Type', 'application/json')
    if (token) headers.set('Authorization', `Bearer ${token}`)
    return fetch(`${API_URL}${path}`, { ...init, headers })
  }

  const token = await getAccessToken()
  let response = await send(token)
  if (response.status === 401 && token) {
    const fresh = await refreshAccessToken()
    response = await send(fresh)
    if (response.status === 401) await userManager.removeUser()
  }

  if (!response.ok) {
    const problem = await response.json().catch(() => null)
    throw new ApiError(
      response.status,
      problem?.detail ?? `Lỗi ${response.status}`,
      problem?.errors ?? {},
    )
  }
  return response.status === 204 ? (undefined as T) : ((await response.json()) as T)
}

export const messagesApi = {
  list: (page: number) => request<MessagePage>(`/api/public/messages?page=${page}&size=${PAGE_SIZE}`),
  post: (content: string) => request<Message>('/api/messages', { method: 'POST', body: JSON.stringify({ content }) }),
  remove: (id: number) => request<void>(`/api/messages/${id}`, { method: 'DELETE' }),
}

export const meApi = {
  get: () => request<Me>('/api/me'),
}
