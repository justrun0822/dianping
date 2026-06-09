export const hasPermission = (permissions: string[], code: string) =>
  permissions.includes('*') || permissions.includes(code)
