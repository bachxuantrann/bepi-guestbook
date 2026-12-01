import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { LoaderCircleIcon, MessageSquareIcon, Trash2Icon } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { type Message, messagesApi } from '../lib/api'
import { initials, timeAgo } from '../lib/format'
import { ConfirmDialog } from './confirm-dialog'
import { Pagination } from './pagination'

/**
 * Danh sách lời nhắn theo trang, mới nhất trước. `viewerKey` (sub của người đang xem) nằm trong query key
 * để đăng nhập/đăng xuất thì tải lại, API tính lại lời nhắn nào xoá được.
 */
export function MessageList({
  viewerKey,
  page,
  onPageChange,
}: {
  viewerKey: string | null
  page: number
  onPageChange: (page: number, options?: { replace?: boolean }) => void
}) {
  const top = useRef<HTMLElement>(null)
  const messages = useQuery({
    queryKey: ['messages', viewerKey, page],
    queryFn: () => messagesApi.list(page),
    // Giữ trang cũ trên màn hình trong lúc tải trang mới, tránh nhảy trống
    placeholderData: keepPreviousData,
  })

  // Trang không còn (ví dụ vừa xoá lời nhắn cuối cùng của trang cuối, hoặc gõ ?page=99): về trang cuối
  const totalPages = messages.data?.totalPages ?? 0
  useEffect(() => {
    if (!messages.isPlaceholderData && messages.data && page > 1 && page > totalPages) {
      onPageChange(Math.max(totalPages, 1), { replace: true })
    }
  }, [messages.data, messages.isPlaceholderData, page, totalPages, onPageChange])

  const goTo = (next: number) => {
    onPageChange(next)
    top.current?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }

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
  if (messages.data.totalItems === 0) {
    return (
      <div className="glass flex flex-col items-center gap-2 rounded-2xl p-10 text-center text-muted">
        <MessageSquareIcon className="size-8 text-accent" />
        <p>Chưa có lời nhắn nào. Bạn là người đầu tiên?</p>
      </div>
    )
  }

  const { items, totalItems } = messages.data

  return (
    <section ref={top} aria-label="Các lời nhắn" className="scroll-mt-24">
      <div className="mb-4 flex items-center justify-between gap-3 font-mono text-xs tracking-widest text-muted uppercase">
        <h2>{totalItems} lời nhắn</h2>
        {totalPages > 1 && (
          <span className="flex items-center gap-2">
            {messages.isFetching && <LoaderCircleIcon className="size-3.5 animate-spin" aria-hidden />}
            Trang {page}/{totalPages}
          </span>
        )}
      </div>
      <ul className={`flex flex-col gap-3 transition-opacity ${messages.isPlaceholderData ? 'opacity-60' : ''}`}>
        {items.map((m) => (
          <MessageCard key={m.id} message={m} />
        ))}
      </ul>
      <Pagination page={page} totalPages={totalPages} onChange={goTo} />
    </section>
  )
}

function MessageCard({ message }: { message: Message }) {
  const queryClient = useQueryClient()
  const [confirming, setConfirming] = useState(false)
  const remove = useMutation({
    mutationFn: () => messagesApi.remove(message.id),
    // Xoá xong mới đóng hộp; lỗi thì giữ hộp mở và báo lỗi trong hộp
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['messages'] })
      setConfirming(false)
    },
  })
  const moderating = !message.mine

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
        </div>
        {message.canDelete && (
          <button
            type="button"
            aria-label="Xoá lời nhắn"
            title={moderating ? 'Xoá (kiểm duyệt)' : 'Xoá lời nhắn của bạn'}
            onClick={() => {
              remove.reset()
              setConfirming(true)
            }}
            className="rounded-lg p-1.5 text-muted transition hover:bg-danger/10 hover:text-danger"
          >
            <Trash2Icon className="size-4" />
          </button>
        )}
      </div>
      {message.canDelete && (
        <ConfirmDialog
          open={confirming}
          title={moderating ? `Xoá lời nhắn của ${message.authorName}?` : 'Xoá lời nhắn của bạn?'}
          description="Lời nhắn sẽ bị xoá hẳn, không khôi phục được."
          confirmLabel="Xoá lời nhắn"
          pending={remove.isPending}
          error={remove.isError ? `Không xoá được: ${remove.error.message}` : null}
          onConfirm={() => remove.mutate()}
          onClose={() => setConfirming(false)}
        >
          <blockquote className="max-h-40 overflow-y-auto rounded-xl border border-line bg-sunk px-3 py-2 text-sm break-words whitespace-pre-wrap text-muted">
            {message.content}
          </blockquote>
        </ConfirmDialog>
      )}
    </li>
  )
}
