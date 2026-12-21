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

/**
 * Lỗi khi gọi API, message luôn là tiếng Việt để hiện thẳng cho người dùng.
 * `status` = 0 khi không kết nối được máy chủ. `errors` là lỗi theo từng trường khi validate sai.
 */
export class ApiError extends Error {
  readonly status: number
  readonly errors: Record<string, string>

  constructor(status: number, message: string, errors: Record<string, string> = {}) {
    super(message)
    this.status = status
    this.errors = errors
  }

  /** Máy chủ không chạy hoặc đang quá tải: nên hiện màn hình "tạm dừng" */
  get unavailable(): boolean {
    return this.status === 0 || this.status === 502 || this.status === 503 || this.status === 504
  }
}

export const OFFLINE_MESSAGE = 'Không kết nối được máy chủ Guestbook. Có thể máy chủ đang tạm dừng, thử lại sau ít phút.'

const STATUS_MESSAGE: Record<number, string> = {
  400: 'Yêu cầu không hợp lệ.',
  401: 'Phiên đăng nhập đã hết hạn, hãy đăng nhập lại.',
  403: 'Bạn không có quyền làm việc này.',
  404: 'Không tìm thấy, có thể lời nhắn đã bị xoá.',
  413: 'Nội dung quá dài.',
  429: 'Bạn thao tác nhanh quá, chờ một chút rồi thử lại.',
}

interface Problem {
  detail?: string
  errors?: Record<string, string>
}

/**
 * Câu báo lỗi tiếng Việt. Chỉ dùng detail của API ở chỗ Guestbook tự viết bằng tiếng Việt
 * (401, 403 ở SecurityConfig; 400 có `errors` ở ApiExceptionHandler). Lỗi mặc định khác của Spring
 * có detail tiếng Anh, nên dùng câu của frontend.
 */
function messageFor(status: number, problem: Problem | null): string {
  const ownDetail = status === 401 || status === 403 || (status === 400 && problem?.errors)
  if (ownDetail && problem?.detail) return problem.detail
  if (STATUS_MESSAGE[status]) return STATUS_MESSAGE[status]
  if (status >= 500) return 'Máy chủ Guestbook đang gặp sự cố, thử lại sau ít phút.'
  return `Có lỗi xảy ra (mã ${status}), thử lại sau.`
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
    return fetch(`${API_URL}${path}`, { ...init, headers }).catch(() => {
      // fetch chỉ báo "Failed to fetch" (tiếng Anh) khi mất kết nối: đổi thành lỗi có nghĩa
      throw new ApiError(0, OFFLINE_MESSAGE)
    })
  }

  const token = await getAccessToken()
  let response = await send(token)
  if (response.status === 401 && token) {
    const fresh = await refreshAccessToken()
    response = await send(fresh)
    if (response.status === 401) await userManager.removeUser()
  }

  if (!response.ok) {
    const problem = (await response.json().catch(() => null)) as Problem | null
    throw new ApiError(response.status, messageFor(response.status, problem), problem?.errors ?? {})
  }
  return response.status === 204 ? (undefined as T) : ((await response.json()) as T)
}

export const messagesApi = {
  list: (page: number) => request<MessagePage>(`/api/public/messages?page=${page}&size=${PAGE_SIZE}`),
  post: (content: string) => request<Message>('/api/messages', { method: 'POST', body: JSON.stringify({ content }) }),
  remove: (id: number) => request<void>(`/api/messages/${id}`, { method: 'DELETE' }),
}

/**
 * Máy chủ còn chạy không (Spring Actuator: API và database đều ổn thì trả UP). Không cần đăng nhập.
 * Trả về 'UP' chứ không phải undefined: TanStack Query coi dữ liệu undefined là lỗi.
 */
export async function checkServer(): Promise<'UP'> {
  const response = await fetch(`${API_URL}/actuator/health`, { headers: { accept: 'application/json' } }).catch(() => {
    throw new ApiError(0, OFFLINE_MESSAGE)
  })
  const body = (await response.json().catch(() => null)) as { status?: string } | null
  if (!response.ok || body?.status !== 'UP') throw new ApiError(503, OFFLINE_MESSAGE)
  return 'UP'
}

export const meApi = {
  get: () => request<Me>('/api/me'),
}
