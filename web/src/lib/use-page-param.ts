import { useCallback, useEffect, useState } from 'react'

/** Đọc ?page= trên URL (đếm từ 1), sai hoặc thiếu thì là 1. */
function readPage(): number {
  const value = Number(new URLSearchParams(window.location.search).get('page'))
  return Number.isInteger(value) && value > 1 ? value : 1
}

/**
 * Trang hiện tại của lưu bút, giữ trên URL (?page=2) để tải lại trang hay gửi link vẫn đúng trang,
 * và nút Back của trình duyệt quay về trang trước.
 */
export function usePageParam(): [number, (page: number, options?: { replace?: boolean }) => void] {
  const [page, setPageState] = useState(readPage)

  useEffect(() => {
    const onPopState = () => setPageState(readPage())
    window.addEventListener('popstate', onPopState)
    return () => window.removeEventListener('popstate', onPopState)
  }, [])

  /** `replace`: sửa số trang sai (không thêm vào lịch sử, để nút Back không quay lại trang sai). */
  const setPage = useCallback((next: number, options?: { replace?: boolean }) => {
    const target = Math.max(1, Math.trunc(next))
    if (target === readPage()) return
    const url = new URL(window.location.href)
    if (target === 1) url.searchParams.delete('page')
    else url.searchParams.set('page', String(target))
    if (options?.replace) window.history.replaceState({}, '', url)
    else window.history.pushState({}, '', url)
    setPageState(target)
  }, [])

  return [page, setPage]
}
