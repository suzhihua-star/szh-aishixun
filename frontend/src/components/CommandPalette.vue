<template>
  <teleport to="body">
    <Transition name="palette">
      <div v-if="open" class="palette-mask" @click.self="emit('close')">
        <div class="palette" role="dialog" aria-modal="true" aria-label="快速跳转">
          <div class="palette-input">
            <span class="palette-key">⌘K</span>
            <input ref="inputEl" v-model="keyword" placeholder="跳转到页面、功能…" @keydown.down.prevent="move(1)" @keydown.up.prevent="move(-1)" @keydown.enter.prevent="choose()" @keydown.esc="emit('close')" />
            <span class="palette-hint">↑↓ 选择 · Enter 打开 · Esc 关闭</span>
          </div>
          <ul class="palette-list" role="listbox">
            <li v-if="results.length === 0" class="palette-empty">没有匹配的页面</li>
            <li v-for="(item, index) in results" :key="item.path" role="option" :aria-selected="index === active" :class="{ active: index === active }" @mouseenter="active = index" @click="choose(index)">
              <span class="palette-dot" aria-hidden="true"></span>
              <span class="palette-label">{{ item.label }}</span>
              <span class="palette-path">{{ item.path }}</span>
            </li>
          </ul>
        </div>
      </div>
    </Transition>
  </teleport>
</template>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useRouter } from 'vue-router'

const props = defineProps<{ open: boolean; items: Array<{ label: string; path: string }> }>()
const emit = defineEmits<{ (event: 'close'): void }>()

const router = useRouter()
const keyword = ref('')
const active = ref(0)
const inputEl = ref<HTMLInputElement | null>(null)

const results = computed(() => {
  const key = keyword.value.trim().toLowerCase()
  return props.items.filter((item) => !key || item.label.toLowerCase().includes(key) || item.path.includes(key)).slice(0, 9)
})

watch(
  () => props.open,
  async (open) => {
    if (open) {
      keyword.value = ''
      active.value = 0
      await nextTick()
      inputEl.value?.focus()
    }
  }
)

function move(step: number): void {
  if (!results.value.length) return
  active.value = (active.value + step + results.value.length) % results.value.length
}

function choose(index = active.value): void {
  const item = results.value[index]
  if (!item) return
  emit('close')
  void router.push(item.path)
}
</script>
