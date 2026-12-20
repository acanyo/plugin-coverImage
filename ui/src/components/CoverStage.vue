<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'

defineProps<{ label: string; landmarkLabel?: string }>()

const stage = ref<HTMLElement>()
const usableHeight = ref(320)
let observer: ResizeObserver | undefined

onMounted(() => {
  if (!stage.value) return
  observer = new ResizeObserver(([entry]) => {
    if (entry && entry.contentRect.height > 0) usableHeight.value = entry.contentRect.height
  })
  observer.observe(stage.value)
})

onUnmounted(() => observer?.disconnect())
</script>

<template>
  <figure class="cover-stage-pane" :aria-label="landmarkLabel">
    <figcaption class="cover-stage-caption">
      <span>{{ label }}</span>
      <slot name="meta" />
    </figcaption>
    <div
      ref="stage"
      class="cover-stage"
      :style="{ '--cover-stage-fit-height': usableHeight + 'px' }"
    >
      <slot />
    </div>
  </figure>
</template>

<style scoped>
@layer halo-plugins.coverImage {
  .cover-stage-pane {
    display: grid;
    min-width: 0;
    min-height: 0;
    grid-template-rows: auto minmax(0, 1fr);
    margin: 0;
    background: var(--cover-canvas);
  }

  .cover-stage-caption {
    display: flex;
    min-height: 47px;
    flex-wrap: wrap;
    align-items: center;
    justify-content: space-between;
    gap: 4px 12px;
    padding: 8px 16px;
    border-bottom: 1px solid var(--cover-border);
    background: var(--cover-surface);
    color: var(--cover-muted);
    font-size: 0.75rem;
  }

  .cover-stage-caption > span:first-child {
    color: var(--cover-ink);
    font-weight: 600;
  }

  .cover-stage {
    display: grid;
    min-height: 0;
    min-width: 0;
    place-items: center;
    padding: clamp(16px, 3vw, 38px);
    overflow: hidden;
    background:
      radial-gradient(
          circle at 1px 1px,
          color-mix(in oklab, var(--ui-color-foreground-subtle) 28%, transparent) 0.85px,
          transparent 1px
        )
        0 0 / 18px 18px,
      var(--cover-canvas);
  }

  .cover-stage :slotted(img),
  .cover-stage :slotted(canvas) {
    display: block;
    min-width: 0;
    max-width: 100%;
    max-height: var(--cover-stage-fit-height);
    width: auto;
    height: auto;
    border-radius: var(--ui-radius-lg);
    outline: 1px solid var(--cover-border);
    background: var(--cover-surface);
    box-shadow: var(--ui-shadow-lg);
    object-fit: contain;
  }

  @media (max-width: 760px) {
    .cover-stage-caption {
      min-height: 40px;
      border-top: 1px solid var(--cover-border);
    }

    .cover-stage {
      min-height: 10rem;
    }

    .cover-stage :slotted(img),
    .cover-stage :slotted(canvas) {
      max-height: min(45dvh, 360px);
    }
  }
}
</style>
