<template>
  <div class="cover-studio cover-designer">
    <aside class="cover-designer-inspector" aria-label="设计设置">
      <nav class="cover-tool-rail" aria-label="设计分组">
        <button
          v-for="item in sections"
          :key="item.id"
          type="button"
          :aria-pressed="section === item.id"
          @click="section = item.id"
        >
          <component :is="item.icon" aria-hidden="true" />
          {{ item.label }}
        </button>
      </nav>

      <div class="cover-studio-panel">
        <div v-show="section === 'text'" class="cover-designer-fields">
          <h3>文字</h3>
          <div class="cover-designer-row">
            <label class="cover-field">
              <span>左标题</span>
              <input v-model="config.titleLeft" type="text" placeholder="左标题" maxlength="4" />
            </label>
            <label class="cover-field">
              <span>右标题</span>
              <input v-model="config.titleRight" type="text" placeholder="右标题" maxlength="4" />
            </label>
          </div>
          <label class="cover-field">
            <span>描述</span>
            <textarea v-model="config.description" rows="2" placeholder="添加一句简短描述" />
          </label>
          <label class="cover-field">
            <span>字重</span>
            <select v-model="config.titleFontWeight">
              <option value="400">常规</option>
              <option value="500">中等</option>
              <option value="600">半粗</option>
              <option value="700">粗体</option>
              <option value="800">特粗</option>
              <option value="900">黑体</option>
            </select>
          </label>
          <label class="cover-field">
            <span class="cover-value-label">
              字号 <output class="cover-dimensions">{{ config.titleFontSize }} px</output>
            </span>
            <input
              v-model.number="config.titleFontSize"
              type="range"
              min="100"
              max="240"
              step="10"
            />
          </label>
        </div>

        <div v-show="section === 'background'" class="cover-designer-fields">
          <h3>背景</h3>
          <fieldset class="cover-designer-palette">
            <legend>预设背景</legend>
            <div class="cover-preset-grid">
              <button
                v-for="bg in bgPresets"
                :key="bg.id"
                type="button"
                class="cover-preset"
                :aria-pressed="config.bgPresetId === bg.id"
                :aria-label="bg.name"
                :style="{ backgroundImage: bg.css }"
                :title="bg.name"
                @click="config.bgPresetId = bg.id"
              >
                <span v-if="config.bgPresetId === bg.id">
                  <IconCheck aria-hidden="true" />
                </span>
              </button>
            </div>
          </fieldset>
          <fieldset class="cover-designer-gradient">
            <legend>自定义渐变</legend>
            <div class="cover-designer-row">
              <label class="cover-field">
                <span>起始色</span>
                <input v-model="config.customColor1" type="color" />
              </label>
              <label class="cover-field">
                <span>结束色</span>
                <input v-model="config.customColor2" type="color" />
              </label>
            </div>
            <label class="cover-field">
              <span>渐变类型</span>
              <select v-model="config.gradientType">
                <option value="linear">线性</option>
                <option value="radial">径向</option>
              </select>
            </label>
            <VButton
              class="cover-secondary"
              :disabled="config.bgPresetId === -1"
              @click="config.bgPresetId = -1"
            >
              {{ config.bgPresetId === -1 ? '已应用自定义渐变' : '应用自定义渐变' }}
            </VButton>
          </fieldset>
        </div>

        <div v-show="section === 'icon'" class="cover-designer-fields">
          <h3>图标</h3>
          <div @click.stop>
            <!-- @vue-ignore -->
            <FormKit
              v-model="config.iconSvg"
              type="iconify"
              label="选择图标"
              format="svg"
              :value-only="true"
              :disabled="!!config.customIconUrl"
            />
          </div>
          <div @click.stop>
            <!-- @vue-ignore -->
            <FormKit
              v-model="config.customIconUrl"
              type="attachment"
              label="或选择附件图片"
              :accepts="['image/*']"
              :disabled="!!config.iconSvg"
            />
          </div>
          <div class="cover-designer-row cover-icon-background">
            <label class="cover-field">
              <span>图标背景色</span>
              <input
                v-model="config.iconBgColor"
                type="color"
                :disabled="config.iconBgTransparent"
              />
            </label>
            <label class="cover-icon-transparent">
              <input v-model="config.iconBgTransparent" type="checkbox" />
              透明背景
            </label>
          </div>
          <label class="cover-field">
            <span class="cover-value-label">
              圆角 <output class="cover-dimensions">{{ config.iconRadius }} px</output>
            </span>
            <input v-model.number="config.iconRadius" type="range" min="0" max="100" />
          </label>
          <VButton
            v-if="config.iconSvg || config.customIconUrl"
            class="cover-secondary"
            @click="clearIcon"
          >
            清除图标
          </VButton>
        </div>
      </div>
    </aside>

    <CoverStage label="实时预览">
      <template #meta><span class="cover-dimensions">1200 × 630 px</span></template>
      <canvas ref="canvasRef" width="1200" height="630" role="img" aria-label="自定义封面画布" />
    </CoverStage>
  </div>
