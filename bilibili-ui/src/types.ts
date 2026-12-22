// 后端的雪花 ID 已序列化为字符串，传递和比较时都不能转成 JS number。
export interface Page<T> {
  records: T[]
  page: number
  pages: number
  size: number
  total: number
}
export interface Brief {
  id: string
  nickname: string
  avatar: string | null
}
export interface User extends Brief {
  signature: string
  gender: number
  level: number
  createTime: string
}
export interface Me extends User {
  coin: number
}
export interface Registration {
  username: string
  password: string
  confirmPassword: string
  gender: number
  nickname: string
}
export interface Category {
  id: number
  name: string
  children: Category[]
}
export interface Video {
  id: string
  title: string
  coverUrl: string
  duration: number
  playCount: number
  danmakuCount: number
  createTime: string
  author: Brief | null
}
export interface HistoryVideo extends Video {
  progressSeconds: number
  lastWatchTime: string
}
export interface Interaction {
  videoId: string
  liked: boolean
  favorited: boolean
  coined: boolean
  myCoinCount: number
  likeCount: number
  coinCount: number
  favoriteCount: number
}
export interface VideoUpdate {
  title: string
  categoryId: number
  description: string
  coverUrl: string
}
export interface Publication extends VideoUpdate {
  videoUrl: string
  duration: number
}
export interface Detail extends Video, Publication {
  categoryName: string
  author: User | null
  commentCount: number
  likeCount: number
  coinCount: number
  favoriteCount: number
}
export interface Danmaku {
  id: string
  time: number
  content: string
  color: number
  type: 1 | 2 | 3
}
interface Post {
  id: string
  author: Brief | null
  content: string
  createTime: string
}
export interface Reply extends Post {
  replyToUser: Brief | null
}
export interface Comment extends Post {
  likeCount: number
  replyCount: number
  replies: Reply[]
}
export type Sort = 'new' | 'hot'
export interface Query {
  page: number
  size: number
  sort: Sort
}
