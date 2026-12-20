<script setup lang="ts">
import {
  computed,
  getCurrentInstance,
  nextTick,
  onBeforeUnmount,
  reactive,
  ref,
  shallowRef,
} from 'vue'
import type { Editor } from '@tiptap/core'
import { VButton, VAlert, Toast, VLoading, VModal } from '@halo-dev/components'
import { consoleApiClient, coreApiClient } from '@halo-dev/api-client'
import IconPicAi from '~icons/mingcute/pic-ai-line'
import IconSparkles from '~icons/lucide/sparkles'
import IconPaintbrush from '~icons/lucide/paintbrush'
import IconShuffle from '~icons/lucide/shuffle'
import IconImages from '~icons/lucide/images'
import IconImageOff from '~icons/lucide/image-off'
import IconArrowRight from '~icons/lucide/arrow-right'
import IconArrowLeft from '~icons/lucide/arrow-left'
import IconChevronDown from '~icons/lucide/chevron-down'
import IconCheck from '~icons/lucide/check'
import IconCrop from '~icons/lucide/crop'
import IconDownload from '~icons/lucide/download'
import IconX from '~icons/lucide/x'
import CustomCoverGenerator from './CustomCoverGenerator.vue'
import CoverPreview from './CoverPreview.vue'
import CoverStage from './CoverStage.vue'
import PromptOptimizer from './PromptOptimizer.vue'
import { useAiImageOptions } from '../composables/useAiImageOptions'
import {
  applyCover,
  coverError,
  coverManagePermission,
  generatePreview,
  previewArticleImage,
  type CoverCandidate,
} from '../api/cover'
import type { CoverComposition } from '../utils/coverCanvas'

const props = defineProps<{ editor: Editor; isActive?: boolean; disabled?: boolean }>()

// The default editor owns the cover model and emits changes to the post form.
function findCoverEditor() {
  let parent = getCurrentInstance()?.proxy?.$parent
  while (parent) {
    if ('cover' in parent.$props && 'title' in parent.$props && 'raw' in parent.$props) {
      return parent
    }
    parent = parent.$parent
  }
}

const coverEditor = findCoverEditor()

const tabs = [
  { label: 'AI 生成', id: 'aiGenerated', icon: IconSparkles },
  { label: '正文图片', id: 'articleImage', icon: IconImages },
  { label: '自定义', id: 'customCover', icon: IconPaintbrush },
  { label: '随机图', id: 'randomImg', icon: IconShuffle },
] as const
type Source = (typeof tabs)[number]['id']

const showSources = ref(false)
const showDesigner = ref(false)
const showPreview = ref(false)
const designerActive = ref(false)
const previewFromDesigner = ref(false)
const tab = ref<Source>('aiGenerated')
const state = ref<'idle' | 'generating' | 'success' | 'failed'>('idle')
const postName = ref('')
const candidate = shallowRef<CoverCandidate>()
const composition = shallowRef<CoverComposition>()
const lastBackground = shallowRef<{ candidate: CoverCandidate; composition: CoverComposition }>()
const appliedUrl = ref('')
const error = ref('')
const applyError = ref('')
const applying = ref(false)
const elapsed = ref(0)
const articleImages = ref<{ source: string; alt: string }[]>([])
const trigger = ref<HTMLButtonElement>()
const previewEditor = ref<InstanceType<typeof CoverPreview>>()
const customEditor = ref<InstanceType<typeof CustomCoverGenerator>>()
const dialogVisible = computed(() => showSources.value || showDesigner.value || showPreview.value)
const dialogTitle = computed(() =>
  showPreview.value ? '封面预览' : showDesigner.value ? '自定义封面编辑器' : '封面生成工具',
)
const postTitle = computed(
  () => (coverEditor?.$props as { title?: string } | undefined)?.title?.trim() || '',
)
const currentCover = computed(
  () => appliedUrl.value || (coverEditor?.$props as { cover?: string } | undefined)?.cover || '',
)
let timer: number | undefined
let disposed = false
let lastPreview: (() => Promise<CoverCandidate>) | undefined
let defaultsLoaded = false

