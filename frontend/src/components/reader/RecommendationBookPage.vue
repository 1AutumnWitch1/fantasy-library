<script setup lang="ts">
import type { RecommendationPage } from '../../reader/bookTypes'
import type { RecommendationMode } from '../../api/recommendations'
import PostPreview from '../community/PostPreview.vue'
import RecommendationWorkCard from './RecommendationWorkCard.vue'

defineProps<{ page: RecommendationPage; interactive: boolean }>()
const headings: Record<RecommendationMode, string> = {
  PERSONALIZED: '根据你的追番和收藏推荐', POPULAR: '全馆综合热度推荐', EDITORIAL: '馆员精选', EMPTY: '',
}
</script>

<template>
  <div class="reader-content recommendation-page">
    <p v-if="page.status === 'loading'" class="reco-state">正在调阅荐读目录…</p>
    <p v-else-if="page.status === 'error'" class="reco-state">推荐书暂时无法调阅。</p>
    <template v-else-if="page.section === 'picks'">
      <div v-if="page.mode !== 'EMPTY' || page.guest" class="picks-intro">
        <p v-if="page.mode !== 'EMPTY'">{{ headings[page.mode] }}</p>
        <RouterLink v-if="page.guest && interactive"
          :to="{ name: 'account', query: { next: '/books/recommendations' } }">登录查看个性推荐 ›</RouterLink>
      </div>
      <ul v-if="page.items.length" class="reco-grid">
        <li v-for="pick in page.items" :key="pick.entry.work.id">
          <RecommendationWorkCard :entry="pick.entry" :reason="pick.reason" :interactive="interactive" />
        </li>
      </ul>
      <p v-else class="reco-state">这个分类下暂时没有推荐作品。</p>
    </template>
    <template v-else-if="page.section === 'popular'">
      <p v-if="page.items.length" class="rank-intro">按综合热度排序</p>
      <ol v-if="page.items.length" class="reco-ranks">
        <li v-for="(item, index) in page.items" :key="item.entry.work.id">
          <RecommendationWorkCard :entry="item.entry" :heat="item.heat" :rank="index + 1" :interactive="interactive" />
        </li>
      </ol>
      <p v-else class="reco-state">这个分类下还没有作品互动，榜单暂时为空。</p>
    </template>
    <template v-else-if="page.section === 'newest'">
      <ul v-if="page.items.length" class="reco-grid">
        <li v-for="entry in page.items" :key="entry.work.id">
          <RecommendationWorkCard :entry="entry" :interactive="interactive" newest />
        </li>
      </ul>
      <p v-else class="reco-state">这个分类下还没有收录作品。</p>
    </template>
    <template v-else>
      <ul v-if="page.items.length" class="reco-discussions">
        <li v-for="post in page.items" :key="post.id">
          <PostPreview :post="post" :interactive="interactive" from-recommendations />
        </li>
      </ul>
      <p v-else class="reco-state">近 14 天没有活跃讨论。</p>
    </template>
  </div>
</template>

<style scoped lang="scss">
.recommendation-page {
  align-content: start;
  padding: .05rem .14rem .25rem .06rem;
}

.picks-intro {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: .2rem .65rem;
  margin: 0 0 .6rem;
  color: var(--paper-muted);
  font-size: .86em;

  p { margin: 0; }
  a { color: var(--pine); text-underline-offset: .18em; }
}

.reco-grid, .reco-ranks, .reco-discussions { margin: 0; padding: 0; list-style: none; }
.reco-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: var(--book-card-gap); }
.reco-ranks { display: grid; gap: .3rem; }
.reco-discussions { display: grid; gap: var(--book-card-gap); }
.rank-intro { margin: 0 0 .55rem; color: var(--paper-muted); font-size: .86em; }
.reco-state {
  margin: 0;
  padding: clamp(1rem, 2.4vw, 2rem) var(--book-card-pad);
  border: 1px dashed var(--paper-line);
  border-radius: var(--book-card-radius);
  background: var(--paper-card);
  color: var(--paper-muted);
  text-align: center;
}

@media (max-width: 23rem) {
  .reco-grid { grid-template-columns: minmax(0, 1fr); }
  .reco-discussions :deep(.preview-labels) { flex-wrap: wrap; }
  .reco-discussions :deep(.preview-excerpt img) { display: none; }
}
</style>
