<template>
  <label>省份
    <select :value="province" @change="onProvince">
      <option v-if="allowAll" value="">全国</option>
      <option v-for="item in PROVINCES" :key="item" :value="item">{{ item }}</option>
    </select>
  </label>
  <label>城市
    <select :value="city" :required="!allowAll" @change="onCity">
      <option v-if="allowAll" value="">{{ cityAllLabel }}</option>
      <option v-for="item in cities" :key="item" :value="item">{{ item }}</option>
    </select>
  </label>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { CITIES_BY_PROVINCE, PROVINCES } from '../data/regions'

const props = withDefaults(defineProps<{
  province: string
  city: string
  allowAll?: boolean
}>(), { allowAll: true })

const emit = defineEmits<{
  'update:province': [value: string]
  'update:city': [value: string]
}>()

const cities = computed(() => CITIES_BY_PROVINCE[props.province] ?? [])
/** 全国与全省的“不选城市”语义不同，标签跟着省份选择变化，避免误读。 */
const cityAllLabel = computed(() => (props.province ? '全省（不限城市）' : '全部城市'))

function onProvince(event: Event): void {
  const value = (event.target as HTMLSelectElement).value
  emit('update:province', value)
  emit('update:city', props.allowAll ? '' : (CITIES_BY_PROVINCE[value]?.[0] ?? ''))
}

function onCity(event: Event): void {
  emit('update:city', (event.target as HTMLSelectElement).value)
}
</script>
