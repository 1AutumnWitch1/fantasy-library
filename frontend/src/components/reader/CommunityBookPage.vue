<script setup lang="ts">
import { useRoute } from 'vue-router'
import { communityLink, topics, type Topic } from '../../api/community'
import type { CommunityPage } from '../../reader/bookTypes'
import { inboxUnread } from '../../reader/useInboxBadge'
import PostPreview from '../community/PostPreview.vue'
import { useAccountStore } from '../../stores/account'

defineProps<{ page: CommunityPage; interactive: boolean }>()
const account = useAccountStore()
const route = useRoute()
const filters = Object.entries(topics) as [Topic, string][]
</script>

<template>
  <div v-if="page.number % 2 === 1" class="notice-board reader-content">
    <div v-if="interactive || page.workId" class="notice">
      <RouterLink v-if="interactive && page.workId" class="related-work" :to="{ name: 'work-detail', params: { id: page.workId } }">
        查看相关作品 ›
      </RouterLink>
      <div v-if="interactive" class="notice-actions">
        <RouterLink class="write-manuscript" :to="account.profile ? { name: 'community-new', query: { workId: page.workId, topic: page.topic } }
          : { name: 'account', query: { next: route.fullPath } }">
          {{ account.profile ? '撰写手稿' : '登录后发帖' }}
        </RouterLink>
        <RouterLink v-if="account.profile" class="notice-inbox"
          :to="{ name: 'book', params: { bookId: 'personal' }, query: { chapter: 'inbox' } }">
          收到的消息
          <span v-if="inboxUnread" class="notice-badge" :aria-label="inboxUnread + ' 条未读'">
            {{ inboxUnread > 99 ? '99+' : inboxUnread }}
          </span>
        </RouterLink>
      </div>
    </div>
    <nav v-if="interactive" class="notice-topics" aria-label="话题分类">
      <RouterLink :to="communityLink(page.workId)" :aria-current-value="!page.topic ? 'page' : 'false'">全部话题</RouterLink>
      <RouterLink v-for="[topic, label] in filters" :key="topic" :to="communityLink(page.workId, topic)"
        :aria-current-value="page.topic === topic ? 'page' : 'false'">{{ label }}</RouterLink>
    </nav>
    <RouterLink v-if="interactive && page.workId" :to="communityLink()">浏览全部讨论 ›</RouterLink>
    <section class="popular-shelf" aria-label="热门手稿">
      <h4 class="popular-title">热门手稿</h4>
      <ol v-if="page.items.length" class="popular-posts">
        <li v-for="post in page.items" :key="post.id">
          <PostPreview :post="post" :interactive="interactive" :work-id="page.workId" :filter="page.topic" compact />
        </li>
      </ol>
      <p v-else class="archive-empty">{{ page.message }}</p>
    </section>
  </div>
  <div v-else class="archive-page reader-content">
    <div class="archive-summary">
      <span class="archive-category">{{ page.topic ? topics[page.topic] : '全部话题' }}</span>
      <span v-if="page.total !== undefined">{{ page.total }} 篇手稿</span>
    </div>
    <ol v-if="page.items.length" class="post-index">
      <li v-for="post in page.items" :key="post.id">
        <PostPreview :post="post" :interactive="interactive" :work-id="page.workId" :filter="page.topic" />
      </li>
    </ol>
    <p v-else class="archive-empty">{{ page.message }}</p>
  </div>
</template>

<style scoped lang="scss">
.notice-board, .archive-page {
  display: grid;
  align-content: start;
  gap: var(--book-card-gap);
  padding: .06rem .2rem .32rem .06rem;
}

.notice {
  display: grid;
  align-content: start;
  gap: .42rem;
}

.notice-actions, .notice-topics, .archive-summary {
  display: flex;
  flex-wrap: wrap;
  gap: .36rem;
  align-items: center;
}

.notice-actions {
  justify-content: space-between;
  gap: .42rem .6rem;
  padding-bottom: .6rem;
  border-bottom: 1px solid var(--paper-line);
}

a { color: var(--pine); text-underline-offset: .2em; }

.related-work { justify-self: start; }

.notice-topics a, .write-manuscript, .notice-inbox {
  display: inline-flex;
  align-items: center;
  min-height: 2.25rem;
  padding: .24rem .58rem;
  border: var(--book-card-border);
  border-radius: var(--control-radius);
  background: var(--paper-card);
  color: var(--paper-ink);
  font-size: .88em;
  text-decoration: none;

  &:hover { background: var(--book-card-hover); }
}

.notice-topics a[aria-current='page'], .write-manuscript {
  color: var(--foil);
  background: var(--pine);
  border-color: var(--brass-frame);
  font-weight: 600;

  &:hover { background: var(--pine-hover); }
}

.notice-inbox { gap: .33rem; }
.notice-badge {
  min-width: 1.42rem;
  padding: .04rem .24rem;
  border-radius: 1rem;
  background: var(--pine);
  color: var(--foil);
  font-size: .8em;
  text-align: center;
  font-variant-numeric: tabular-nums;
}

.post-index, .popular-posts { list-style: none; margin: 0; padding: 0; display: grid; align-content: start; gap: var(--book-card-gap); }
.post-index li, .popular-posts li, .popular-shelf { min-width: 0; }

.popular-title {
  display: flex;
  align-items: center;
  gap: .55rem;
  margin: 0 0 .48rem;
  &::after { content: ''; flex: 1; min-width: 0; height: 1px; background: linear-gradient(90deg, var(--paper-line), transparent); }
}

.archive-summary { gap: .45rem .7rem; color: var(--paper-muted); font-size: .84em; }
.archive-category { padding: .08rem .52rem; border-radius: 1rem; color: var(--pine); background: #d5d5ab87; font-weight: 650; }

.archive-empty {
  margin: 0;
  padding: clamp(1rem, 2.4vw, 1.8rem) var(--book-card-pad);
  border: 1px dashed var(--paper-line);
  border-radius: var(--book-card-radius);
  background: var(--paper-card);
  color: var(--paper-muted);
  text-align: center;
}
</style>
