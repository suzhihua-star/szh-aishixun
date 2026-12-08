<template>
  <teleport to="body">
    <div class="toast-stack" aria-live="polite">
      <TransitionGroup name="toast">
        <div v-for="item in items" :key="item.id" class="toast" :class="`toast-${item.tone}`">
          <span class="toast-dot" aria-hidden="true"></span>
          <span>{{ item.message }}</span>
        </div>
      </TransitionGroup>
    </div>
  </teleport>
</template>

<script setup lang="ts">
import { useToast } from '../stores/toast'

const { items } = useToast()
</script>
