import { useQuery } from '@tanstack/react-query'
import { useEffect, useRef } from 'react'
import { hasAuthParams, useAuth } from 'react-oidc-context'
import { AuthControls } from './components/auth-controls'
import { Composer } from './components/composer'
import { MessageList } from './components/message-list'
import { meApi } from './lib/api'
import { clearSigninRetry, shouldRetrySignin, userManager } from './lib/auth'
import { usePageParam } from './lib/use-page-param'

const SHOWCASE_URL = (import.meta.env.VITE_SHOWCASE_URL ?? 'http://localhost:4321').replace(/\/$/, '')

export function App() {
  const auth = useAuth()
  const silentTried = useRef(false)
  const [page, setPage] = usePageParam()

  // Mở trang: hỏi Keycloak ngầm (iframe, prompt=none). Đã đăng nhập ở app OnlyBepi khác thì có người dùng ngay.
  useEffect(() => {
    if (silentTried.current || auth.isLoading || auth.isAuthenticated || hasAuthParams()) return
    silentTried.current = true
    userManager.signinSilent().catch(() => {
      // login_required: chưa đăng nhập, vẫn xem được lưu bút
    })
  }, [auth.isLoading, auth.isAuthenticated])

  // Code trả về tab không có state (ví dụ link xác minh email mở tab mới): chuyển hướng lại một lần
  useEffect(() => {
    if (auth.isAuthenticated) clearSigninRetry()
    else if (auth.error && shouldRetrySignin(auth.error)) void auth.signinRedirect()
  }, [auth])

  // Đăng xuất ở tab hoặc app OnlyBepi khác (monitorSession): bỏ token, quay về chế độ khách
  useEffect(() => auth.events.addUserSignedOut(() => void auth.removeUser()), [auth])

  const sub = auth.user?.profile.sub ?? null
  const me = useQuery({ queryKey: ['me', sub], queryFn: meApi.get, enabled: !!sub, staleTime: 60_000 })
  const isModerator = !!me.data?.roles.some((r) => r === 'moderator' || r === 'admin')

  return (
    <div className="mx-auto flex min-h-screen max-w-3xl flex-col px-4">
      <header className="sticky top-0 z-40 pt-3">
        <div className="glass flex items-center justify-between gap-3 rounded-2xl px-3 py-2 sm:px-4">
          <a href="/" className="flex items-center gap-2.5" aria-label="Bepi Guestbook, về đầu trang">
            <img src="/favicon.svg" alt="" className="size-8 drop-shadow-[0_0_10px_rgb(167_139_250/0.6)]" />
            <span className="font-display text-base font-bold tracking-tight">Guestbook</span>
          </a>
          <AuthControls isModerator={isModerator} />
        </div>
      </header>

      <main className="flex-1 py-10 sm:py-14">
        <section className="mb-8">
          <p className="mb-3 font-mono text-xs tracking-widest text-accent uppercase">OnlyBepi · lưu bút</p>
          <h1 className="text-3xl font-bold sm:text-4xl">
            Ghé qua thì <span className="text-gradient">để lại một lời chào.</span>
          </h1>
          <p className="mt-3 max-w-xl text-muted">
            Ai cũng đọc được. Muốn viết thì đăng nhập bằng tài khoản OnlyBepi, một tài khoản dùng cho mọi project
            trong lab.
          </p>
        </section>

        {auth.error && !auth.isAuthenticated && (
          <p role="alert" className="mb-6 rounded-xl border border-danger/40 bg-danger/10 px-4 py-3 text-sm">
            Không đăng nhập được: {auth.error.message}
          </p>
        )}

        <Composer onPosted={() => setPage(1)} />
        <MessageList viewerKey={sub} page={page} onPageChange={setPage} />
      </main>

      <footer className="flex flex-wrap items-center justify-between gap-3 border-t border-line py-6 font-mono text-xs text-muted">
        <span>Bepi Guestbook · a project of OnlyBepi</span>
        <a href={SHOWCASE_URL} className="hover:text-fg">
          Xem các project khác →
        </a>
      </footer>
    </div>
  )
}
