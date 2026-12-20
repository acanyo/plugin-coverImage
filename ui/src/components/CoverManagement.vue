<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { VAlert, VButton, VLoading } from '@halo-dev/components'
import IconImages from '~icons/lucide/images'
import IconImageOff from '~icons/lucide/image-off'
import IconImagePlus from '~icons/lucide/image-plus'
import IconRefresh from '~icons/lucide/refresh-cw'
import IconChevronLeft from '~icons/lucide/chevron-left'
import IconChevronRight from '~icons/lucide/chevron-right'
import IconCheck from '~icons/lucide/check'
import IconMinus from '~icons/lucide/minus'
import IconClock from '~icons/lucide/clock'
import IconCircleAlert from '~icons/lucide/circle-alert'
import { coverError, fillMissingCover, listMissingCovers, type MissingPost } from '../api/cover'

type FillStatus = 'queued' | 'running' | 'success' | 'skipped' | 'failed'
type Job = MissingPost & { status: FillStatus; message?: string }

const items = ref<MissingPost[]>([])
const selected = ref<string[]>([])
const jobs = ref<Job[]>([])
const category = ref<string>()
const page = ref(1)
const hasNext = ref(false)
const loading = ref(false)
const loadError = ref('')
const running = ref(false)
let requestNumber = 0

const statusLabels: Record<FillStatus, string> = {
  queued: '等待处理',
  running: '正在处理',
  success: '已补齐',
  skipped: '已跳过',
  failed: '失败',
}
const statusIcons = {
  queued: IconClock,
  running: IconClock,
  success: IconCheck,
  skipped: IconMinus,
  failed: IconCircleAlert,
}
const selectedAll = computed(
  () => items.value.length > 0 && selected.value.length === items.value.length,
)
const done = computed(
  () => jobs.value.filter((job) => job.status !== 'queued' && job.status !== 'running').length,
)
const failed = computed(() => jobs.value.filter((job) => job.status === 'failed').length)

async function loadPage(number: number) {
  const request = ++requestNumber
  page.value = number
  loading.value = true
  loadError.value = ''
  selected.value = []
  try {
    const data = await listMissingCovers(category.value || '', number)
    if (request !== requestNumber) return
    items.value = data.items
    hasNext.value = data.hasNext
  } catch (error) {
    const message = await coverError(error, '无法获取待补封面的文章')
    if (request === requestNumber) loadError.value = message
  } finally {
    if (request === requestNumber) loading.value = false
  }
}

function selectPage(event: Event) {
  selected.value = (event.target as HTMLInputElement).checked
    ? items.value.map((item) => item.name)
    : []
}

function startBatch() {
  if (running.value || !selected.value.length) return
  jobs.value = items.value
    .filter((item) => selected.value.includes(item.name))
    .map((item) => ({ ...item, status: 'queued' }))
  void fill(jobs.value)
}

async function fill(queue: Job[]) {
  if (running.value || !queue.length) return
  running.value = true
  for (const job of queue) {
    job.status = 'queued'
    job.message = undefined
  }
  try {
    for (const job of queue) {
      job.status = 'running'
      try {
        const result = await fillMissingCover(job.name)
        job.status = result.status === 'success' ? 'success' : 'skipped'
        job.message = result.message
      } catch (error) {
        job.status = 'failed'
        job.message = await coverError(error, '补齐封面失败')
      }
    }
    await loadPage(1)
  } finally {
    running.value = false
  }
}

watch(category, () => void loadPage(1))
onMounted(() => void loadPage(1))
</script>

