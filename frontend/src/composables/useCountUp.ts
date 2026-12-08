import { ref, watch, onUnmounted } from 'vue'

/** 数字滚动：让看板上的大数字有“落位”感，而不是直接跳变。 */
export function useCountUp(target: () => number, duration = 900) {
  const shown = ref(0)
  let frame = 0

  const run = (to: number) => {
    cancelAnimationFrame(frame)
    const from = shown.value
    const start = performance.now()
    if (from === to) {
      shown.value = to
      return
    }
    const step = (now: number) => {
      const progress = Math.min(1, (now - start) / duration)
      const eased = 1 - Math.pow(1 - progress, 3)
      shown.value = Math.round(from + (to - from) * eased)
      if (progress < 1) {
        frame = requestAnimationFrame(step)
      }
    }
    frame = requestAnimationFrame(step)
  }

  watch(target, (value) => run(value), { immediate: true })
  onUnmounted(() => cancelAnimationFrame(frame))
  return shown
}
