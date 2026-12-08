import { reactive } from 'vue'

export interface ToastItem {
  id: number
  message: string
  tone: 'success' | 'error' | 'info'
}

const state = reactive<{ items: ToastItem[] }>({ items: [] })
let seed = 0

export function useToast() {
  function push(message: string, tone: ToastItem['tone'] = 'success', ttl = 2800): void {
    const id = ++seed
    state.items.push({ id, message, tone })
    setTimeout(() => {
      const index = state.items.findIndex((item) => item.id === id)
      if (index >= 0) state.items.splice(index, 1)
    }, ttl)
  }
  return { items: state.items, push }
}
