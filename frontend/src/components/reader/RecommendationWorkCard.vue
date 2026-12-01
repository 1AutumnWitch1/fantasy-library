<script setup lang="ts">
import { computed } from 'vue'
import { coverPreview } from '../../reader/coverPreview'
import type { RecommendationWork, WorkHeat } from '../../api/recommendations'
import BookSigil from '../shelf/BookSigil.vue'

const props = defineProps<{ entry: RecommendationWork; interactive: boolean; reason?: string; heat?: WorkHeat; rank?: number; newest?: boolean }>()
const anime = computed(() => props.entry.work.type === 'ANIME')
const intake = computed(() => props.entry.addedAt
  ? new Date(props.entry.addedAt).toLocaleDateString('zh-CN')
  : null)
const countFormat = new Intl.NumberFormat('zh-CN')
const stats = computed(() => {
  const heat = props.heat
  if (!heat) return []
  const metrics: [string, number | undefined][] = anime.value
    ? [['播放', heat.playCount], ['评论', heat.commentCount], ['追番', heat.favoriteCount]]
    : [['下载', heat.downloadCount], ['收藏', heat.favoriteCount], ['愿望单', heat.wishlistCount]]
  return metrics.flatMap(([label, count]) => count === undefined ? [] : [{ label, count: countFormat.format(count) }])
})
</script>

<template>
  <article class="reco-card" :class="{ 'reco-card--rank': heat, 'reco-card--first': rank === 1 }">
    <span v-if="rank" class="rank-marker" :aria-label="`第 ${rank} 名`">{{ rank }}</span>
    <div class="reco-cover">
      <BookSigil :kind="anime ? 'moon' : 'swords'" aria-hidden="true" />
      <img v-if="entry.work.cover" :key="entry.work.cover.url" :src="coverPreview(entry.work.cover.url)"
        loading="lazy" decoding="async" :alt="entry.work.cover.altText"
        @error="($event.currentTarget as HTMLImageElement).hidden = true">
    </div>
    <div class="reco-caption">
      <div class="reco-detail-line">
        <p class="reco-category">{{ anime ? '追番' : '游戏' }} · {{ entry.work.category.name }}</p>
        <p v-if="heat" class="reco-heat"><strong>{{ countFormat.format(heat.score) }}</strong> 热度</p>
      </div>
      <h4>
        <RouterLink v-if="interactive" :to="{ name: 'work-detail', params: { id: entry.work.id }, query: { from: 'recommendations' } }">
          {{ entry.work.title }}
        </RouterLink>
        <span v-else>{{ entry.work.title }}</span>
      </h4>
      <p v-if="reason" class="reco-reason">{{ reason }}</p>
      <template v-if="heat">
        <ul v-if="stats.length" class="reco-meta reco-metrics" aria-label="热度依据">
          <li v-for="metric in stats" :key="metric.label">{{ metric.label }} {{ metric.count }}</li>
        </ul>
      </template>
      <template v-if="newest">
        <p v-if="intake" class="reco-meta">收录于 {{ intake }}</p>
        <p v-else-if="entry.work.releaseDate" class="reco-meta">首发于 {{ entry.work.releaseDate }}</p>
        <p v-if="entry.tags.length" class="reco-meta">{{ entry.tags.slice(0, 3).map(tag => tag.name).join(' · ') }}</p>
      </template>
    </div>
  </article>
</template>

<style scoped lang="scss">
.reco-card {
  position: relative;
  display: grid;
  grid-template-rows: auto 1fr;
  height: 100%;
  min-width: 0;
  overflow: hidden;
  border: var(--book-card-border);
  border-radius: var(--book-card-radius);
  background: var(--paper-card);
  box-shadow: var(--book-card-shadow);
  transition: background-color 150ms ease, border-color 150ms ease;

  &:has(a:is(:hover, :focus-visible)) { background: var(--book-card-hover); border-color: var(--brass-frame); }
}

