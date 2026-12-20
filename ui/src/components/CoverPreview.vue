<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watchEffect } from 'vue'
import { VAlert, VLoading } from '@halo-dev/components'
import IconImagePlus from '~icons/lucide/image-plus'
import IconCheck from '~icons/lucide/check'
import IconAlignLeft from '~icons/lucide/align-left'
import IconAlignCenter from '~icons/lucide/align-center'
import CoverStage from './CoverStage.vue'
import type { CoverCandidate } from '../api/cover'
import { paintCover, type CoverComposition } from '../utils/coverCanvas'

const props = defineProps<{
  candidate: CoverCandidate
  applying: boolean
  error?: string
}>()

const emit = defineEmits<{
  apply: [image: Blob, source?: string]
}>()

const sizes = {
  share: { width: 1200, height: 630 },
  landscape: { width: 1280, height: 720 },
  square: { width: 960, height: 960 },
}
const formats = [
  { value: 'original', label: '原图', ratio: '3 / 2' },
  { value: 'share', label: '分享卡片', ratio: '1200 / 630', detail: '1200 × 630' },
  { value: 'landscape', label: '宽屏', ratio: '16 / 9', detail: '16:9' },
  { value: 'square', label: '方形', ratio: '1 / 1', detail: '1:1' },
] as const

const composition = defineModel<CoverComposition>('composition', { required: true })

const sourceUrl = URL.createObjectURL(props.candidate.image)
const original = ref<HTMLImageElement>()
const canvas = ref<HTMLCanvasElement>()
const natural = ref({ width: 0, height: 0 })
const exporting = ref(false)
const loadError = ref('')
const exportError = ref('')
const logoError = ref('')
let logoSelection = 0

const ready = computed(() => natural.value.width > 0 && natural.value.height > 0)
const edited = computed(() => composition.value.compose || composition.value.format !== 'original')
const dimensions = computed(() => {
  if (!ready.value) return { width: 1, height: 1 }
  if (composition.value.format !== 'original') return sizes[composition.value.format]
  const { width, height } = natural.value
  const scale = Math.min(1, 1440 / Math.max(width, height))
  return {
    width: Math.max(1, Math.round(width * scale)),
    height: Math.max(1, Math.round(height * scale)),
  }
})
const cropAxis = computed(() => {
  if (!ready.value || composition.value.format === 'original') return ''
  const nativeRatio = natural.value.width / natural.value.height
  const targetRatio = dimensions.value.width / dimensions.value.height
  if (Math.abs(nativeRatio - targetRatio) < 0.001) return ''
  return nativeRatio > targetRatio ? 'horizontal' : 'vertical'
})
const outputSize = computed(() => (edited.value ? dimensions.value : natural.value))

function centerCrop() {
  composition.value.cropX = 50
  composition.value.cropY = 50
}

function onImageLoad() {
  if (!original.value) return
  natural.value = { width: original.value.naturalWidth, height: original.value.naturalHeight }
}

function draw() {
  if (!ready.value || !edited.value || !canvas.value || !original.value) return
  const { width, height } = dimensions.value
  const design = composition.value
  paintCover(
    canvas.value,
    original.value,
    width,
    height,
    design.cropX / 100,
    design.cropY / 100,
    design.compose ? design : undefined,
  )
}

watchEffect(draw, { flush: 'post' })

async function changeLogo(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  const selection = ++logoSelection
  logoError.value = ''
  if (!file.type.startsWith('image/') || file.size > 4 * 1024 * 1024) {
    logoError.value = '请选择 4 MB 以内的图片'
    return
  }
  const url = URL.createObjectURL(file)
  try {
    const image = new Image()
    image.src = url
    await image.decode()
    if (selection === logoSelection) composition.value.logo = image
  } catch {
    if (selection === logoSelection) logoError.value = 'Logo 图片无法打开'
  } finally {
    URL.revokeObjectURL(url)
  }
}

function removeLogo() {
  logoSelection++
  composition.value.logo = undefined
  logoError.value = ''
}

async function apply() {
  if (exporting.value || props.applying || !ready.value) return
  if (!edited.value) {
    emit('apply', props.candidate.image, props.candidate.source)
    return
  }
  exporting.value = true
  exportError.value = ''
  try {
    draw()
    const image = await new Promise<Blob>((resolve, reject) => {
      canvas.value?.toBlob((file) => {
        if (file) resolve(file)
        else reject(new Error('无法导出封面'))
      }, 'image/png')
      if (!canvas.value) reject(new Error('封面预览尚未就绪'))
    })
    emit('apply', image)
  } catch {
    exportError.value = '无法导出封面，请重新选择图片'
  } finally {
    exporting.value = false
  }
}

