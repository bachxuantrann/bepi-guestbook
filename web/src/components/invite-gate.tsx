import { useQuery, useQueryClient } from '@tanstack/react-query'
import { LoaderCircleIcon, LockIcon, LogInIcon, MailQuestionIcon, RefreshCwIcon } from 'lucide-react'
import { type ReactNode, useState } from 'react'
import { useAuth } from 'react-oidc-context'
import { type Me, meApi } from '../lib/api'
import { refreshAccessToken } from '../lib/auth'

/** Người được mời (client role `member`) hoặc admin của OnlyBepi. API kiểm tra lại y như vậy. */
const isInvited = (me: Me) => me.roles.some((r) => r === 'member' || r === 'admin')

export function useMe() {
  const sub = useAuth().user?.profile.sub ?? null
  return useQuery({ queryKey: ['me', sub], queryFn: meApi.get, enabled: !!sub, staleTime: 60_000 })
}

/** Chỉ hiện lưu bút cho người được mời; người khác thấy rõ mình đang thiếu gì và làm gì tiếp. */
export function InviteGate({ checkingSession, children }: { checkingSession: boolean; children: ReactNode }) {
  const auth = useAuth()
  const queryClient = useQueryClient()
  const me = useMe()
  const [rechecking, setRechecking] = useState(false)

  if (auth.isAuthenticated && me.data && isInvited(me.data)) return children

  // Role nằm trong token: phải lấy token mới thì lời mời vừa nhận mới có tác dụng
  const recheck = async () => {
    setRechecking(true)
    await refreshAccessToken()
    await queryClient.refetchQueries({ queryKey: ['me'] })
    setRechecking(false)
  }

  if (!auth.isAuthenticated) {
    if (checkingSession || auth.isLoading || auth.activeNavigator) return <Checking />
    return (
      <Panel icon={<LockIcon className="size-7 text-accent" aria-hidden="true" />} title="Đăng nhập để vào Guestbook">
        <p className="max-w-md text-muted">Lưu bút này chỉ dành cho người được mời.</p>
        <button type="button" className="btn-primary" onClick={() => void auth.signinRedirect()}>
          <LogInIcon className="size-4" aria-hidden="true" />
          Đăng nhập
        </button>
      </Panel>
    )
  }

  if (me.isPending) return <Checking />

  const recheckButton = (
    <button type="button" className="btn-primary" disabled={rechecking} onClick={() => void recheck()}>
      {rechecking ? (
        <LoaderCircleIcon className="size-4 animate-spin" aria-hidden="true" />
      ) : (
        <RefreshCwIcon className="size-4" aria-hidden="true" />
      )}
      {rechecking ? 'Đang kiểm tra…' : 'Kiểm tra lại'}
    </button>
  )

  if (!me.data) {
    return (
      <Panel icon={<LockIcon className="size-7 text-accent" aria-hidden="true" />} title="Chưa kiểm tra được lời mời">
        <p className="max-w-md text-muted">{me.error?.message}</p>
        {recheckButton}
      </Panel>
    )
  }

  const username = auth.user?.profile.preferred_username
  return (
    <Panel
      icon={<MailQuestionIcon className="size-7 text-accent" aria-hidden="true" />}
      title="Bạn chưa được mời vào Guestbook"
    >
      <p className="max-w-md text-muted">
        Bạn đang đăng nhập bằng tài khoản <strong className="text-fg">@{username}</strong>. Nhờ quản trị viên OnlyBepi
        mời tài khoản này, rồi bấm Kiểm tra lại.
      </p>
      <div className="mt-2 flex flex-wrap justify-center gap-3">
        {recheckButton}
        <button type="button" className="btn-ghost" onClick={() => void auth.signoutRedirect()}>
          Dùng tài khoản khác
        </button>
      </div>
    </Panel>
  )
}

function Checking() {
  return (
    <p role="status" className="flex items-center justify-center gap-2 py-12 text-sm text-muted">
      <LoaderCircleIcon className="size-4 animate-spin" aria-hidden="true" />
      Đang kiểm tra tài khoản…
    </p>
  )
}

function Panel({ icon, title, children }: { icon: ReactNode; title: string; children: ReactNode }) {
  return (
    <section className="glass flex flex-col items-center gap-4 rounded-xl px-6 py-12 text-center">
      <span className="flex size-14 items-center justify-center rounded-xl border border-line-strong bg-accent-soft">
        {icon}
      </span>
      <h2 className="text-2xl font-bold">{title}</h2>
      {children}
    </section>
  )
}
