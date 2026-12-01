import { LoaderCircleIcon, TriangleAlertIcon } from 'lucide-react'
import { type ReactNode, useEffect, useRef } from 'react'

/**
 * Hộp xác nhận thay cho `window.confirm`, dùng thẻ `<dialog>` của trình duyệt (showModal):
 * tự khoá phần còn lại của trang, giữ focus trong hộp, Esc để đóng.
 * Trong lúc `pending` thì không đóng được (tránh đóng giữa chừng khi đang xoá).
 */
export function ConfirmDialog({
  open,
  title,
  description,
  children,
  confirmLabel,
  pending = false,
  error,
  onConfirm,
  onClose,
}: {
  open: boolean
  title: string
  description?: ReactNode
  children?: ReactNode
  confirmLabel: string
  pending?: boolean
  error?: string | null
  onConfirm: () => void
  onClose: () => void
}) {
  const ref = useRef<HTMLDialogElement>(null)

  useEffect(() => {
    const dialog = ref.current
    if (!dialog) return
    if (open && !dialog.open) dialog.showModal()
    if (!open && dialog.open) dialog.close()
  }, [open])

  const requestClose = () => {
    if (!pending) onClose()
  }

  return (
    <dialog
      ref={ref}
      aria-labelledby="confirm-title"
      onCancel={(e) => {
        // Esc: tự đóng theo state của React, không để trình duyệt đóng ngang
        e.preventDefault()
        requestClose()
      }}
      onClick={(e) => {
        // Bấm ra ngoài hộp (vào nền mờ) thì đóng
        if (e.target === e.currentTarget) requestClose()
      }}
      className="m-auto w-[calc(100%-2rem)] max-w-md rounded-2xl border border-line-strong bg-bg p-0 text-fg shadow-[0_0_40px_rgb(124_108_255/0.25)] backdrop:bg-black/60 backdrop:backdrop-blur-sm open:animate-[dialog-in_150ms_ease-out]"
    >
      <div className="p-5 sm:p-6">
        <div className="flex items-start gap-3">
          <span aria-hidden className="flex size-10 shrink-0 items-center justify-center rounded-full bg-danger/15 text-danger">
            <TriangleAlertIcon className="size-5" />
          </span>
          <div className="min-w-0 flex-1">
            <h2 id="confirm-title" className="font-semibold">
              {title}
            </h2>
            {description && <p className="mt-1 text-sm text-muted">{description}</p>}
          </div>
        </div>
        {children && <div className="mt-4">{children}</div>}
        {error && (
          <p role="alert" className="mt-3 text-sm text-danger">
            {error}
          </p>
        )}
        <div className="mt-5 flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
          {/* Focus mặc định vào nút Huỷ: lỡ bấm Enter cũng không xoá */}
          <button type="button" className="btn-ghost" autoFocus disabled={pending} onClick={requestClose}>
            Huỷ
          </button>
          <button
            type="button"
            className="btn border border-danger/40 bg-danger/15 text-danger hover:bg-danger/25"
            disabled={pending}
            onClick={onConfirm}
          >
            {pending && <LoaderCircleIcon className="size-4 animate-spin" />}
            {confirmLabel}
          </button>
        </div>
      </div>
    </dialog>
  )
}
