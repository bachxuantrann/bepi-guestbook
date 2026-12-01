import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { LoaderCircleIcon, MessageSquareIcon, Trash2Icon } from 'lucide-react'
import { type Message, messagesApi } from '../lib/api'
import { initials, timeAgo } from '../lib/format'

/**
 * Danh sách lời nhắn, mới nhất trước. `viewerKey` (sub của người đang xem) nằm trong query key để
 * đăng nhập/đăng xuất thì tải lại, API tính lại lời nhắn nào xoá được.
 */
export function MessageList({ viewerKey }: { viewerKey: string | null }) {
  const messages = useQuery({ queryKey: ['messages', viewerKey], queryFn: messagesApi.list })

  if (messages.isPending) {
    return (
      <div className="flex justify-center py-12 text-muted">
        <LoaderCircleIcon className="size-6 animate-spin" aria-label="Đang tải lời nhắn" />
      </div>
    )
  }
  if (messages.isError) {
    return (
      <div role="alert" className="glass rounded-2xl p-5 text-sm">
        <p className="font-semibold">Không tải được lưu bút</p>
        <p className="mt-1 text-muted">{messages.error.message}</p>
        <button type="button" className="btn-ghost mt-3" onClick={() => void messages.refetch()}>
          Thử lại
        </button>
      </div>
    )
  }
  if (messages.data.length === 0) {
    return (
      <div className="glass flex flex-col items-center gap-2 rounded-2xl p-10 text-center text-muted">
        <MessageSquareIcon className="size-8 text-accent" />
        <p>Chưa có lời nhắn nào. Bạn là người đầu tiên?</p>
      </div>
    )
  }

  return (
    <section aria-label="Các lời nhắn">
      <h2 className="mb-4 font-mono text-xs tracking-widest text-muted uppercase">{messages.data.length} lời nhắn</h2>
      <ul className="flex flex-col gap-3">
        {messages.data.map((m) => (
          <MessageCard key={m.id} message={m} />
        ))}
      </ul>
    </section>
  )
}

function MessageCard({ message }: { message: Message }) {
  const queryClient = useQueryClient()
  const remove = useMutation({
    mutationFn: () => messagesApi.remove(message.id),
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['messages'] }),
  })

  return (
    <li className={`glass rounded-2xl p-4 ${message.mine ? 'border-line-strong' : ''}`}>
      <div className="flex items-start gap-3">
        <span
          aria-hidden
          className="flex size-9 shrink-0 items-center justify-center rounded-full bg-accent-soft font-mono text-xs font-bold text-accent"
        >
          {initials(message.authorName)}
        </span>
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-x-2 gap-y-0.5">
            <span className="font-semibold">{message.authorName}</span>
            {message.mine && <span className="rounded-full bg-accent-soft px-2 py-0.5 text-xs text-accent">Của bạn</span>}
            <time dateTime={message.createdAt} title={new Date(message.createdAt).toLocaleString('vi-VN')} className="text-xs text-muted">
              {timeAgo(message.createdAt)}
            </time>
          </div>
          <p className="mt-1 text-sm break-words whitespace-pre-wrap">{message.content}</p>
          {remove.isError && <p className="mt-2 text-xs text-danger">Không xoá được: {remove.error.message}</p>}
        </div>
        {message.canDelete && (
          <button
            type="button"
            aria-label="Xoá lời nhắn"
            title={message.mine ? 'Xoá lời nhắn của bạn' : 'Xoá (kiểm duyệt)'}
            disabled={remove.isPending}
            onClick={() => {
              if (window.confirm('Xoá lời nhắn này? Không khôi phục được.')) remove.mutate()
            }}
            className="rounded-lg p-1.5 text-muted transition hover:bg-danger/10 hover:text-danger disabled:opacity-50"
          >
            {remove.isPending ? <LoaderCircleIcon className="size-4 animate-spin" /> : <Trash2Icon className="size-4" />}
          </button>
        )}
      </div>
    </li>
  )
}
