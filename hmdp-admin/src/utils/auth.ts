import { storage } from './storage'

const TOKEN_KEY = 'hmdp_admin_token'
export const getToken = () => storage.get<string>(TOKEN_KEY) || ''
export const setToken = (token: string) => storage.set(TOKEN_KEY, token)
export const removeToken = () => storage.remove(TOKEN_KEY)
export const hasToken = () => Boolean(getToken())
