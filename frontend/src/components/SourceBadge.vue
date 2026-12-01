<template>
  <span class="badge" :title="name">{{ code }}</span>
</template>

<script setup lang="ts">
defineProps<{ code: string; name?: string }>()
</script>