onBeforeUnmount(() => URL.revokeObjectURL(sourceUrl))
defineExpose({ apply, ready, exporting })
</script>

<template>
  <div class="cover-studio cover-proof">
    <aside class="cover-studio-panel cover-proof-controls" aria-label="封面调整">
      <section class="cover-proof-section">
        <h3>裁剪</h3>
        <fieldset aria-label="封面比例">
          <div class="cover-format-options">
            <button
              v-for="format in formats"
              :key="format.value"
              type="button"
              class="cover-choice cover-format-choice"
              :aria-pressed="composition.format === format.value"
              @click="composition.format = format.value"
            >
              <span
                class="cover-format-frame"
                :style="{ aspectRatio: format.ratio }"
                aria-hidden="true"
              />
              <span>
                <strong>{{ format.label }}</strong>
                <small v-if="'detail' in format">{{ format.detail }}</small>
              </span>
            </button>
          </div>
        </fieldset>

        <div v-if="cropAxis" class="cover-crop-position">
          <label class="cover-field">
            <span>{{ cropAxis === 'horizontal' ? '水平裁剪位置' : '垂直裁剪位置' }}</span>
            <input
              v-if="cropAxis === 'horizontal'"
              v-model.number="composition.cropX"
              type="range"
              min="0"
              max="100"
            />
            <input v-else v-model.number="composition.cropY" type="range" min="0" max="100" />
          </label>
          <button type="button" class="cover-inline-action" @click="centerCrop">居中</button>
        </div>
      </section>

      <section v-if="candidate.textLayout" class="cover-proof-section">
        <label class="cover-compose-toggle">
          <strong>文字和 Logo</strong>
          <input
            v-model="composition.compose"
            type="checkbox"
            role="switch"
            class="cover-switch"
            aria-label="叠加文字和 Logo"
          />
        </label>
        <template v-if="composition.compose">
          <fieldset>
            <legend>版式</legend>
            <div class="cover-layout-options">
              <button
                type="button"
                class="cover-choice"
                :aria-pressed="composition.layout === 'headline'"
                @click="composition.layout = 'headline'"
              >
                <span class="cover-layout-sample"><IconAlignLeft aria-hidden="true" /></span>
                左下标题
              </button>
              <button
                type="button"
                class="cover-choice"
                :aria-pressed="composition.layout === 'centered'"
                @click="composition.layout = 'centered'"
              >
                <span class="cover-layout-sample"><IconAlignCenter aria-hidden="true" /></span>
                居中标题
              </button>
            </div>
          </fieldset>
          <label class="cover-field">
            <span>标题</span>
            <textarea v-model="composition.title" rows="2" maxlength="160" />
          </label>
          <label class="cover-field">
            <span>副标题</span>
            <textarea v-model="composition.excerpt" rows="2" maxlength="170" />
          </label>
          <label class="cover-field">
            <span>系列名</span>
            <input v-model="composition.series" type="text" maxlength="48" />
          </label>

          <div class="cover-proof-logo">
            <label class="cover-logo-upload">
              <IconCheck v-if="composition.logo" aria-hidden="true" />
              <IconImagePlus v-else aria-hidden="true" />
              <span>{{ composition.logo ? '更换 Logo' : '添加 Logo' }}</span>
              <input type="file" accept="image/*" @change="changeLogo" />
            </label>
            <button
              v-if="composition.logo"
              type="button"
              class="cover-inline-action"
              @click="removeLogo"
            >
              移除
            </button>
          </div>
          <p v-if="logoError" class="cover-proof-error" role="alert">{{ logoError }}</p>
        </template>
      </section>
      <div v-if="error || exportError" class="cover-proof-alert" role="alert">
        <VAlert color="danger" :title="error || exportError" :closable="false" />
      </div>
    </aside>

    <CoverStage label="输出预览">
      <template #meta>
        <span v-if="ready" class="cover-dimensions">
          {{ outputSize.width }} × {{ outputSize.height }} px
        </span>
      </template>
      <VLoading v-if="!ready && !loadError" />
      <p v-if="loadError" role="alert">{{ loadError }}</p>
      <img
        v-show="ready && !edited"
        ref="original"
        :src="sourceUrl"
        alt="待应用的封面"
        @load="onImageLoad"
        @error="loadError = '图片无法打开，请返回并重新选图'"
      />
      <canvas
        v-show="ready && edited"
        ref="canvas"
        :width="dimensions.width"
        :height="dimensions.height"
        role="img"
        aria-label="调整后的封面"
      />
    </CoverStage>
  </div>
