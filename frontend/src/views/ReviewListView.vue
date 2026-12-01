<template>
  <section>
    <h2>待复核</h2>
    <p class="muted">覆盖导入与权限变更需安全管理员二次确认（AC-25）；不能复核自己提交的请求。</p>
    <p v-if="store.error" class="error">{{ store.error }}</p>
    <p v-if="store.loading" class="muted">加载中…</p>
    <p v-else-if="store.items.length === 0" class="muted">暂无待复核项。</p>
    <table v-else class="table">
      <thead><tr><th>编号</th><th>类型</th><th>说明</th><th>状态</th><th>操作</th></tr></thead>
      <tbody>
        <tr v-for="item in store.items" :key="item.id">
          <td>{{ item.id }}</td>
          <td>{{ item.reviewType }}</td>
          <td>{{ item.reason || '—' }}</td>
          <td>{{ item.status }}</td>
          <td>
            <button v-if="item.status === 'PENDING'" class="link" @click="decide(item.id, true)">通过</button>
            <button v-if="item.status === 'PENDING'" class="link danger" @click="decide(item.id, false)">驳回</button>
          </td>
        </tr>
      </tbody>
    </table>
  </section>
</template>

<script setup lang="ts">
import { onMounted } from 'vue'
import { useReviewStore } from '../stores/review'

const store = useReviewStore()
onMounted(() => store.fetchAll())

function decide(id: number, approve: boolean): void {
  store.decide(id, approve, approve ? '核验通过' : '依据不足')
}
</script>
