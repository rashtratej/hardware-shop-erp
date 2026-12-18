import { useState, type ReactNode } from 'react'
import { api, type ApiResponse } from '../api/client'
import { AuthContext } from './AuthContext'
import type { AuthUser } from './types'

interface LoginData extends AuthUser {
  accessToken: string
  tokenType: string
  expiresIn: number
}

function getStoredUser(): AuthUser | null {
  const value = sessionStorage.getItem('erp_user')

  if (!value) return null

  try {
    return JSON.parse(value) as AuthUser
  } catch {
    sessionStorage.removeItem('erp_user')
    sessionStorage.removeItem('erp_access_token')
    return null
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(getStoredUser)

  async function login(email: string, password: string) {
    const response = await api.post<ApiResponse<LoginData>>(
      '/auth/login',
      { email, password },
    )

    const result = response.data.data

    if (!response.data.success || !result?.accessToken) {
      throw new Error(response.data.message || 'Login failed')
    }

    const userData: AuthUser = {
      userId: result.userId,
      email: result.email,
      displayName: result.displayName,
      role: result.role,
    }

    sessionStorage.setItem('erp_access_token', result.accessToken)
    sessionStorage.setItem('erp_user', JSON.stringify(userData))
    setUser(userData)
  }

  function logout() {
    sessionStorage.removeItem('erp_access_token')
    sessionStorage.removeItem('erp_user')
    setUser(null)
  }

  return (
    <AuthContext.Provider value={{ user, login, logout }}>
      {children}
    </AuthContext.Provider>
  )
}