</template>

<script lang="ts" setup>
import { ref, reactive, watch, onMounted, nextTick, computed } from 'vue'
import { VButton, Toast } from '@halo-dev/components'
import { FormKit } from '@formkit/vue'
import IconType from '~icons/lucide/type'
import IconImage from '~icons/lucide/image'
import IconPalette from '~icons/lucide/palette'
import IconCheck from '~icons/lucide/check'
import CoverStage from './CoverStage.vue'
import { bgPresets as bgData, type BgPreset } from '@/data/backgrounds'

const emit = defineEmits<{ (e: 'confirm', image: Blob): void }>()

const canvasRef = ref<HTMLCanvasElement | null>(null)
const exportingPreview = ref(false)
const loadedIcon = ref<HTMLImageElement | null>(null)
const bgPresets = ref<BgPreset[]>(bgData)
const sections = [
  { id: 'text', label: '文字', icon: IconType },
  { id: 'background', label: '背景', icon: IconPalette },
  { id: 'icon', label: '图标', icon: IconImage },
] as const
const section = ref<(typeof sections)[number]['id']>('text')

const config = reactive({
  titleLeft: '文章',
  titleRight: '封面',
  titleFontSize: 140,
  titleFontWeight: '700',
  description: '',
  iconSvg: '' as string,
  customIconUrl: '',
  iconBgColor: '#176348',
  iconBgTransparent: false,
  iconRadius: 40,
  bgPresetId: 91,
  customColor1: '#143c30',
  customColor2: '#538972',
  gradientType: 'linear' as 'linear' | 'radial',
})

// 当前选中的背景预设
const currentBgPreset = computed(() => bgPresets.value.find((p) => p.id === config.bgPresetId))

// 加载字体
const fontLoaded = ref(false)
async function loadFont() {
  if (fontLoaded.value) return
  // 检查是否已经加载过
  const existingLink = document.querySelector('link[href*="tengxiang.css"]')
  if (!existingLink) {
    const link = document.createElement('link')
    link.rel = 'stylesheet'
    link.href = '/plugins/coverImage/assets/static/fonts/tengxiang/tengxiang.css'
    document.head.appendChild(link)
  }
  // 等待字体加载
  try {
    await document.fonts.ready
    await new Promise((resolve) => setTimeout(resolve, 100))
  } catch (e) {
    console.warn('Font loading warning:', e)
  }
  fontLoaded.value = true
  renderCanvas()
}

// 清除图标
function clearIcon() {
  config.iconSvg = ''
  config.customIconUrl = ''
  loadedIcon.value = null
  renderCanvas()
}

function getFontFamily(): string {
  return '"coverImage-tengxiang", "PingFang SC", "Microsoft YaHei", sans-serif'
}

function roundRect(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number,
) {
  ctx.beginPath()
  ctx.moveTo(x + r, y)
  ctx.lineTo(x + w - r, y)
  ctx.quadraticCurveTo(x + w, y, x + w, y + r)
  ctx.lineTo(x + w, y + h - r)
  ctx.quadraticCurveTo(x + w, y + h, x + w - r, y + h)
  ctx.lineTo(x + r, y + h)
  ctx.quadraticCurveTo(x, y + h, x, y + h - r)
  ctx.lineTo(x, y + r)
  ctx.quadraticCurveTo(x, y, x + r, y)
  ctx.closePath()
}

