<template>
  <div class="empty-state" :class="{ compact }">
    <span class="empty-state__icon" aria-hidden="true">
      <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">
        <path d="M4 7.5 12 4l8 3.5v9L12 20l-8-3.5z" />
        <path d="M4 7.5 12 11l8-3.5M12 11v9" />
      </svg>
    </span>
    <div class="empty-state__body">
      <p class="empty-state__title">{{ title }}</p>
      <p v-if="description" class="empty-state__desc">{{ description }}</p>
    </div>
    <slot name="action" />
  </div>
</template>

<script setup lang="ts">
withDefaults(defineProps<{ title: string; description?: string; compact?: boolean }>(), {
  description: '',
  compact: false
})
</script>
