import { MutationCache, QueryCache, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { AuthProvider } from 'react-oidc-context'
import { App } from './App'
import { ApiError } from './lib/api'
import { userManager } from './lib/auth'
import './index.css'

const SERVER_KEY = 'server'

/**
 * Gọi API thất bại vì máy chủ không chạy: hỏi lại trạng thái máy chủ ngay để hiện màn hình "tạm dừng".
 * Bỏ qua lỗi của chính câu hỏi trạng thái, nếu không sẽ hỏi lại mãi không dừng.
 */
const recheckServerOn = (error: Error, queryKey?: readonly unknown[]) => {
  if (queryKey?.[0] === SERVER_KEY || !(error instanceof ApiError) || !error.unavailable) return
  // Đang hỏi rồi, hoặc đã biết máy chủ lỗi (màn hình "tạm dừng" đang hiện): không hỏi chồng thêm
  const server = queryClient.getQueryState([SERVER_KEY])
  if (server?.fetchStatus === 'fetching' || server?.status === 'error') return
  void queryClient.invalidateQueries({ queryKey: [SERVER_KEY] })
}

/** 403: có thể vừa bị gỡ lời mời. Hỏi lại /api/me để InviteGate hiện đúng màn hình. */
const recheckInviteOn = (error: Error) => {
  if (error instanceof ApiError && error.status === 403) void queryClient.invalidateQueries({ queryKey: ['me'] })
}

const queryClient: QueryClient = new QueryClient({
  defaultOptions: { queries: { retry: 1, refetchOnWindowFocus: false } },
  queryCache: new QueryCache({ 
    onError: (error, query) => {
      recheckServerOn(error, query.queryKey)
      if (query.queryKey[0] !== 'me') recheckInviteOn(error)
    },
  }),
  mutationCache: new MutationCache({ 
    onError: (error) => {
      recheckServerOn(error)
      recheckInviteOn(error)
    },
  }),
})

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <AuthProvider
      userManager={userManager}
      // Đổi code xong: bỏ ?code=&state= khỏi thanh địa chỉ
      onSigninCallback={() => window.history.replaceState({}, document.title, window.location.pathname)}
    >
      <QueryClientProvider client={queryClient}>
        <App />
      </QueryClientProvider>
    </AuthProvider>
  </StrictMode>,
)
