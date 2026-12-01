<template>
  <div class="card">
    <h3>行级错误（{{ errors.length }}）</h3>
    <table class="table">
      <thead><tr><th>行号</th><th>原因</th></tr></thead>
      <tbody>
        <tr v-for="item in errors" :key="item.rowNo">
          <td>{{ item.rowNo }}</td>
          <td>{{ item.message }}</td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<script setup lang="ts">
defineProps<{ errors: { rowNo: number; message: string }[] }>()
</script>
