import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { LoaderCircleIcon, LogInIcon, SendIcon } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useAuth } from 'react-oidc-context'
import { z } from 'zod'
import { ApiError, messagesApi } from '../lib/api'

const MAX = 500

const schema = z.object({
  content: z.string().trim().min(1, 'Viết gì đó đã nhé').max(MAX, `Tối đa ${MAX} ký tự`),
})
type FormValues = z.infer<typeof schema>

/** Ô viết lời nhắn. Chưa đăng nhập thì mời đăng nhập. Gửi xong gọi `onPosted` (về trang 1 để thấy lời nhắn mới). */
export function Composer({ onPosted }: { onPosted: () => void }) {
  const auth = useAuth()
  const queryClient = useQueryClient()
  const form = useForm<FormValues>({ resolver: zodResolver(schema), defaultValues: { content: '' } })
  const length = form.watch('content').length

  const post = useMutation({
    mutationFn: (values: FormValues) => messagesApi.post(values.content),
    onSuccess: () => {
      form.reset()
      onPosted()
      void queryClient.invalidateQueries({ queryKey: ['messages'] })
    },
    onError: (error) => {
      if (error instanceof ApiError && error.errors.content) {
        form.setError('content', { message: error.errors.content })
      }
    },
  })

  if (!auth.isAuthenticated) {
    return (
      <div className="glass mb-8 flex flex-col items-start gap-3 rounded-2xl p-5 sm:flex-row sm:items-center sm:justify-between">
        <p className="text-sm text-muted">Đăng nhập để để lại lời nhắn. Chưa có tài khoản thì đăng ký ngay ở trang đăng nhập.</p>
        <button
          type="button"
          className="btn-primary shrink-0"
          disabled={auth.isLoading || !!auth.activeNavigator}
          onClick={() => void auth.signinRedirect()}
        >
          <LogInIcon className="size-4" />
          Đăng nhập để viết
        </button>
      </div>
    )
  }

  const error = form.formState.errors.content?.message
  const failed = post.error && !(post.error instanceof ApiError && post.error.errors.content) ? post.error.message : null

  return (
    <form onSubmit={form.handleSubmit((values) => post.mutate(values))} className="glass mb-8 rounded-2xl p-4 sm:p-5" noValidate>
      <label htmlFor="content" className="mb-2 block text-sm font-semibold">
        Lời nhắn của bạn
      </label>
      <textarea
        id="content"
        rows={3}
        maxLength={MAX + 50}
        placeholder="Chào Bách, lab xịn đấy…"
        aria-invalid={!!error}
        aria-describedby="content-help"
        className="w-full resize-y rounded-xl border border-line bg-sunk px-3 py-2 text-sm placeholder:text-muted/60 focus:border-line-strong focus:outline-none aria-[invalid=true]:border-danger"
        {...form.register('content')}
        onKeyDown={(e) => {
          if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) void form.handleSubmit((values) => post.mutate(values))()
        }}
      />
      <div className="mt-2 flex items-center justify-between gap-3">
        <p id="content-help" className={`text-xs ${error || failed ? 'text-danger' : 'text-muted'}`}>
          {error ?? failed ?? 'Ctrl + Enter để gửi'}
        </p>
        <div className="flex items-center gap-3">
          <span className={`font-mono text-xs ${length > MAX ? 'text-danger' : 'text-muted'}`}>
            {length}/{MAX}
          </span>
          <button type="submit" className="btn-primary" disabled={post.isPending}>
            {post.isPending ? <LoaderCircleIcon className="size-4 animate-spin" /> : <SendIcon className="size-4" />}
            Gửi
          </button>
        </div>
      </div>
    </form>
  )
}
