<script lang="ts" setup>
import { onBeforeUnmount, ref, watch } from 'vue'
import { Toast, VAlert, VButton } from '@halo-dev/components'
import { useCoverPromptOptimization } from '../composables/useCoverPromptOptimization'

const prompt = defineModel<string>({ required: true })
const props = defineProps<{
  postName: string
  imageStyle: string
  imageSize: string
}>()
const emit = defineEmits<{ 'update:loading': [value: boolean] }>()
const textModel = ref<string>()
const { loading, error, canUndo, optimize, undo } = useCoverPromptOptimization(prompt, () => ({
  postName: props.postName,
  model: textModel.value,
  style: props.imageStyle,
  size: props.imageSize,
}))

watch(loading, (value) => emit('update:loading', value))
onBeforeUnmount(() => emit('update:loading', false))

async function handleOptimize() {
  if (await optimize()) Toast.success('提示词已优化，可继续修改后生成封面')
}
</script>

<template>
  <div class="cover-prompt-optimizer">
    <div class="cover-model-field">
      <FormKit
        v-model="textModel"
        type="aiModelSelector"
        name="cover-prompt-model"
        label="文本模型"
        model-type="language"
        :available="true"
        :clearable="true"
        :disabled="loading"
        placeholder="使用默认文本模型"
        help="结合已保存的文章、尺寸和风格改写当前提示词。"
      />
    </div>
    <div class="cover-prompt-actions">
      <VButton
        class="cover-secondary"
        size="sm"
        :loading="loading"
        :disabled="loading"
        @click="handleOptimize"
      >
        {{ loading ? '正在优化' : '开始优化' }}
      </VButton>
      <VButton v-if="canUndo" class="cover-secondary" size="sm" :disabled="loading" @click="undo"
        >撤销优化</VButton
      >
    </div>
    <VAlert v-if="error" color="danger" :title="error" :closable="false" />
  </div>
</template>

<style scoped>
@layer halo-plugins.coverImage {
  .cover-prompt-optimizer {
    display: grid;
    gap: 0.625rem;
  }

  .cover-prompt-actions {
    display: flex;
    flex-wrap: wrap;
    gap: 0.5rem;
  }
}
</style>