const aiModel = ref<string>()
const aiSize = ref('2560x1440')
const aiStyle = ref('默认')
const backgroundOnly = ref(false)
const defaultPrompt =
  '请为这篇博客文章创作一张适合作为文章封面的横版图片。\n' +
  '创作要求：准确提炼文章主题，突出核心概念；构图简洁、主体明确，适合 16:9 横版展示；\n' +
  '使用高级、统一的视觉风格，保证主体清晰、层次分明；不要生成任何文字、字母、Logo、水印或边框；\n' +
  '避免杂乱背景、低清晰度、畸形物体和重复元素。\n文章标题：{title}\n文章内容摘要：{content}'
const aiPrompt = ref(defaultPrompt)
const promptOptimizing = ref(false)
const {
  options: sizeOptions,
  loading: modelLoading,
  hasDeclaredSizes,
} = useAiImageOptions(aiModel, aiSize)
const compactSizes = computed(() =>
  sizeOptions.value.map(({ value }) => ({ label: value.replace('x', ' × '), value })),
)
const imageCapabilities = { imageGeneration: { textToImage: true } }
const styles = [
  '默认',
  '写实摄影',
  '二次元/动漫',
  '3D渲染',
  '赛博朋克',
  '水墨画',
  '油画',
  '扁平插画',
  '极简主义',
].map((value) => ({ label: value, value }))
const sources = [
  { label: '栗次元随机图', value: 'alcy', description: '从栗次元图库获取' },
  { label: '风景', value: 'views', description: '获取一张随机风景图' },
  { label: '自定义接口', value: 'custom', description: '使用插件设置里的图片接口' },
]
const randomType = ref('alcy')
const busy = computed(() => state.value === 'generating' || applying.value)

function currentPostName() {
  return (
    new URLSearchParams(location.search).get('name') ||
    location.pathname.match(/\/posts\/([^/]+)\/edit/)?.[1]
  )
}

function openWorkspace() {
  const name = currentPostName()
  if (!name) {
    Toast.warning('请先保存文章，再打开封面生成工具')
    return
  }
  if (postName.value !== name) {
    lastBackground.value = undefined
    appliedUrl.value = ''
    candidate.value = undefined
    tab.value = 'aiGenerated'
    state.value = 'idle'
  }
  postName.value = name
  refreshArticleImages()
  void loadDefaults()
  if (candidate.value && composition.value) {
    showPreview.value = true
  } else if (tab.value === 'customCover' && state.value === 'idle') {
    openDesigner()
  } else {
    showSources.value = true
  }
}