function draw3DText(
  ctx: CanvasRenderingContext2D,
  text: string,
  x: number,
  y: number,
  fontSize: number,
  fontWeight: string,
  align: CanvasTextAlign,
) {
  ctx.font = `${fontWeight} ${fontSize}px ${getFontFamily()}`
  ctx.textAlign = align
  ctx.textBaseline = 'middle'
  ;[
    { o: 8, c: 'rgba(0,0,0,0.1)' },
    { o: 4, c: 'rgba(0,0,0,0.15)' },
    { o: 2, c: 'rgba(0,0,0,0.2)' },
  ].forEach((l) => {
    ctx.fillStyle = l.c
    ctx.fillText(text, x + l.o, y + l.o)
  })
  ctx.fillStyle = '#fff'
  ctx.shadowColor = 'rgba(0,0,0,0.3)'
  ctx.shadowBlur = 10
  ctx.shadowOffsetX = 4
  ctx.shadowOffsetY = 4
  ctx.fillText(text, x, y)
  ctx.shadowColor = 'transparent'
  ctx.shadowBlur = 0
  ctx.shadowOffsetX = 0
  ctx.shadowOffsetY = 0
}

// 解析 CSS 渐变
function parseGradient(
  css: string,
  W: number,
  H: number,
): { type: 'linear' | 'radial'; colors: { offset: number; color: string }[]; angle: number } {
  const colors: { offset: number; color: string }[] = []
  let type: 'linear' | 'radial' = 'linear'
  let angle = 135

  const linearMatch = css.match(/linear-gradient\s*\(([^)]+)\)/i)
  const radialMatch = css.match(/radial-gradient\s*\(([^)]+)\)/i)

  let content = ''
  if (linearMatch) {
    type = 'linear'
    content = linearMatch[1]
  } else if (radialMatch) {
    type = 'radial'
    content = radialMatch[1]
  } else {
    const bgColorMatch = css.match(/#[a-fA-F0-9]{3,8}/i)
    const c = bgColorMatch ? bgColorMatch[0] : '#667eea'
    return {
      type: 'linear',
      colors: [
        { offset: 0, color: c },
        { offset: 1, color: c },
      ],
      angle: 0,
    }
  }

  // 解析角度
  const angleMatch = content.match(/^(-?\d+)deg/)
  const toMatch = content.match(
    /^to\s+(top|bottom|left|right|top\s+left|top\s+right|bottom\s+left|bottom\s+right)/i,
  )

  if (angleMatch) {
    angle = parseInt(angleMatch[1])
  } else if (toMatch) {
    const dir = toMatch[1].toLowerCase().replace(/\s+/g, ' ')
    const dirMap: Record<string, number> = {
      top: 0,
      right: 90,
      bottom: 180,
      left: 270,
      'top right': 45,
      'bottom right': 135,
      'bottom left': 225,
      'top left': 315,
    }
    angle = dirMap[dir] ?? 135
  }

  // 提取颜色
  const colorRegex = /(#[a-fA-F0-9]{3,8}|rgba?\([^)]+\))\s*(\d+%)?/gi
  let match
  const stops: { color: string; offset: number | null }[] = []

  while ((match = colorRegex.exec(content)) !== null) {
    const color = match[1]
    const offset = match[2] ? parseInt(match[2]) / 100 : null
    stops.push({ color, offset })
  }

  if (stops.length > 0) {
    stops.forEach((stop, i) => {
      const off = stop.offset ?? i / Math.max(stops.length - 1, 1)
      colors.push({ offset: off, color: stop.color })
    })
  }

  if (colors.length === 0) {
    colors.push({ offset: 0, color: '#667eea' }, { offset: 1, color: '#764ba2' })
  }

  return { type, colors, angle }
}

function renderCanvas() {
  const canvas = canvasRef.value
  if (!canvas) return
  const ctx = canvas.getContext('2d')
  if (!ctx) return
  const W = 1200,
    H = 630
  ctx.clearRect(0, 0, W, H)

  // 绘制背景
  let gradient: CanvasGradient

  if (config.bgPresetId === -1) {
    // 自定义渐变
    if (config.gradientType === 'linear') {
      const a = (135 * Math.PI) / 180
      gradient = ctx.createLinearGradient(
        W / 2 - Math.cos(a) * W,
        H / 2 - Math.sin(a) * H,
        W / 2 + Math.cos(a) * W,
        H / 2 + Math.sin(a) * H,
      )
    } else {
      gradient = ctx.createRadialGradient(W / 2, H / 2, 0, W / 2, H / 2, Math.max(W, H) / 2)
    }
    gradient.addColorStop(0, config.customColor1)
    gradient.addColorStop(1, config.customColor2)
    ctx.fillStyle = gradient
    ctx.fillRect(0, 0, W, H)
  } else {
    const preset = currentBgPreset.value
    if (preset) {
      const parsed = parseGradient(preset.css, W, H)

      if (parsed.type === 'linear') {
        const a = (parsed.angle * Math.PI) / 180
        gradient = ctx.createLinearGradient(
          W / 2 - Math.cos(a) * W,
          H / 2 - Math.sin(a) * H,
          W / 2 + Math.cos(a) * W,
          H / 2 + Math.sin(a) * H,
        )
      } else {
        gradient = ctx.createRadialGradient(W / 2, H / 2, 0, W / 2, H / 2, Math.max(W, H) / 2)
      }

      parsed.colors.forEach((c) => gradient.addColorStop(c.offset, c.color))
      ctx.fillStyle = gradient
      ctx.fillRect(0, 0, W, H)
    }
  }

  if (config.titleLeft)
    draw3DText(
      ctx,
      config.titleLeft,
      loadedIcon.value ? 470 : 575,
      280,
      config.titleFontSize,
      config.titleFontWeight,
      'right',
    )
  if (config.titleRight)
    draw3DText(
      ctx,
      config.titleRight,
      loadedIcon.value ? 730 : 625,
      280,
      config.titleFontSize,
      config.titleFontWeight,
      'left',
    )

  const iconSize = 200,
    iconX = (W - iconSize) / 2,
    iconY = 175

  if (loadedIcon.value && !config.iconBgTransparent) {
    ctx.save()
    ctx.shadowColor = 'rgba(0,0,0,0.4)'
    ctx.shadowBlur = 30
    ctx.shadowOffsetY = 10
    ctx.fillStyle = config.iconBgColor
    roundRect(ctx, iconX, iconY, iconSize, iconSize, config.iconRadius)
    ctx.fill()
    ctx.restore()
  }

  if (loadedIcon.value) {
    // 图片铺满整个图标区域
    ctx.save()
    roundRect(ctx, iconX, iconY, iconSize, iconSize, config.iconRadius)
    ctx.clip()
    const img = loadedIcon.value
    const sc = Math.max(iconSize / img.width, iconSize / img.height)
    const sw = img.width * sc,
      sh = img.height * sc
    ctx.drawImage(
      img,
      0,
      0,
      img.width,
      img.height,
      iconX + (iconSize - sw) / 2,
      iconY + (iconSize - sh) / 2,
      sw,
      sh,
    )
    ctx.restore()
  }

  if (config.description) {
    ctx.font = `500 26px ${getFontFamily()}`
    ctx.textAlign = 'center'
    ctx.textBaseline = 'middle'
    ctx.fillStyle = 'rgba(255,255,255,0.85)'
    ctx.fillText(config.description, W / 2, 480)
  }
}

function downloadImage() {
  const canvas = canvasRef.value
  if (!canvas) return
  const link = document.createElement('a')
  link.download = `cover-${Date.now()}.png`
  link.href = canvas.toDataURL('image/png')
  link.click()
  Toast.success('图片已下载')
}

function handleConfirm() {
  const canvas = canvasRef.value
  if (!canvas || exportingPreview.value) return
  exportingPreview.value = true
  try {
    canvas.toBlob((image) => {
      exportingPreview.value = false
      if (image) emit('confirm', image)
      else Toast.error('无法导出封面预览')
    }, 'image/png')
  } catch {
    exportingPreview.value = false
    Toast.error('无法导出封面预览')
  }
}

watch(config, () => renderCanvas(), { deep: true })
watch(
  () => config.iconSvg,
  (svg) => {
    if (svg) {
      // 选择图标时清除附件
      config.customIconUrl = ''
      let s = svg.replace(/currentColor/gi, '#fff')
      if (!s.includes('width=')) s = s.replace('<svg', '<svg width="200" height="200"')
      const blob = new Blob([s], { type: 'image/svg+xml' }),
        url = URL.createObjectURL(blob)
      const img = new Image()
      img.onload = () => {
        loadedIcon.value = img
        URL.revokeObjectURL(url)
        renderCanvas()
      }
      img.onerror = () => URL.revokeObjectURL(url)
      img.src = url
    } else if (!config.customIconUrl) {
      loadedIcon.value = null
      renderCanvas()
    }
  },
)
watch(
  () => config.customIconUrl,
  (url) => {
    if (url) {
      // 选择附件时清除图标
      config.iconSvg = ''
      const img = new Image()
      img.crossOrigin = 'anonymous'
      img.onload = () => {
        loadedIcon.value = img
        renderCanvas()
      }
      img.onerror = () => {
        loadedIcon.value = null
        renderCanvas()
      }
      img.src = url
    } else if (!config.iconSvg) {
      loadedIcon.value = null
      renderCanvas()
    }
  },
)

onMounted(async () => {
  await nextTick()
  loadFont()
  renderCanvas()
})

defineExpose({ downloadImage, handleConfirm, exportingPreview })
</script>

<style scoped>
@layer halo-plugins.coverImage {
  .cover-designer {
    --cover-panel-width: 24rem;
  }

  .cover-designer-inspector {
    display: grid;
    min-width: 0;
    min-height: 0;
    grid-template-columns: 60px minmax(0, 1fr);
  }

  .cover-designer-fields h3 {
    margin: 0 0 0.125rem;
    font-size: 0.875rem;
    font-weight: 650;
  }

  .cover-designer-fields {
    display: grid;
    min-width: 0;
    gap: 0.875rem;
    padding: 1.125rem;
  }

  .cover-designer-fields :deep(.formkit-outer) {
    margin: 0;
    padding-block: 0;
  }

  .cover-designer-fields :deep(.formkit-wrapper) {
    gap: 0.375rem;
  }

  .cover-designer-fields :deep(.formkit-label) {
    color: var(--cover-ink);
    font-size: 0.8125rem;
  }

  .cover-designer-row {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 0.625rem;
  }

  .cover-value-label {
    display: flex;
    justify-content: space-between;
    gap: 0.5rem;
  }

  .cover-value-label output {
    color: var(--cover-muted);
  }

  .cover-designer-fields :is(.cover-designer-palette, .cover-designer-gradient) {
    min-width: 0;
    margin: 0;
    padding: 0;
    border: 0;
  }

  .cover-designer-fields legend {
    padding: 0 0 0.4rem;
    font-size: 0.8125rem;
    font-weight: 600;
  }

  .cover-preset-grid {
    display: grid;
    max-height: 13rem;
    grid-template-columns: repeat(4, minmax(0, 1fr));
    gap: 0.375rem;
    overflow-y: auto;
    padding: 0.25rem;
  }

  .cover-preset {
    display: grid;
    aspect-ratio: 4 / 3;
    place-items: center;
    border: 1px solid var(--cover-border);
    border-radius: var(--ui-radius-md);
  }

  .cover-preset:hover {
    border-color: var(--ui-color-border-strong);
  }

  .cover-preset[aria-pressed='true'] {
    outline: 2px solid var(--ui-color-ring);
    outline-offset: 1px;
  }

  .cover-preset span {
    display: grid;
    width: 1.125rem;
    height: 1.125rem;
    place-items: center;
    border-radius: 50%;
    background: var(--cover-surface);
    color: var(--cover-ink);
  }

  .cover-preset svg {
    width: 0.75rem;
    height: 0.75rem;
  }

  .cover-designer-fields .cover-designer-gradient {
    display: grid;
    gap: 0.625rem;
    padding: 0.625rem;
    border: 1px solid var(--cover-border);
    border-radius: var(--ui-radius-lg);
  }

  .cover-designer-gradient legend {
    padding: 0 0.375rem;
  }

  .cover-field input[type='color'] {
    width: 100%;
    min-height: 32px;
    padding: 0.125rem 0.25rem;
    border: 1px solid var(--ui-color-input);
    border-radius: var(--ui-radius-lg);
    background: var(--cover-surface);
  }

  .cover-icon-background {
    align-items: end;
  }

  .cover-icon-transparent {
    display: flex;
    min-height: 32px;
    align-items: center;
    gap: 0.375rem;
    color: var(--cover-muted);
    font-size: 0.75rem;
  }

  @media (max-width: 760px) {
    .cover-designer-inspector {
      grid-template-columns: minmax(0, 1fr);
    }

    .cover-designer :deep(.cover-stage-pane) {
      order: -1;
    }
  }
}
</style>