</template>

<style scoped>
@layer halo-plugins.coverImage {
  .cover-proof {
    --cover-panel-width: 21rem;
  }

  .cover-proof-section {
    display: grid;
    min-width: 0;
    gap: 0.875rem;
    padding: 1.125rem 1.25rem;
    border-bottom: 1px solid var(--cover-border);
  }

  .cover-proof-alert {
    padding: 1rem 1.25rem;
  }

  .cover-proof-section h3 {
    margin: 0;
    font-size: 0.9375rem;
    font-weight: 650;
  }

  .cover-proof-section fieldset {
    min-width: 0;
    margin: 0;
    padding: 0;
    border: 0;
  }

  .cover-proof-section legend {
    padding: 0 0 0.4rem;
    color: var(--cover-muted);
    font-size: 0.75rem;
    font-weight: 550;
  }

  .cover-format-options,
  .cover-layout-options {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 0.375rem;
  }

  .cover-format-choice {
    min-height: 3.125rem;
    padding: 0.5rem;
    font-size: 0.75rem;
  }

  .cover-format-frame {
    width: 1.15rem;
    flex: none;
    border: 1px solid currentColor;
    border-radius: var(--ui-radius-xs);
  }

  .cover-format-choice :is(strong, small) {
    display: block;
    white-space: nowrap;
  }

  .cover-format-choice strong {
    font-weight: 600;
  }

  .cover-format-choice small {
    color: var(--cover-muted);
    font-family: var(--cover-mono);
    font-size: 0.625rem;
  }

  .cover-crop-position {
    display: flex;
    align-items: end;
    gap: 0.75rem;
    margin-top: 0.25rem;
  }

  .cover-crop-position .cover-field {
    flex: 1;
  }

  .cover-inline-action {
    min-height: 28px;
    padding: 0.125rem 0.375rem;
    border-radius: var(--ui-radius-md);
    color: var(--cover-ink);
    font-size: 0.75rem;
    font-weight: 600;
  }

  .cover-inline-action:hover {
    background: var(--ui-color-surface-hover);
  }

  .cover-compose-toggle {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 0.75rem;
    cursor: pointer;
  }

  .cover-compose-toggle strong {
    font-size: 0.875rem;
    font-weight: 650;
  }

  .cover-layout-options button {
    display: grid;
    justify-items: stretch;
    padding: 6px 6px 8px;
    text-align: center;
    font-size: 0.75rem;
  }

  .cover-layout-sample {
    display: grid;
    min-height: 34px;
    place-items: center;
    border-radius: var(--ui-radius-md);
    background: var(--cover-subtle);
  }

  .cover-layout-sample svg,
  .cover-logo-upload svg {
    width: 16px;
    height: 16px;
    flex: none;
  }

  .cover-proof-logo {
    display: flex;
    align-items: center;
    gap: 0.625rem;
  }

  .cover-logo-upload {
    position: relative;
    display: flex;
    min-height: 2.25rem;
    flex: 1;
    align-items: center;
    gap: 0.45rem;
    padding: 0.375rem 0.625rem;
    border: 1px dashed var(--cover-border);
    border-radius: var(--ui-radius-lg);
    color: var(--cover-ink);
    font-size: 0.8125rem;
    cursor: pointer;
  }

  .cover-logo-upload:hover,
  .cover-logo-upload:focus-within {
    border-color: var(--ui-color-border-strong);
    background: var(--ui-color-surface-hover);
  }

  .cover-logo-upload:focus-within {
    outline: 2px solid var(--ui-color-ring);
    outline-offset: 2px;
  }

  .cover-logo-upload input {
    position: absolute;
    inset: 0;
    width: 100%;
    opacity: 0;
    cursor: pointer;
  }

  .cover-proof-error {
    margin: 0;
    color: var(--cover-danger);
    font-size: 0.8125rem;
  }

  @media (max-width: 760px) {
    .cover-proof :deep(.cover-stage-pane) {
      order: -1;
    }

    .cover-proof-section {
      padding: 0.875rem 1rem;
    }
  }
}
</style>
