<script setup lang="ts">
import { coverPreview } from '../../reader/coverPreview'
import type { SavedWork } from '../../api/account'
import BookSigil from '../shelf/BookSigil.vue'

defineProps<{
  items: SavedWork[]
  interactive: boolean
  emptyMessage: string
  gameShelf?: { kind: 'wishlist' | 'favorite'; total?: number; recentTitle?: string }
}>()
</script>

<template>
  <ul class="private-shelf reader-content" :class="{ 'private-shelf--games': gameShelf }">
    <li v-if="gameShelf?.total !== undefined" class="shelf-summary">
      <span class="shelf-count">{{ gameShelf.kind === 'favorite' ? '已收藏' : '待体验' }} <strong>{{ gameShelf.total }}</strong> 部</span>
      <span v-if="gameShelf.recentTitle" class="shelf-recent">最近更新 · {{ gameShelf.recentTitle }}</span>
    </li>
    <li v-if="!items.length && emptyMessage" class="shelf-empty">
      <BookSigil v-if="gameShelf" kind="swords" aria-hidden="true" />
      <p>{{ emptyMessage }}</p>
      <RouterLink v-if="gameShelf?.total === 0 && interactive" :to="{ name: 'book', params: { bookId: 'games' } }">浏览游戏目录 ›</RouterLink>
    </li>
    <li v-for="item in items" :key="item.workId" class="edition">
      <div class="edition-cover">
        <BookSigil v-if="gameShelf" kind="swords" aria-hidden="true" />
        <img v-if="item.coverUrl" :key="item.coverUrl" :src="coverPreview(item.coverUrl)" loading="lazy" decoding="async" :alt="item.coverAlt ?? ''"
          @error="($event.currentTarget as HTMLImageElement).hidden = true">
      </div>
      <div class="edition-title">
        <h4>{{ item.title }}</h4>
        <p v-if="item.workType === 'ANIME'">已看 {{ item.watchedEpisodes }}{{ item.episodeCount ? ' / ' + item.episodeCount : '' }} 集</p>
        <p v-else>{{ [item.favorite && '已收藏', item.wishlist && '愿望单'].filter(Boolean).join(' · ') }}</p>
      </div>
      <RouterLink v-if="interactive" :to="{ name: 'work-detail', params: { id: item.workId }, query: { from: 'personal' } }"
        :aria-label="'打开《' + item.title + '》'" class="edition-link" />
    </li>
  </ul>
</template>

<style scoped lang="scss">
.private-shelf {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  grid-template-rows: repeat(2, minmax(8rem, 1fr));
  gap: .9rem .55rem;
  padding: .7rem .7rem 1rem;
  list-style: none;
  background:
    linear-gradient(to bottom, transparent calc(50% - .42rem), #aa7947 50%, #452b1c calc(50% + .38rem), transparent calc(50% + .39rem)),
    linear-gradient(110deg, #1e110d88, #3623173b 55%, #23160fd9),
    var(--walnut-grain) center / 34rem;
  border: .26rem solid #6f4e32;
  border-bottom-width: .45rem;
  box-shadow: inset 0 0 1rem #120a05b0, 0 .2rem .35rem #51311166;
}
.shelf-empty {
  grid-column: 1 / -1;
  align-self: center;
  text-align: center;
  color: #f4dfb2;
  p { margin: 0; }
}
.edition {
  position: relative;
  align-self: end;
  justify-self: center;
  width: min(100%, 13.5rem);
  max-height: 100%;
  aspect-ratio: 4/5;
  background: #313b2e;
  border: 1px solid #bc9666;
  border-radius: .2rem .35rem .35rem .2rem;
  overflow: hidden;
  box-shadow: .18rem .14rem .48rem #120904e0;
  img { position: absolute; inset: 0; width: 100%; height: 100%; object-fit: cover; object-position: center 35%; }
  img[hidden] { display: none; }
}
.edition-title {
  position: absolute;
  inset: auto 0 0;
  background: linear-gradient(transparent,#251b16f5 42%);
  padding: 1.2rem .6rem .55rem;
  color: #f4dfb2;
  h4 { font-size: clamp(.9rem,1.7vw,1.55rem); color: inherit !important; }
  p { margin: .24rem 0 0; font-size: .86em; }
}
.edition-link { position: absolute; inset: 0; }
.edition-link:focus-visible { outline: 3px solid #edc88d; outline-offset: -3px; }
@media (max-width: 58rem) {
  .private-shelf { grid-template-rows: none; grid-auto-rows: auto; align-content: start; padding: .4rem; background: linear-gradient(#2012095c,#110b06ad), var(--walnut-grain) center / 20rem; }
  .edition { align-self: start; }
  .edition-title { padding-inline: .3rem; }
}

.private-shelf--games {
  grid-template: none / minmax(0, 1fr);
  align-content: start;
  gap: var(--book-card-gap);
  padding: .06rem .12rem .3rem;
  border: 0;
  background: none;
  box-shadow: none;

  .edition {
    display: grid;
    grid-template-columns: clamp(3.45rem, 7vw, 5.3rem) minmax(0, 1fr);
    align-items: center;
    gap: var(--book-card-gap);
    width: 100%;
    max-height: none;
    aspect-ratio: auto;
    padding: .38rem .65rem .38rem .38rem;
    border: var(--book-card-border);
    border-radius: var(--book-card-radius);
    background: var(--paper-card);
    box-shadow: var(--book-card-shadow);
    transition: background-color 150ms ease, border-color 150ms ease;

    &:has(a:is(:hover, :focus-visible)) { background: var(--book-card-hover); border-color: var(--brass-frame); }
  }

  .edition-cover {
    position: relative;
    display: grid;
    place-items: center;
    aspect-ratio: 4 / 5;
    overflow: hidden;
    border-radius: .2rem;
    background: #353a2f;
    color: var(--foil);
  }

  .edition-title {
    position: static;
    min-width: 0;
    padding: 0;
    background: none;
    color: var(--paper-ink);

    p { font-size: .81em; color: var(--paper-muted); }
  }

  .edition-title h4 {
    display: -webkit-box;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
    overflow: hidden;
    font-size: clamp(.96rem, 1.35vw, 1.32rem);
  }

  .edition-link:focus-visible { outline-color: var(--pine); }

  .shelf-empty {
    display: grid;
    justify-items: center;
    gap: .5rem;
    padding: clamp(1.2rem, 3vw, 2.1rem) var(--book-card-pad);
    border: 1px dashed var(--paper-line);
    border-radius: var(--book-card-radius);
    background: var(--paper-card);
    color: var(--paper-muted);

    :deep(.sigil) { color: var(--pine); width: 1.65rem; height: 1.65rem; }
    a { color: var(--pine); min-height: 2rem; text-underline-offset: .2em; }
  }
}

.shelf-summary {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: .12rem .75rem;
  padding-bottom: .42rem;
  border-bottom: 1px solid var(--paper-line);
  color: var(--paper-muted);
  font-size: .86em;
}
.shelf-count { color: var(--pine); font-variant-numeric: tabular-nums; }
.shelf-count strong { font-size: 1.14em; }
.shelf-recent { min-width: 0; overflow-wrap: anywhere; }

@media (prefers-reduced-motion: reduce) { .private-shelf--games .edition { transition: none; } }
</style>
