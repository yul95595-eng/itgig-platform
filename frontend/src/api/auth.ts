import { get, post } from './http'
import type { AuthResult, LoginRequest, RegisterRequest, UserView } from '@/types'

export const login = (data: LoginRequest) => post<AuthResult>('/auth/login', data)
export const register = (data: RegisterRequest) => post<AuthResult>('/auth/register', data)
export const logout = () => post<null>('/auth/logout')
export const fetchMe = () => get<UserView>('/auth/me')
