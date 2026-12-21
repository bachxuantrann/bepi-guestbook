// Đăng nhập Guestbook qua Keycloak của OnlyBepi (realm onlybepi): Authorization Code + PKCE (S256),
// client public guestbook-web. Quy tắc: docs/auth-rules.md mục 6 trong repo OnlyBepi.
// Token chỉ giữ trong bộ nhớ. Mở trang thì hỏi Keycloak ngầm trong iframe (prompt=none): đã đăng nhập ở
// Showcase hay Console (còn session SSO) thì có người dùng ngay, không hỏi mật khẩu.
import { InMemoryWebStorage, UserManager, WebStorageStateStore, type UserManagerSettings } from 'oidc-client-ts'

const KEYCLOAK_REALM_URL = (import.meta.env.VITE_KEYCLOAK_URL ?? 'http://localhost:8180/realms/onlybepi').replace(
  /\/$/,
  '',
)

export const oidcSettings: UserManagerSettings = {
  authority: KEYCLOAK_REALM_URL,
  client_id: 'guestbook-web',
  redirect_uri: `${window.location.origin}/`,
  silent_redirect_uri: `${window.location.origin}/silent.html`,
  post_logout_redirect_uri: `${window.location.origin}/`,
  scope: 'openid profile email',
  response_type: 'code', // oidc-client-ts luôn dùng PKCE S256 cho code flow
  userStore: new WebStorageStateStore({ store: new InMemoryWebStorage() }),
  // Trạng thái tạm của lần chuyển hướng (state, code_verifier) cần sống qua lần tải trang
  stateStore: new WebStorageStateStore({ store: window.sessionStorage }),
  automaticSilentRenew: true,
  monitorSession: true, // đăng xuất ở app OnlyBepi khác thì Guestbook biết trong vài giây
  loadUserInfo: false,
}

/** Một UserManager duy nhất: AuthProvider và hàm gọi API dùng chung. */
export const userManager = new UserManager(oidcSettings)

/** Access token còn hạn, hoặc null khi chưa đăng nhập. */
export async function getAccessToken(): Promise<string | null> {
  const user = await userManager.getUser()
  return user && !user.expired ? user.access_token : null
}

/** API trả 401: thử lấy token mới một lần (refresh token hoặc session SSO). */
export async function refreshAccessToken(): Promise<string | null> {
  try {
    const user = await userManager.signinSilent()
    return user?.access_token ?? null
  } catch {
    return null
  }
}

const RETRY_KEY = 'guestbook.signin-retried'

/**
 * Keycloak trả code về một tab không có state của lần chuyển hướng (ví dụ bấm link xác minh email, mail mở
 * tab mới). Keycloak đã có session SSO, nên chuyển hướng lại một lần là đăng nhập xong. Trả true nếu nên thử lại.
 */
export function shouldRetrySignin(error: Error): boolean {
  if (!/no matching state/i.test(error.message) || sessionStorage.getItem(RETRY_KEY)) return false
  sessionStorage.setItem(RETRY_KEY, '1') // chỉ thử một lần, tránh vòng lặp chuyển hướng
  return true
}

export function clearSigninRetry(): void {
  sessionStorage.removeItem(RETRY_KEY)
}

/** Lỗi đăng nhập của oidc-client-ts là tiếng Anh: đổi thành câu tiếng Việt cho người dùng. */
export function signinErrorMessage(error: Error): string {
  const text = error.message.toLowerCase()
  if (text.includes('failed to fetch') || text.includes('network')) {
    return 'Không kết nối được máy chủ đăng nhập OnlyBepi, thử lại sau ít phút.'
  }
  if (text.includes('no matching state') || text.includes('state')) {
    return 'Phiên đăng nhập đã hết hạn, hãy bấm Đăng nhập lại.'
  }
  if (text.includes('access_denied')) return 'Bạn đã huỷ đăng nhập.'
  return 'Không đăng nhập được, hãy thử lại.'
}
