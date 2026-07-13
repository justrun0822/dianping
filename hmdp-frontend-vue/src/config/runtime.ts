/** Mock data is an explicit development aid and must never mask production failures. */
export const mockEnabled = import.meta.env.DEV && import.meta.env.VITE_ENABLE_MOCK === 'true'
