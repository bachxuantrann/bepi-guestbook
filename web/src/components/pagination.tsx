import { ChevronLeftIcon, ChevronRightIcon } from 'lucide-react'

/**
 * Các số trang cần hiện: luôn có trang đầu, trang cuối và hai trang quanh trang hiện tại;
 * chỗ bị lược bớt là null (hiện dấu …). Ví dụ trang 6/12: 1 … 5 6 7 … 12.
 */
export function pageItems(current: number, total: number): (number | null)[] {
  const pages = new Set([1, total, current - 1, current, current + 1].filter((p) => p >= 1 && p <= total))
  const sorted = [...pages].sort((a, b) => a - b)
  const items: (number | null)[] = []
  for (const p of sorted) {
    const prev = items[items.length - 1]
    if (typeof prev === 'number' && p - prev === 2) items.push(prev + 1)
    else if (typeof prev === 'number' && p - prev > 2) items.push(null)
    items.push(p)
  }
  return items
}

export function Pagination({
  page,
  totalPages,
  onChange,
}: {
  page: number
  totalPages: number
  onChange: (page: number) => void
}) {
  if (totalPages <= 1) return null

  const button =
    'flex h-9 min-w-9 items-center justify-center rounded-lg border px-2 text-sm transition disabled:cursor-not-allowed disabled:opacity-40'

  return (
    <nav aria-label="Phân trang" className="mt-6 flex items-center justify-center gap-1.5">
      <button
        type="button"
        aria-label="Trang trước"
        disabled={page <= 1}
        onClick={() => onChange(page - 1)}
        className={`${button} border-line bg-sunk text-muted hover:border-line-strong hover:text-fg`}
      >
        <ChevronLeftIcon className="size-4" />
      </button>

      {pageItems(page, totalPages).map((p, i) =>
        p === null ? (
          <span key={`gap-${i}`} aria-hidden className="px-1 text-muted">
            …
          </span>
        ) : (
          <button
            key={p}
            type="button"
            aria-label={`Trang ${p}`}
            aria-current={p === page ? 'page' : undefined}
            onClick={() => onChange(p)}
            className={`${button} font-mono ${
              p === page
                ? 'border-transparent bg-gradient-to-r from-accent-strong to-pink font-semibold text-white shadow-[0_0_14px_rgb(124_108_255/0.4)]'
                : 'border-line bg-sunk text-muted hover:border-line-strong hover:text-fg'
            }`}
          >
            {p}
          </button>
        ),
      )}

      <button
        type="button"
        aria-label="Trang sau"
        disabled={page >= totalPages}
        onClick={() => onChange(page + 1)}
        className={`${button} border-line bg-sunk text-muted hover:border-line-strong hover:text-fg`}
      >
        <ChevronRightIcon className="size-4" />
      </button>
    </nav>
  )
}