.reco-cover {
  position: relative;
  display: grid;
  place-items: center;
  aspect-ratio: 8 / 5;
  overflow: hidden;
  border-bottom: 1px solid var(--paper-line);
  background: radial-gradient(ellipse at 50% 42%, #506454, #252c24);
  color: var(--foil);

  :deep(.sigil) { width: 2em; height: 2em; }
  img { position: absolute; inset: 0; width: 100%; height: 100%; object-fit: cover; object-position: 50% 36%; }
  img[hidden] { display: none; }
}

.reco-card .reco-caption {
  display: grid;
  align-content: start;
  gap: .18rem;
  min-width: 0;
  padding: var(--book-card-pad);
  overflow-wrap: anywhere;

  h4 {
    display: -webkit-box;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
    overflow: hidden;
    font-size: clamp(.95rem, 1.44vw, 1.38rem);
    margin: 0;
  }
  p { margin: 0; }
  a { color: var(--pine); text-decoration: none; }
  a::after { content: ''; position: absolute; inset: 0; }
  a:hover { text-decoration: underline; text-underline-offset: .17em; }
  a:focus-visible { outline: none; }
  a:focus-visible::after { outline: 2px solid var(--pine); outline-offset: -2px; }
}

.reco-detail-line { display: flex; flex-wrap: wrap; align-items: baseline; justify-content: space-between; gap: .05rem .5rem; }
.reco-category, .reco-meta { font-size: .77em; color: var(--paper-muted); }
.reco-category { font-weight: 600; }
.reco-reason {
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 3;
  overflow: hidden;
  font-size: .87em;
  color: var(--paper-body);
}
.reco-heat { color: #6b422a; font-size: .83em; font-variant-numeric: tabular-nums; }
.reco-metrics { display: flex; flex-wrap: wrap; gap: .12rem .65rem; list-style: none; padding: 0; margin: 0; }
.reco-metrics li { white-space: nowrap; }

.rank-marker {
  display: grid;
  place-items: center;
  width: 100%;
  aspect-ratio: 1;
  color: #775233;
  font: 700 clamp(.84rem, 1.5vw, 1.18rem) / 1 Georgia, serif;
  border: 1px solid transparent;
  border-radius: 50%;
  font-variant-numeric: tabular-nums;
}

.reco-card--rank {
  grid-template: auto / clamp(1.35rem, 3.35vw, 2rem) clamp(3.15rem, 18%, 5rem) minmax(0, 1fr);
  align-items: start;
  gap: clamp(.35rem, .92vw, .68rem);
  padding: .42rem .38rem;
  border-width: 0 0 1px;
  border-radius: 0;
  background: transparent;
  box-shadow: none;

  .rank-marker { margin-top: .15rem; }
  .reco-cover { aspect-ratio: 5 / 4; border: 1px solid var(--paper-line); border-radius: .2rem; }
  .reco-caption { gap: .11rem; padding: 0; }
  .reco-caption h4 { font-size: clamp(.94rem, 1.24vw, 1.16rem); }
}

.reco-card--first {
  border-width: 1px;
  border-radius: var(--book-card-radius);
  background: #f5e1ab92;

  .rank-marker {
    color: #473017;
    border-color: #a77b3c;
    background: radial-gradient(ellipse at 30% 20%, #ffe4a1, #d6a95e);
    box-shadow: inset 0 0 0 2px #f5d38b9c;
  }
}

@media (width > 58rem) and (height <= 52rem) {
  .reco-card:not(.reco-card--rank) {
    .reco-cover { aspect-ratio: 12 / 5; }
    .reco-caption { padding: .48rem .58rem; }
    .reco-caption h4 { font-size: clamp(.9rem, 1.3vw, 1.16rem); }
    .reco-reason { -webkit-line-clamp: 2; }
  }
}

@media (prefers-reduced-motion: reduce) { .reco-card { transition: none; } }
</style>