function refreshArticleImages() {
  const markup = new DOMParser().parseFromString(props.editor.getHTML(), 'text/html')
  const images = new Map<string, { source: string; alt: string }>()
  for (const element of markup.querySelectorAll('img[src]')) {
    const source = element.getAttribute('src')?.trim()
    if (!source || images.has(source)) continue
    try {
      const url = new URL(source, document.baseURI)
      if (!['http:', 'https:', 'blob:'].includes(url.protocol) && !/^data:image\//i.test(source))
        continue
      images.set(source, { source, alt: element.getAttribute('alt') || '' })
    } catch {
      // 仅展示具有有效图片地址的正文节点。
    }
  }
  articleImages.value = [...images.values()]
}

async function loadDefaults() {
  if (defaultsLoaded) return
  defaultsLoaded = true
  try {
    const { data } = await consoleApiClient.plugin.plugin.fetchPluginJsonConfig({
      name: 'coverImage',
    })
    const config = data as { ai?: { promptTemplate?: string }; random?: { defaultSource?: string } }
    const source = config.random?.defaultSource
    if (
      source &&
      randomType.value === 'alcy' &&
      sources.some((option) => option.value === source)
    ) {
      randomType.value = source
    }
    if (config.ai?.promptTemplate?.trim() && aiPrompt.value === defaultPrompt) {
      aiPrompt.value = config.ai.promptTemplate
    }
  } catch {
    // 生成入口可在无法读取插件设置时使用内置默认值。
  }
}

async function articleText() {
  const title = postTitle.value
  try {
    const { data: post } = await coreApiClient.content.post.getPost({ name: postName.value })
    return {
      title: title || post.spec.title,
      excerpt:
        post.spec.excerpt?.raw || post.status?.excerpt || props.editor.getText().slice(0, 170),
    }
  } catch {
    return { title: title || '', excerpt: props.editor.getText().slice(0, 170) }
  }
}

function stopTimer() {
  if (timer !== undefined) {
    window.clearInterval(timer)
    timer = undefined
  }
}

function openPreview(image: CoverCandidate, draft?: CoverComposition) {
  previewFromDesigner.value = showDesigner.value
  candidate.value = image
  composition.value =
    draft ??
    reactive<CoverComposition>({
      format: image.textLayout ? 'share' : 'original',
      cropX: 50,
      cropY: 50,
      compose: Boolean(image.textLayout),
      title: image.title?.slice(0, 160) || '',
      excerpt: image.excerpt?.slice(0, 170) || '',
      series: '',
      layout: 'headline',
    })
  if (image.textLayout) lastBackground.value = { candidate: image, composition: composition.value }
  applyError.value = ''
  state.value = 'idle'
  const visible = dialogVisible.value
  showSources.value = false
  showDesigner.value = false
  showPreview.value = visible
}

function resumeBackground() {
  if (lastBackground.value) {
    openPreview(lastBackground.value.candidate, lastBackground.value.composition)
  }
}

async function runPreview(load: () => Promise<CoverCandidate>) {
  if (busy.value) return
  const name = postName.value
  lastPreview = load
  state.value = 'generating'
  elapsed.value = 0
  const interval = window.setInterval(() => {
    elapsed.value++
  }, 1000)
  timer = interval
  try {
    const image = await load()
    if (!disposed && currentPostName() === name) openPreview(image)
  } catch (failure) {
    const message = await coverError(failure, '无法生成预览，请重试')
    if (!disposed && currentPostName() === name) {
      error.value = message
      state.value = 'failed'
    }
  } finally {
    window.clearInterval(interval)
    if (timer === interval) timer = undefined
  }
}

function generate() {
  if (tab.value === 'randomImg') {
    void runPreview(() =>
      generatePreview(postName.value, { type: 'randomImg', randomType: randomType.value }),
    )
    return
  }
  const withText = backgroundOnly.value
  void runPreview(async () => {
    const imageRequest = generatePreview(postName.value, {
      type: 'aiGenerated',
      model: aiModel.value,
      size: aiSize.value,
      style: aiStyle.value,
      prompt: aiPrompt.value,
      backgroundOnly: withText,
    })
    if (!withText) return imageRequest
    const [image, text] = await Promise.all([imageRequest, articleText()])
    return { ...image, ...text, textLayout: true }
  })
}

function selectArticleImage(source: string) {
  void runPreview(() => previewArticleImage(postName.value, source))
}

function openDesigner() {
  showSources.value = false
  designerActive.value = true
  showDesigner.value = true
}

function selectSource(source: Source) {
  if (busy.value) return
  tab.value = source
  if (source === 'customCover') openDesigner()
}

function previewDesign(image: Blob) {
  if (showDesigner.value) openPreview({ image })
}

function closeDialog() {
  if (applying.value) return
  showSources.value = false
  showPreview.value = false
  showDesigner.value = false
  designerActive.value = false
  candidate.value = undefined
  void nextTick(() => trigger.value?.focus())
}

function backToSources() {
  if (applying.value) return
  showPreview.value = false
  candidate.value = undefined
  if (previewFromDesigner.value) {
    showDesigner.value = true
  } else {
    showSources.value = true
  }
}

function returnFromDesigner() {
  tab.value = 'aiGenerated'
  showDesigner.value = false
  showSources.value = true
}

async function confirmCover(image: Blob, source?: string) {
  if (applying.value || !candidate.value) return
  if (currentPostName() !== postName.value) {
    closeDialog()
    Toast.warning('文章已切换，请重新打开封面生成工具')
    return
  }
  const name = postName.value
  applying.value = true
  applyError.value = ''
  try {
    const url = await applyCover(name, image, source, candidate.value.articleImage)
    state.value = 'success'
    showPreview.value = false
    designerActive.value = false
    candidate.value = undefined
    if (disposed || currentPostName() !== name) return
    appliedUrl.value = url
    coverEditor?.$emit('update:cover', url)
    showSources.value = true
    Toast.success('已应用封面')
  } catch (failure) {
    applyError.value = await coverError(failure, '无法应用封面，请重试')
  } finally {
    applying.value = false
  }
}

function insertToEditor() {
  if (!appliedUrl.value || postName.value !== currentPostName()) return
  const inserted = props.editor
    .chain()
    .focus()
    .insertContent({
      type: 'image',
      attrs: { src: appliedUrl.value, alt: '封面图' },
    })
    .run()
  if (!inserted) {
    Toast.warning('无法插入正文')
    return
  }
  Toast.success('已插入正文')
  state.value = 'idle'
  showSources.value = false
}

onBeforeUnmount(() => {
  disposed = true
  stopTimer()
})
</script>

<template>
  <div v-permission="[coverManagePermission]" class="cover-toolbar">
    <button
      ref="trigger"
      v-tooltip="'封面生成工具'"
      type="button"
      aria-label="封面生成工具"
      aria-haspopup="dialog"
      :aria-expanded="dialogVisible"
      :class="{ active: isActive || dialogVisible }"
      :disabled="disabled"
      class="cover-toolbar-button"
      @click="openWorkspace"
    >
      <IconPicAi aria-hidden="true" />
    </button>

    <VModal
      :visible="dialogVisible"
      :width="1320"
      height="min(800px, calc(100dvh - 3rem))"
      :aria-label="dialogTitle"
      :body-class="['cover-workspace-body']"
      :mount-to-body="true"
      :close-on-esc="!applying"
      class="cover-ui cover-workspace-modal"
      @update:visible="!$event && closeDialog()"
    >
      <template #header>
        <div class="cover-workspace-heading">
          <span class="cover-glyph">
            <IconCrop v-if="showPreview" aria-hidden="true" />
            <IconPaintbrush v-else-if="showDesigner" aria-hidden="true" />
            <IconPicAi v-else aria-hidden="true" />
          </span>
          <div class="cover-workspace-title">
            <h2>{{ dialogTitle }}</h2>
            <p v-if="postTitle" :title="postTitle">{{ postTitle }}</p>
          </div>
          <div class="cover-workspace-actions">
            <template v-if="showPreview">
              <VButton
                class="cover-secondary"
                :disabled="applying || previewEditor?.exporting"
                @click="backToSources"
              >
                <template #icon><IconArrowLeft aria-hidden="true" /></template>
                {{ previewFromDesigner ? '返回设计' : '返回来源' }}
              </VButton>
              <VButton
                class="cover-primary"
                color="primary"
                :disabled="!previewEditor?.ready"
                :loading="applying || previewEditor?.exporting"
                @click="previewEditor?.apply()"
              >
                <template #icon><IconCheck aria-hidden="true" /></template>
                应用封面
              </VButton>
            </template>
            <template v-else-if="showDesigner">
              <VButton
                class="cover-secondary"
                :disabled="customEditor?.exportingPreview"
                variant="ghost"
                @click="returnFromDesigner"
              >
                <template #icon><IconArrowLeft aria-hidden="true" /></template>
                返回来源
              </VButton>
              <VButton
                class="cover-secondary cover-download-action"
                aria-label="下载图片"
                @click="customEditor?.downloadImage()"
              >
                <template #icon><IconDownload aria-hidden="true" /></template>
                <span>下载图片</span>
              </VButton>
              <VButton
                class="cover-primary"
                color="primary"
                :loading="customEditor?.exportingPreview"
                @click="customEditor?.handleConfirm()"
              >
                预览封面
                <IconArrowRight class="cover-next" aria-hidden="true" />
              </VButton>
            </template>
            <template v-else-if="state === 'failed'">
              <VButton class="cover-secondary" @click="state = 'idle'">返回来源</VButton>
              <VButton
                v-if="lastPreview"
                class="cover-primary"
                color="primary"
                @click="runPreview(lastPreview)"
              >
                重试
              </VButton>
            </template>
            <template v-else-if="state === 'success'">
              <VButton class="cover-secondary" @click="state = 'idle'">返回来源</VButton>
              <VButton class="cover-primary" color="primary" @click="insertToEditor">
                插入正文
              </VButton>
            </template>
            <template v-else-if="state === 'idle'">
              <VButton
                v-if="tab === 'aiGenerated' && lastBackground"
                class="cover-secondary"
                @click="resumeBackground"
              >
                继续排版底图
              </VButton>
              <VButton
                v-if="tab === 'aiGenerated'"
                class="cover-primary"
                color="primary"
                :disabled="modelLoading || promptOptimizing"
                @click="generate"
              >
                {{ backgroundOnly ? '生成底图' : '生成预览' }}
                <IconArrowRight class="cover-next" aria-hidden="true" />
              </VButton>
              <VButton
                v-if="tab === 'randomImg'"
                class="cover-primary"
                color="primary"
                @click="generate"
              >
                获取随机图
                <IconArrowRight class="cover-next" aria-hidden="true" />
              </VButton>
            </template>
          </div>
          <button
            type="button"
            class="cover-close-button"
            aria-label="关闭封面工具"
            :disabled="applying"
            @click="closeDialog"
          >
            <IconX aria-hidden="true" />
          </button>
        </div>
      </template>

      <div class="cover-workspace-content">
        <CustomCoverGenerator
          v-if="designerActive"
          v-show="showDesigner"
          ref="customEditor"
          @confirm="previewDesign"
        />
        <CoverPreview
          v-if="showPreview && candidate && composition"
          ref="previewEditor"
          v-model:composition="composition"
          :candidate="candidate"
          :applying="applying"
          :error="applyError"
          @apply="confirmCover"
        />
        <template v-if="showSources">
          <div v-if="state === 'generating'" class="cover-source-feedback" role="status">
            <VLoading />
            <h3>正在准备封面预览</h3>
            <p class="cover-dimensions">已用时 {{ elapsed }} 秒</p>
          </div>
          <div v-else-if="state === 'failed'" class="cover-source-feedback">
            <VAlert color="danger" title="预览生成失败" :description="error" :closable="false" />
          </div>
          <CoverStage
            v-else-if="state === 'success'"
            class="cover-applied-stage"
            label="已应用到文章封面"
            landmark-label="已应用到文章封面"
          >
            <img :src="appliedUrl" alt="已应用的封面" />
          </CoverStage>

          <div v-else class="cover-studio cover-sources">
            <div class="cover-source-sidebar">
              <nav class="cover-tool-rail" aria-label="封面来源">
                <button
                  v-for="item in tabs"
                  :key="item.id"
                  type="button"
                  :aria-pressed="tab === item.id"
                  @click="selectSource(item.id)"
                >
                  <component :is="item.icon" aria-hidden="true" />
                  {{ item.label }}
                </button>
              </nav>

              <div class="cover-studio-panel cover-source-content">
                <div v-if="tab === 'aiGenerated'" class="cover-source-fields">
                  <h3>AI 生成</h3>
                  <div class="cover-model-field">
                    <FormKit
                      v-model="aiModel"
                      type="aiModelSelector"
                      name="cover-ai-model"
                      label="图片模型"
                      model-type="image-generation"
                      :available="true"
                      :clearable="true"
                      :required-capabilities="imageCapabilities"
                      placeholder="使用默认模型"
                    />
                  </div>
                  <div class="cover-ai-options">
                    <FormKit
                      v-model="aiSize"
                      type="select"
                      name="cover-ai-size"
                      label="尺寸 / 比例"
                      :options="compactSizes"
                      :disabled="modelLoading"
                      :help="
                        modelLoading
                          ? '正在读取模型尺寸'
                          : hasDeclaredSizes
                            ? undefined
                            : '当前显示通用尺寸'
                      "
                    />
                    <FormKit
                      v-model="aiStyle"
                      type="select"
                      name="cover-ai-style"
                      label="图片风格"
                      :options="styles"
                    />
                  </div>
                  <FormKit
                    v-model="aiPrompt"
                    type="textarea"
                    name="cover-ai-prompt"
                    label="提示词"
                    rows="5"
                    maxlength="8000"
                    :disabled="promptOptimizing"
                    help="可用 {title} 引用标题，{content} 引用正文摘要。"
                  />
                  <details class="cover-prompt-options">
                    <summary>
                      <IconSparkles aria-hidden="true" />
                      AI 优化提示词
                      <IconChevronDown class="cover-prompt-chevron" aria-hidden="true" />
                    </summary>
                    <PromptOptimizer
                      v-model="aiPrompt"
                      :post-name="postName"
                      :image-style="aiStyle"
                      :image-size="aiSize"
                      @update:loading="promptOptimizing = $event"
                    />
                  </details>
                  <label class="cover-background-toggle">
                    <span>
                      <strong>生成底图，手动排版</strong>
                      <span>在预览中添加标题、系列名和 Logo。</span>
                    </span>
                    <input
                      v-model="backgroundOnly"
                      class="cover-switch"
                      type="checkbox"
                      role="switch"
                    />
                  </label>
                </div>

                <div v-else-if="tab === 'articleImage'" class="cover-source-fields">
                  <h3>正文图片</h3>
                  <div v-if="!articleImages.length" class="cover-source-empty">
                    <span class="cover-glyph"><IconImageOff aria-hidden="true" /></span>
                    <strong>正文还没有图片</strong>
                    <p>在文章中插入图片，再回来选择封面。</p>
                  </div>
                  <div v-else class="cover-source-gallery" aria-label="正文图片">
                    <button
                      v-for="(item, index) in articleImages"
                      :key="item.source"
                      type="button"
                      class="cover-choice"
                      @click="selectArticleImage(item.source)"
                    >
                      <img :src="item.source" alt="" loading="lazy" />
                      <span>{{ item.alt || '正文图片 ' + (index + 1) }}</span>
                    </button>
                  </div>
                </div>

                <div v-else class="cover-source-fields">
                  <h3>随机图来源</h3>
                  <div class="cover-random-list" role="group" aria-label="随机图来源">
                    <button
                      v-for="source in sources"
                      :key="source.value"
                      type="button"
                      class="cover-choice"
                      :aria-pressed="source.value === randomType"
                      @click="randomType = source.value"
                    >
                      <span>
                        <strong>{{ source.label }}</strong>
                        <small>{{ source.description }}</small>
                      </span>
                      <IconCheck v-if="source.value === randomType" aria-hidden="true" />
                    </button>
                  </div>
                </div>
              </div>
            </div>
            <CoverStage label="当前封面">
              <img v-if="currentCover" :src="currentCover" alt="当前文章封面" />
              <div v-else class="cover-current-empty">
                <IconImageOff aria-hidden="true" />
                <span>这篇文章还没有封面</span>
              </div>
            </CoverStage>
          </div>
        </template>
      </div>
    </VModal>
  </div>
</template>

<style scoped>
@layer halo-plugins.coverImage {
  .cover-toolbar-button {
    display: grid;
    width: 1.75rem;
    height: 1.75rem;
    place-items: center;
    border-radius: var(--ui-radius-sm);
    color: var(--ui-color-foreground-secondary);
  }

  .cover-toolbar-button svg,
  .cover-next {
    width: 1rem;
    height: 1rem;
  }

  .cover-toolbar-button:is(:hover, .active) {
    background: var(--ui-color-surface-hover);
    color: var(--ui-color-foreground);
  }

  .cover-toolbar-button:focus-visible {
    outline: 2px solid var(--ui-color-ring);
    outline-offset: 2px;
  }

  .cover-toolbar-button:disabled {
    opacity: var(--ui-opacity-disabled);
  }

  :global(.modal-wrapper.cover-workspace-modal .modal-layer) {
    background: var(--ui-color-overlay);
  }

  :global(.modal-wrapper.cover-workspace-modal .modal-content) {
    width: calc(100vw - 48px);
    overflow: hidden;
    border: 1px solid var(--cover-border);
    border-radius: var(--ui-radius-xl);
    background: var(--cover-surface);
  }

  :global(.modal-wrapper.cover-workspace-modal .modal-content > .modal-header) {
    padding: 0;
    border-color: var(--cover-border);
  }

  :global(.modal-wrapper.cover-workspace-modal .modal-content .cover-workspace-body) {
    height: 100%;
    min-height: 0;
    padding: 0;
  }

  .cover-workspace-heading {
    display: flex;
    width: 100%;
    min-height: 66px;
    align-items: center;
    gap: 0.75rem;
    padding: 0.625rem 1.0625rem;
  }

  .cover-workspace-title {
    min-width: 0;
    flex: 1;
  }

  .cover-workspace-title h2 {
    margin: 0;
    font-size: 1rem;
    line-height: 1.35;
    font-weight: 650;
  }

  .cover-workspace-title p {
    overflow: hidden;
    margin: 0.125rem 0 0;
    color: var(--cover-muted);
    font-size: 0.75rem;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .cover-close-button {
    display: grid;
    width: 34px;
    height: 34px;
    flex: none;
    place-items: center;
    border-radius: var(--ui-radius-lg);
    color: var(--cover-muted);
  }

  .cover-close-button:not(:disabled):hover {
    background: var(--ui-color-surface-hover);
    color: var(--cover-ink);
  }

  .cover-close-button svg {
    width: 17px;
    height: 17px;
  }

  .cover-workspace-actions {
    display: flex;
    flex: none;
    align-items: center;
    flex-wrap: wrap;
    gap: 0.375rem;
  }

  .cover-workspace-content,
  .cover-applied-stage {
    height: 100%;
    min-height: 0;
  }

  .cover-sources {
    --cover-panel-width: 24rem;
  }

  .cover-source-sidebar {
    display: grid;
    min-width: 0;
    min-height: 0;
    grid-template-columns: 64px minmax(0, 1fr);
  }

  .cover-source-content {
    padding: 1.125rem;
  }

  .cover-source-fields {
    display: grid;
    gap: 0.875rem;
  }

  .cover-source-fields h3 {
    margin: 0;
    font-size: 0.875rem;
    font-weight: 650;
  }

  .cover-source-fields :deep(.formkit-outer) {
    min-width: 0;
    margin: 0;
    padding-block: 0;
  }

  .cover-source-fields :deep(.formkit-wrapper) {
    gap: 0.375rem;
  }

  .cover-source-fields :deep(.formkit-inner) {
    max-width: none;
    border-color: var(--cover-border);
    border-radius: var(--ui-radius-lg);
  }

  .cover-source-fields :deep(.formkit-label) {
    color: var(--cover-ink);
    font-size: 0.75rem;
    font-weight: 550;
  }

  .cover-source-fields :deep(.formkit-help) {
    margin-top: 0.25rem;
    color: var(--cover-muted);
    font-size: 0.6875rem;
  }

  .cover-source-fields :deep(.formkit-inner:focus-within) {
    border-color: var(--ui-color-ring);
  }

  .cover-ai-options {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 0.625rem;
  }

  .cover-prompt-options {
    padding: 0 0.625rem;
    border: 1px solid var(--cover-border);
    border-radius: var(--ui-radius-lg);
    background: var(--cover-canvas);
  }

  .cover-prompt-options summary {
    display: flex;
    min-height: 36px;
    align-items: center;
    gap: 0.375rem;
    color: var(--cover-ink);
    font-size: 0.75rem;
    font-weight: 550;
    list-style: none;
    cursor: pointer;
  }

  .cover-prompt-options svg {
    width: 15px;
    height: 15px;
  }

  .cover-prompt-options summary::-webkit-details-marker {
    display: none;
  }

  .cover-prompt-chevron {
    margin-left: auto;
  }

  .cover-prompt-options[open] .cover-prompt-chevron {
    transform: rotate(180deg);
  }

  .cover-prompt-options[open] {
    padding-bottom: 0.625rem;
  }

  .cover-background-toggle {
    display: flex;
    min-height: 3.5rem;
    align-items: center;
    justify-content: space-between;
    gap: 0.75rem;
    padding: 0.5rem 0.625rem;
    border-top: 1px solid var(--cover-border);
    cursor: pointer;
  }

  .cover-background-toggle strong,
  .cover-background-toggle > span > span {
    display: block;
    font-size: 0.75rem;
  }

  .cover-background-toggle > span > span {
    margin-top: 0.125rem;
    color: var(--cover-muted);
    font-size: 0.6875rem;
  }

  .cover-current-empty,
  .cover-source-empty,
  .cover-source-feedback {
    display: grid;
    min-height: 9rem;
    align-content: center;
    justify-items: center;
    gap: 0.5rem;
    text-align: center;
  }

  .cover-current-empty {
    color: var(--cover-muted);
    font-size: 0.8125rem;
  }

  .cover-current-empty svg {
    width: 29px;
    height: 29px;
    color: var(--cover-muted);
    stroke-width: 1.4;
  }

  .cover-source-empty p,
  .cover-source-feedback p {
    margin: 0;
    color: var(--cover-muted);
    font-size: 0.75rem;
  }

  .cover-source-feedback {
    height: 100%;
    padding: 1.25rem;
  }

  .cover-source-feedback h3 {
    margin: 0;
    font-size: 0.9375rem;
    font-weight: 650;
  }

  .cover-source-gallery {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 0.625rem;
  }

  .cover-source-gallery button {
    display: grid;
    align-content: start;
    gap: 0;
    overflow: hidden;
  }

  .cover-source-gallery img {
    display: block;
    width: 100%;
    aspect-ratio: 4 / 3;
    background: var(--cover-canvas);
    object-fit: cover;
  }

  .cover-source-gallery span {
    overflow: hidden;
    padding: 0.45rem 0.5rem;
    font-size: 0.75rem;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .cover-random-list {
    display: grid;
    gap: 0.625rem;
  }

  .cover-random-list button {
    justify-content: space-between;
    padding: 0.625rem 0.75rem;
  }

  .cover-random-list :is(strong, small) {
    display: block;
  }

  .cover-random-list strong {
    font-size: 0.8125rem;
  }

  .cover-random-list small {
    margin-top: 0.125rem;
    color: var(--cover-muted);
    font-size: 0.75rem;
  }

  @media (max-width: 760px) {
    :global(.modal-wrapper.cover-workspace-modal .modal-content) {
      width: calc(100vw - 16px);
    }

    :global(.modal-wrapper.cover-workspace-modal .modal-content .cover-workspace-body) {
      height: auto;
      overflow-y: auto;
    }

    .cover-workspace-heading {
      display: grid;
      grid-template-columns: auto minmax(0, 1fr) auto;
      gap: 0.5rem;
      padding: 0.625rem 0.75rem;
    }

    .cover-close-button {
      grid-column: 3;
      grid-row: 1;
    }

    .cover-workspace-actions:not(:empty) {
      grid-column: 1 / -1;
      justify-content: end;
      padding-top: 0.25rem;
    }

    .cover-source-sidebar {
      grid-template-columns: minmax(0, 1fr);
    }

    .cover-source-content {
      padding: 0.875rem 1rem;
    }

    .cover-workspace-content {
      height: auto;
    }

    .cover-workspace-actions :deep(.btn) {
      padding-inline: 10px;
    }
  }

  @media (max-width: 340px) {
    .cover-download-action span {
      display: none;
    }
  }
}
</style>
