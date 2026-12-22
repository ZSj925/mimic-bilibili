import axios, { type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import type {
  Category,
  Comment,
  Danmaku,
  Detail,
  HistoryVideo,
  Interaction,
  Me,
  Page,
  Publication,
  Query,
  Registration,
  User,
  Video,
  VideoUpdate,
} from './types'

interface Result<T> {
  code: number
  message: string
  data: T
}
const http = axios.create({ baseURL: '/api', timeout: 15000 })
export const tokenKey = 'bili.satoken'
http.interceptors.request.use((config) => {
  const token = sessionStorage.getItem(tokenKey)
  if (token) config.headers.set('satoken', token)
  return config
})

export class ApiError extends Error {
  constructor(
    public code: number,
    message: string,
  ) {
    super(message)
  }
}

// 同时兼容 HTTP 错误状态和 HTTP 200 内的业务失败，密码错误 10003 不是登录过期。
async function request<T>(url: string, config?: AxiosRequestConfig, silent = false): Promise<T> {
  try {
    const { data, status } = await http.request<Result<T>>({ ...config, url, validateStatus: () => true })
    if (data?.code === 0) return data.data
    if (data?.code === 40100) window.dispatchEvent(new Event('bili:expired'))
    throw new ApiError(
      data?.code ?? status,
      data?.message || (status === 413 ? '上传文件过大' : '服务暂时不可用，请稍后重试'),
    )
  } catch (error) {
    const failure = error instanceof ApiError ? error : new ApiError(0, '连接失败，请检查网络或后端服务')
    if (!silent) ElMessage.error({ message: failure.message, grouping: true })
    throw failure
  }
}

const post = <T>(url: string, data?: unknown) => request<T>(url, { method: 'post', data })
const video = (id: string) => '/videos/' + id
const historyUrl = '/users/me/history'
type Pagination = Pick<Query, 'page' | 'size'>
let pendingProgress: Promise<unknown> = Promise.resolve()

export const api = {
  login: (username: string, password: string) => post<string>('/auth/login', { username, password }),
  register: (body: Registration) => post<{ token: string }>('/auth/register', body),
  logout: () => post<void>('/auth/logout'),
  isLogin: () => request<boolean>('/auth/isLogin'),
  me: () => request<Me>('/users/me'),
  favorites: (params: Pagination) => request<Page<Video>>('/users/me/favorites', { params }),
  async history(params: Pagination) {
    // 从播放页直接进入历史页时，等最后一次进度写入再读取。
    await pendingProgress
    return request<Page<HistoryVideo>>(historyUrl, { params })
  },
  deleteHistory: (id: string) => request<void>(historyUrl + '/' + id, { method: 'delete' }),
  clearHistory: () => request<void>(historyUrl, { method: 'delete' }),
  reportProgress(id: string, progressSeconds: number) {
    // 保持上报顺序，避免较早的请求覆盖暂停或离开时的最终进度。
    const token = sessionStorage.getItem(tokenKey)
    const task = pendingProgress.then(() => {
      if (sessionStorage.getItem(tokenKey) !== token) return
      return request<{ videoId: string; progressSeconds: number; lastWatchTime: string }>(
        video(id) + '/progress',
        {
          method: 'put',
          data: { progressSeconds },
          adapter: 'fetch',
          fetchOptions: { keepalive: true },
          timeout: 5000,
        },
        true,
      )
    })
    pendingProgress = task.catch(() => {})
    return task
  },
  user: (id: string) => request<User>('/users/' + id),
  categories: () => request<Category[]>('/categories'),
  videos: (params: Query & { categoryId?: number; userId?: string; keyword?: string }) =>
    request<Page<Video>>('/videos', { params }),
  detail: (id: string) => request<Detail>(video(id)),
  forEdit: (id: string) => request<Detail>(video(id) + '/edit'),
  updateVideo: (id: string, data: VideoUpdate) => request<Detail>(video(id), { method: 'put', data }),
  publish: (data: Publication) => post<{ id: string }>('/videos', data),
  deleteVideo: (id: string) => request<void>(video(id), { method: 'delete' }),
  upload(type: 'video' | 'cover', file: File, onProgress: (percent: number) => void) {
    const data = new FormData()
    data.append('file', file)
    data.append('type', type)
    return request<{ url: string }>('/upload', {
      method: 'post',
      data,
      timeout: 0,
      onUploadProgress: (e) => {
        if (e.total) onProgress(Math.round((100 * e.loaded) / e.total))
      },
    })
  },
  interaction: (id: string) => request<Interaction>(video(id) + '/interaction'),
  like: (id: string, desired: boolean) =>
    request<Pick<Interaction, 'liked' | 'likeCount'>>(video(id) + '/like', {
      method: desired ? 'post' : 'delete',
    }),
  favorite: (id: string, desired: boolean) =>
    request<Pick<Interaction, 'favorited' | 'favoriteCount'>>(video(id) + '/favorite', {
      method: desired ? 'post' : 'delete',
    }),
  coin: (id: string, count: 1 | 2) =>
    post<Pick<Interaction, 'coined' | 'coinCount' | 'myCoinCount'> & { remainCoin: number }>(
      video(id) + '/coin',
      { count },
    ),
  comments: (id: string, params: Query & { replyLimit: number }) =>
    request<Page<Comment>>(video(id) + '/comments', { params }),
  comment: (id: string, data: { content: string; parentId?: string; replyToUserId?: string }) =>
    post<{ id: string; commentCount: number }>(video(id) + '/comments', data),
  deleteComment: (id: string, cid: string) =>
    request<void>(video(id) + '/comments/' + cid, { method: 'delete' }),
  danmaku: (id: string, start: number, end: number) =>
    request<Danmaku[]>(video(id) + '/danmaku', { params: { start, end } }),
  send: (id: string, data: Omit<Danmaku, 'id'>) =>
    post<{ id: string; danmakuCount: number }>(video(id) + '/danmaku', data),
  deleteDanmaku: (id: string, did: string) =>
    request<void>(video(id) + '/danmaku/' + did, { method: 'delete' }),
}
