<script setup lang="ts">
import { VDropdownItem, Toast } from '@halo-dev/components'
import { useQueryClient } from '@tanstack/vue-query'
import { ref } from 'vue'
import IconImagePlus from '~icons/lucide/image-plus'
import { coverError, fillMissingCover } from '../api/cover'

const props = defineProps<{ postName: string }>()
const queryClient = useQueryClient()
const filling = ref(false)

async function fill() {
  if (filling.value) return
  filling.value = true
  try {
    const result = await fillMissingCover(props.postName)
    if (result.status === 'success') Toast.success('已补齐封面')
    else Toast.warning(result.message || '已跳过此文章')
    await queryClient.invalidateQueries({ queryKey: ['posts'] })
  } catch (error) {
    Toast.error(await coverError(error, '补齐封面失败'))
  } finally {
    filling.value = false
  }
}
</script>

<template>
  <VDropdownItem :disabled="filling" @click="fill">
    <template #prefix-icon><IconImagePlus class="h-4 w-4" aria-hidden="true" /></template>
    {{ filling ? '正在补齐封面' : '补齐封面' }}
  </VDropdownItem>
</template>
