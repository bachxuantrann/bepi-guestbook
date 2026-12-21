import { LoaderCircleIcon, RefreshCwIcon, ServerOffIcon } from 'lucide-react'

interface Props {
  /** Trang Status của OnlyBepi, nơi xem project nào đang lỗi */
  statusUrl: string
  retrying: boolean
  onRetry: () => void
}

/**
 * Màn hình thay cho form và danh sách khi máy chủ Guestbook không chạy: không cho viết hay đọc lời nhắn,
 * nói rõ chuyện gì đang xảy ra và trang tự thử lại.
 */
export function Outage({ statusUrl, retrying, onRetry }: Props) {
  return (
    <section role="alert" className="glass flex flex-col items-center gap-4 rounded-2xl px-6 py-12 text-center">
      <span className="flex size-14 items-center justify-center rounded-2xl border border-danger/40 bg-danger/10">
        <ServerOffIcon className="size-7 text-danger" aria-hidden="true" />
      </span>
      <h2 className="text-2xl font-bold">Guestbook đang tạm dừng</h2>
      <p className="max-w-md text-muted">
        Máy chủ của Guestbook không phản hồi nên lúc này chưa đọc hay gửi được lời nhắn. Các lời nhắn đã có vẫn được
        giữ nguyên.
      </p>
      <p className="text-sm text-muted">Trang tự thử lại mỗi 30 giây. Máy chủ chạy lại là lưu bút hiện ra ngay.</p>
      <div className="mt-2 flex flex-wrap justify-center gap-3">
        <button type="button" className="btn-primary" disabled={retrying} onClick={onRetry}>
          {retrying ? (
            <LoaderCircleIcon className="size-4 animate-spin" aria-hidden="true" />
          ) : (
            <RefreshCwIcon className="size-4" aria-hidden="true" />
          )}
          {retrying ? 'Đang thử lại…' : 'Thử lại ngay'}
        </button>
        <a href={statusUrl} className="btn-ghost">
          Xem trạng thái các project
        </a>
      </div>
    </section>
  )
}
