// Trang trong iframe ẩn: chuyển kết quả hỏi ngầm Keycloak (code hoặc login_required) về cho trang chính.
import { UserManager } from 'oidc-client-ts'
import { oidcSettings } from './lib/auth'

void new UserManager({ ...oidcSettings, monitorSession: false, automaticSilentRenew: false }).signinSilentCallback()
