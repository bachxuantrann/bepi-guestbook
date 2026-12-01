import { LoaderCircleIcon, LogInIcon, LogOutIcon, ShieldCheckIcon } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { useAuth } from 'react-oidc-context'
import { initials } from '../lib/format'

/** Nút Đăng nhập, hoặc ảnh đại diện + menu (tên, email, Đăng xuất) khi đã đăng nhập. */
export function AuthControls({ isModerator }: { isModerator: boolean }) {
  const auth = useAuth()
  const [open, setOpen] = useState(false)
  const root = useRef<HTMLDivElement>(null)

  useEffect(() => {
    const close = (e: MouseEvent) => {
      if (!root.current?.contains(e.target as Node)) setOpen(false)
    }
    document.addEventListener('click', close)
    return () => document.removeEventListener('click', close)
  }, [])

  if (auth.isLoading || auth.activeNavigator) {
    return <LoaderCircleIcon className="size-5 animate-spin text-muted" aria-label="Đang kiểm tra đăng nhập" />
  }

  if (!auth.isAuthenticated || !auth.user) {
    return (
      <button type="button" className="btn-ghost whitespace-nowrap" onClick={() => void auth.signinRedirect()}>
        <LogInIcon className="size-4" />
        Đăng nhập
      </button>
    )
  }

  const profile = auth.user.profile
  const name = profile.name ?? profile.preferred_username ?? 'Bạn'

  return (
    <div className="relative" ref={root}>
      <button
        type="button"
        aria-haspopup="menu"
        aria-expanded={open}
        aria-label={`Tài khoản: ${name}`}
        onClick={() => setOpen((v) => !v)}
        className="flex size-9 items-center justify-center rounded-full border border-line-strong bg-accent-soft font-mono text-xs font-bold text-accent transition hover:shadow-[0_0_12px_var(--accent-soft)]"
      >
        {initials(name)}
      </button>
      {open && (
        <div
          role="menu"
          className="absolute top-11 right-0 z-50 flex w-64 flex-col gap-1 rounded-xl border border-line-strong bg-[#12102c]/95 p-2 text-sm shadow-xl backdrop-blur-xl"
        >
          <div className="flex flex-col border-b border-line px-2 pt-1 pb-2">
            <span className="font-semibold">{name}</span>
            <span className="truncate font-mono text-xs text-muted">{profile.email}</span>
            {isModerator && (
              <span className="mt-1.5 inline-flex w-fit items-center gap-1 rounded-full bg-accent-soft px-2 py-0.5 text-xs text-accent">
                <ShieldCheckIcon className="size-3.5" />
                Kiểm duyệt
              </span>
            )}
          </div>
          <button
            type="button"
            role="menuitem"
            onClick={() => void auth.signoutRedirect()}
            className="flex items-center gap-2 rounded-lg px-2 py-1.5 text-left text-muted hover:bg-sunk hover:text-fg"
          >
            <LogOutIcon className="size-4" />
            Đăng xuất
          </button>
        </div>
      )}
    </div>
  )
}
