<script setup lang="ts">
import type { ErrorHint } from '../api/errorMap'

/**
 * 统一的错误状态块（T058）：标题 + 为什么 + 怎么办 + 重试/返回入口。
 *
 * 页面传 hint（来自 errorMap），也可以只传 title/reason/action 覆盖；
 * 不传 hint 时用通用兜底文案，避免把英文异常直接摊给用户。
 */
const props = defineProps<{
  hint?: ErrorHint | null
  title?: string
  reason?: string
  action?: string
  retryLabel?: string
  backLabel?: string
  compact?: boolean
}>()

const emit = defineEmits<{
  (event: 'retry'): void
  (event: 'back'): void
}>()

const heading = () => props.title || props.hint?.title || '请求未能完成'
const why = () => props.reason || props.hint?.reason || '网络异常或服务暂时不可达。'
const how = () => props.action || props.hint?.action || '检查网络后重试；持续失败请把 traceId 提供给管理员。'
</script>

<template>
  <section class="error-state" :class="{ compact }" role="alert">
    <span class="error-state__mark" aria-hidden="true">!</span>
    <div class="error-state__body">
      <h3>{{ heading() }}</h3>
      <p class="error-state__why"><strong>为什么：</strong>{{ why() }}</p>
      <p class="error-state__how"><strong>怎么办：</strong>{{ how() }}</p>
      <div class="error-state__actions">
        <button type="button" class="button button-ghost" @click="emit('retry')">
          {{ retryLabel || '重试' }}
        </button>
        <button v-if="backLabel" type="button" class="button button-ghost" @click="emit('back')">
          {{ backLabel }}
        </button>
        <slot name="extra" />
      </div>
      <p v-if="hint && hint.key > 0" class="error-state__ref">
        参考编号：{{ hint.key }}（反馈问题时附上此编号）
      </p>
    </div>
  </section>
</template>
