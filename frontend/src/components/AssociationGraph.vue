<template>
  <div class="card">
    <h3>关联网络</h3>
    <p class="note">把数值最高的对象与其所在区域连成二部图，线越粗表示该组合的数值合计越大；用于观察对象与区域的对应关系。</p>
    <p v-if="nodes.length === 0" class="note">当前快照没有可展示的关联。</p>
    <svg v-else class="assoc-graph" :viewBox="`0 0 ${layout.width} ${layout.height}`" role="img" aria-label="对象与区域关联网络">
      <line
        v-for="edge in layout.edges"
        :key="edge.key"
        :x1="edge.x1"
        :y1="edge.y1"
        :x2="edge.x2"
        :y2="edge.y2"
        :stroke-width="edge.width"
        class="assoc-edge"
      />
      <g v-for="node in layout.nodes" :key="node.id">
        <circle :cx="node.x" :cy="node.y" r="7" :class="node.kind === 'entity' ? 'assoc-entity' : 'assoc-region'" />
        <text :x="node.x + (node.kind === 'entity' ? 12 : -12)" :y="node.y + 4" :text-anchor="node.kind === 'entity' ? 'start' : 'end'" class="assoc-label">
          {{ node.label }}
        </text>
      </g>
    </svg>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { GraphEdge, GraphNode } from '../stores/analysis'

const props = defineProps<{ nodes: GraphNode[]; edges: GraphEdge[] }>()

interface PositionedNode extends GraphNode {
  x: number
  y: number
}

const layout = computed(() => {
  const width = 720
  const entities = props.nodes.filter((node) => node.kind === 'entity')
  const regions = props.nodes.filter((node) => node.kind === 'region')
  const rows = Math.max(entities.length, regions.length, 2)
  const height = Math.max(220, rows * 46 + 40)
  const step = rows > 1 ? (height - 60) / (rows - 1) : 0
  const place = (list: GraphNode[], x: number): PositionedNode[] =>
    list.map((node, index) => ({ ...node, x, y: 30 + step * index }))
  const positioned = [...place(entities, 120), ...place(regions, 600)]
  const byId = new Map(positioned.map((node) => [node.id, node]))
  const maxWeight = Math.max(1, ...props.edges.map((edge) => edge.weight))
  const edges = props.edges.flatMap((edge) => {
    const from = byId.get(edge.from)
    const to = byId.get(edge.to)
    if (!from || !to) {
      return []
    }
    return [
      {
        key: `${edge.from}->${edge.to}`,
        x1: from.x,
        y1: from.y,
        x2: to.x,
        y2: to.y,
        width: (1 + (edge.weight / maxWeight) * 5).toFixed(1)
      }
    ]
  })
  return { width, height, nodes: positioned, edges }
})
</script>
