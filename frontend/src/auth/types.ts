export interface AuthUser {
  userId: string
  email: string
  displayName: string
  role: 'ADMIN' | 'STAFF' | string
}
