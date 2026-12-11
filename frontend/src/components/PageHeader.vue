<template>
  <header class="page-head">
    <div class="page-head-copy">
      <p v-if="kicker" class="kicker">{{ kicker }}</p>
      <h1>{{ title }}</h1>
      <p v-if="description" class="page-desc">{{ description }}</p>
    </div>
    <div v-if="$slots.actions" class="page-head-actions">
      <slot name="actions" />
    </div>
  </header>
</template>

<script setup lang="ts">
defineProps<{
  title: string
  description?: string
  kicker?: string
}>()
</script>