<template>
  <div class="cover-ui cover-management">
    <header class="cover-management-header">
      <span class="cover-glyph"><IconImages aria-hidden="true" /></span>
      <h1>封面管理</h1>
    </header>
    <div class="cover-management-main">
      <header class="cover-management-heading">
        <div>
          <h2 id="missing-cover-heading">待补封面的文章</h2>
          <p>选择文章，按分类封面规则批量补齐。</p>
        </div>
        <VButton
          class="cover-primary"
          color="primary"
          :disabled="!selected.length || loading || running"
          :loading="running"
          @click="startBatch"
        >
          <template #icon><IconImagePlus aria-hidden="true" /></template>
          {{ selected.length ? '补齐 ' + selected.length + ' 篇' : '补齐选中' }}
        </VButton>
      </header>
      <div class="cover-management-layout" :class="{ 'has-progress': jobs.length }">
        <section class="cover-management-card" aria-labelledby="missing-cover-heading">
          <div class="cover-management-filters">
            <FormKit
              v-model="category"
              type="categorySelect"
              label="按分类筛选"
              name="missing-cover-category"
              :disabled="running"
            />
            <VButton class="cover-secondary" :disabled="loading || running" @click="loadPage(page)">
              <template #icon><IconRefresh aria-hidden="true" /></template>
              刷新
            </VButton>
          </div>

          <div v-if="loading" class="cover-management-empty" role="status">
            <VLoading />
            <p>正在读取文章</p>
          </div>
          <div v-else-if="loadError" class="cover-management-load-error">
            <VAlert color="danger" :title="loadError" :closable="false" />
          </div>
          <div v-else-if="!items.length" class="cover-management-empty">
            <span class="cover-glyph"><IconCheck aria-hidden="true" /></span>
            <strong>没有待补封面的文章</strong>
            <p v-if="category">可以切换分类，查看其他文章。</p>
          </div>
          <template v-else>
            <div class="cover-management-list-heading">
              <label>
                <input
                  type="checkbox"
                  :checked="selectedAll"
                  :indeterminate="selected.length > 0 && !selectedAll"
                  :disabled="running"
                  @change="selectPage"
                />
                选择本页文章
              </label>
              <span v-if="selected.length" class="cover-selection-count" aria-live="polite">
                已选 {{ selected.length }} / {{ items.length }}
              </span>
              <span v-else class="cover-selection-count">本页 {{ items.length }} 篇</span>
            </div>
            <ul class="cover-management-list">
              <li
                v-for="item in items"
                :key="item.name"
                class="cover-article-row"
                :data-selected="selected.includes(item.name)"
              >
                <label class="cover-article-checkbox">
                  <input
                    v-model="selected"
                    type="checkbox"
                    :value="item.name"
                    :aria-label="'选择 ' + (item.title || item.name)"
                    :disabled="running"
                  />
                </label>
                <RouterLink
                  class="cover-article-link"
                  :to="{ name: 'PostEditor', query: { name: item.name } }"
                >
                  <span class="cover-article-thumb"><IconImageOff aria-hidden="true" /></span>
                  <span>{{ item.title || item.name }}</span>
                  <IconChevronRight class="cover-article-arrow" aria-hidden="true" />
                </RouterLink>
              </li>
            </ul>
          </template>
          <nav v-if="page > 1 || hasNext" class="cover-management-pagination" aria-label="文章分页">
            <span>第 {{ page }} 页</span>
            <VButton
              class="cover-secondary"
              size="sm"
              :disabled="page === 1 || loading || running"
              @click="loadPage(page - 1)"
            >
              <template #icon><IconChevronLeft aria-hidden="true" /></template>
              上一页
            </VButton>
            <VButton
              class="cover-secondary"
              size="sm"
              :disabled="!hasNext || loading || running"
              @click="loadPage(page + 1)"
            >
              <template #icon><IconChevronRight aria-hidden="true" /></template>
              下一页
            </VButton>
          </nav>
        </section>

        <section
          v-if="jobs.length"
          class="cover-management-card cover-management-progress"
          aria-labelledby="cover-progress-heading"
        >
          <header class="cover-management-progress-heading">
            <div>
              <h2 id="cover-progress-heading">补齐进度</h2>
              <p aria-live="polite">
                {{ done }} / {{ jobs.length }} 篇已处理<span v-if="failed"
                  >，{{ failed }} 篇失败</span
                >
              </p>
            </div>
            <VButton
              v-if="failed"
              class="cover-secondary"
              size="sm"
              :disabled="running"
              @click="fill(jobs.filter((job) => job.status === 'failed'))"
            >
              重试失败项
            </VButton>
          </header>
          <div class="cover-progress-track">
            <progress :value="done" :max="jobs.length" aria-label="封面补齐进度" />
          </div>
          <ul class="cover-management-list">
            <li v-for="job in jobs" :key="job.name" class="cover-management-result">
              <div>
                <strong>{{ job.title || job.name }}</strong>
                <p v-if="job.message">{{ job.message }}</p>
              </div>
              <span class="cover-management-status" :data-status="job.status">
                <component :is="statusIcons[job.status]" aria-hidden="true" />
                {{ statusLabels[job.status] }}
              </span>
            </li>
          </ul>
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped>
@layer halo-plugins.coverImage {
  .cover-management {
    container: cover-management / inline-size;
    min-width: 0;
    min-height: calc(100dvh - 3.5rem);
    background: var(--cover-surface);
  }

  .cover-management-header {
    display: flex;
    min-height: 74px;
    align-items: center;
    gap: 0.75rem;
    padding: 0 2rem;
    border-bottom: 1px solid var(--cover-border);
  }

  .cover-management-header h1 {
    margin: 0;
    font-size: 1.25rem;
    font-weight: 650;
  }

  .cover-management-main {
    max-width: 1512px;
    margin: 0 auto;
    padding: 1.75rem 2rem;
  }

  .cover-management-layout {
    display: grid;
    align-items: start;
    gap: 1.25rem;
  }

  .cover-management-layout.has-progress {
    grid-template-columns: minmax(0, 1.55fr) minmax(18rem, 1fr);
  }

  .cover-management-card {
    min-width: 0;
    overflow: hidden;
    border: 1px solid var(--cover-border);
    border-radius: var(--cover-radius);
    background: var(--cover-surface);
  }

  .cover-management-heading {
    display: flex;
    min-width: 0;
    flex-wrap: wrap;
    align-items: center;
    gap: 0.875rem;
    margin-bottom: 1.125rem;
  }

  .cover-management-heading > div,
  .cover-management-progress-heading > div {
    min-width: 0;
    flex: 1;
  }

  .cover-management-heading h2 {
    margin: 0;
    font-size: 1.375rem;
    font-weight: 650;
    line-height: 1.4;
  }

  .cover-management-progress-heading {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 0.5rem;
    padding: 1rem 1.125rem;
  }

  .cover-management-progress-heading h2 {
    margin: 0;
    font-size: 0.9375rem;
    font-weight: 650;
  }

  .cover-management-heading p,
  .cover-management-progress-heading p,
  .cover-management-result p,
  .cover-management-empty p {
    margin: 0.2rem 0 0;
    color: var(--cover-muted);
    font-size: 0.8125rem;
  }

  .cover-management-filters {
    display: flex;
    align-items: end;
    gap: 0.625rem;
    padding: 0.875rem 1.25rem;
  }

  .cover-management-filters :deep(.formkit-outer) {
    width: min(100%, 15rem);
    min-width: 0;
    margin: 0;
    padding-block: 0;
  }

  .cover-management-filters :deep(.formkit-wrapper) {
    gap: 0.375rem;
  }

  .cover-management-filters :deep(.formkit-inner) {
    border-color: var(--cover-border);
    border-radius: var(--ui-radius-lg);
  }

  .cover-management-filters :deep(.formkit-label) {
    color: var(--cover-muted);
    font-size: 0.75rem;
  }

  .cover-management-list-heading {
    display: flex;
    min-height: 2.5rem;
    flex-wrap: wrap;
    align-items: center;
    justify-content: space-between;
    gap: 0.375rem 0.75rem;
    padding: 0.375rem 1.25rem;
    border-block: 1px solid var(--cover-border);
    background: var(--cover-canvas);
    color: var(--cover-muted);
    font-size: 0.75rem;
  }

  .cover-management-list-heading label {
    display: flex;
    align-items: center;
    gap: 0.75rem;
    cursor: pointer;
  }

  .cover-management :is(.cover-management-list-heading, .cover-article-row) input {
    width: 0.9375rem;
    height: 0.9375rem;
    flex: none;
    border-color: var(--ui-color-input);
  }

  .cover-selection-count {
    font-variant-numeric: tabular-nums;
  }

  .cover-management-list {
    margin: 0;
    padding: 0;
    list-style: none;
  }

  .cover-management-list > li + li {
    border-top: 1px solid var(--cover-border);
  }

  .cover-article-row {
    display: flex;
    min-height: 3.75rem;
    align-items: stretch;
    padding-inline: 0.625rem;
  }

  .cover-article-row:hover {
    background: var(--ui-color-surface-hover);
  }

  .cover-article-row[data-selected='true'] {
    background: var(--ui-color-surface-selected);
  }

  .cover-article-checkbox {
    display: grid;
    width: 2.1875rem;
    flex: none;
    place-items: center;
    cursor: pointer;
  }

  .cover-article-link {
    display: flex;
    min-width: 0;
    flex: 1;
    align-items: center;
    gap: 0.75rem;
    padding: 0.5rem 0.625rem 0.5rem 0.1875rem;
    color: var(--cover-ink);
    font-size: 0.875rem;
    overflow-wrap: anywhere;
  }

  .cover-article-link:hover {
    text-decoration: underline;
  }

  .cover-article-thumb {
    display: grid;
    width: 2.75rem;
    flex: none;
    aspect-ratio: 4 / 3;
    place-items: center;
    border: 1px solid var(--cover-border);
    border-radius: var(--ui-radius-sm);
    background: var(--cover-canvas);
    color: var(--cover-muted);
  }

  .cover-article-thumb svg,
  .cover-article-arrow {
    width: 15px;
    height: 15px;
    flex: none;
  }

  .cover-article-arrow {
    margin-left: auto;
    color: var(--cover-muted);
  }

  .cover-management-empty {
    display: grid;
    min-height: 13rem;
    align-content: center;
    justify-items: center;
    gap: 0.375rem;
    padding: 1rem;
    border-top: 1px solid var(--cover-border);
    text-align: center;
  }

  .cover-management-empty .cover-glyph {
    margin-bottom: 0.25rem;
  }

  .cover-management-load-error {
    padding: 0 1.25rem 1.25rem;
  }

  .cover-management-pagination {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    justify-content: flex-end;
    gap: 0.5rem;
    padding: 0.75rem 1.25rem;
    border-top: 1px solid var(--cover-border);
    color: var(--cover-muted);
    font-size: 0.8125rem;
  }

  .cover-progress-track {
    padding: 0 1.25rem 1rem;
    border-bottom: 1px solid var(--cover-border);
  }

  .cover-progress-track progress {
    display: block;
    width: 100%;
    height: 0.5rem;
    overflow: hidden;
    appearance: none;
    border: 0;
    border-radius: 999px;
    background: var(--cover-subtle);
    accent-color: var(--ui-color-primary);
  }

  .cover-progress-track progress::-webkit-progress-bar {
    border-radius: 999px;
    background: var(--cover-subtle);
  }

  .cover-progress-track progress::-webkit-progress-value {
    border-radius: 999px;
    background: var(--ui-color-primary);
  }

  .cover-progress-track progress::-moz-progress-bar {
    border-radius: 999px;
    background: var(--ui-color-primary);
  }

  .cover-management-result {
    display: flex;
    align-items: start;
    justify-content: space-between;
    gap: 0.75rem;
    padding: 0.75rem 1.25rem;
    font-size: 0.8125rem;
    overflow-wrap: anywhere;
  }

  .cover-management-result strong {
    font-weight: 550;
  }

  .cover-management-status {
    display: inline-flex;
    flex: none;
    align-items: center;
    gap: 0.25rem;
    padding: 0.2rem 0.45rem;
    border-radius: var(--ui-radius-sm);
    background: var(--cover-canvas);
    color: var(--cover-muted);
    font-size: 0.75rem;
    white-space: nowrap;
  }

  .cover-management-status svg {
    width: 13px;
    height: 13px;
  }

  .cover-management-status:is([data-status='success'], [data-status='running']) {
    background: var(--cover-tint);
    color: var(--cover-accent);
  }

  .cover-management-status[data-status='failed'] {
    background: var(--cover-danger-bg);
    color: var(--cover-danger);
  }

  @container cover-management (max-width: 780px) {
    .cover-management-layout.has-progress {
      grid-template-columns: minmax(0, 1fr);
    }
  }

  @container cover-management (max-width: 550px) {
    .cover-management-main,
    .cover-management-header,
    .cover-management-progress-heading,
    .cover-management-filters,
    .cover-management-list-heading,
    .cover-management-load-error,
    .cover-management-pagination,
    .cover-progress-track,
    .cover-management-result {
      padding-inline: 0.875rem;
    }

    .cover-management-heading h2 {
      font-size: 1.125rem;
    }

    .cover-management-header {
      min-height: 56px;
    }

    .cover-management-filters :deep(.formkit-outer) {
      flex: 1;
    }

    .cover-article-row {
      padding-inline: 0.25rem;
    }
  }
}
</style>
