<script setup lang="ts">
import { dateLabel, mediaUrl, topics, type Post, type Topic } from '../../api/community'
import AuthorAvatar from './AuthorAvatar.vue'

defineProps<{ post: Post; interactive: boolean; compact?: boolean; workId?: number; filter?: Topic; fromRecommendations?: boolean }>()
</script>

<template>
  <article class="post-preview" :class="{ 'post-preview--compact': compact }">
    <div class="preview-heading">
      <div class="preview-labels">
        <p class="preview-topic">{{ topics[post.topic] }}</p>
        <span v-if="post.workTitle && !compact" class="preview-work" :title="post.workTitle">{{ post.workTitle }}</span>
      </div>
      <h4>
        <RouterLink v-if="interactive" :to="{ name: 'community-post', params: { id: post.id },
          query: { workId, topic: filter, from: fromRecommendations ? 'recommendations' : undefined } }">{{ post.title }}</RouterLink>
        <span v-else>{{ post.title }}</span>
      </h4>
    </div>
    <div class="preview-excerpt">
      <p>{{ post.body }}</p>
      <img v-if="post.previewImage && !compact" :src="mediaUrl(post.previewImage)" alt="帖子插图" loading="lazy" decoding="async">
    </div>
    <div class="preview-footer">
      <div class="preview-author" :title="post.authorName">
        <AuthorAvatar :avatar-key="post.avatarKey" />
        <span>{{ post.authorName }}</span>
        <time :datetime="post.createdAt">{{ dateLabel(post.createdAt) }}</time>
      </div>
      <div class="preview-counts">
        <span>{{ post.viewCount }} 浏览</span>
        <span>{{ post.commentCount }} 评论</span>
        <span>{{ post.likeCount }} 赞</span>
      </div>
    </div>
  </article>
</template>

<style scoped lang="scss">
.post-preview {
  position: relative;
  display: grid;
  gap: .4rem;
  min-width: 0;
  padding: var(--book-card-pad);
  border: var(--book-card-border);
  border-inline-start: .17rem solid var(--brass-frame);
  border-radius: var(--book-card-radius);
  box-shadow: var(--book-card-shadow);
  background: var(--paper-card);
  transition: background-color 150ms ease, border-color 150ms ease;

  &:has(a:is(:hover, :focus-visible)) { background: var(--book-card-hover); border-color: var(--brass-frame); }
}

.preview-heading { min-width: 0; }
.preview-heading h4 {
  font-size: clamp(1rem, 1.55vw, 1.38rem);
  line-height: 1.26;
  min-width: 0;
}

.preview-heading a, .preview-heading h4 > span, .preview-excerpt p {
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  overflow: hidden;
  overflow-wrap: anywhere;
}

.preview-heading a { color: var(--pine); text-decoration: none; }
.preview-heading a:hover { text-decoration: underline; text-underline-offset: 0.17em; }
.preview-heading a:focus-visible { outline: 2px solid #806238; outline-offset: 2px; }

.preview-labels { display: flex; align-items: center; gap: .35rem; min-width: 0; margin-bottom: .28rem; }
.preview-topic { flex: none; margin: 0; padding: .05rem .38rem; border-radius: .8rem; background: #d5d5ab87; color: var(--pine); font-size: .74rem; font-weight: 650; }
.preview-work { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--paper-muted); font-size: .77rem; }

.preview-excerpt {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 0.5rem;
  min-width: 0;

  p { margin: 0; color: var(--paper-body); min-width: 0; font-size: 0.92em; }
  img { flex: none; width: clamp(3rem, 6.8vw, 5rem); aspect-ratio: 7 / 4; object-fit: cover; border-radius: 0.16rem; border: 1px solid #a08354; }
}

.preview-footer, .preview-author, .preview-counts { display: flex; align-items: center; min-width: 0; }
.preview-footer { justify-content: space-between; flex-wrap: wrap; gap: .28rem .55rem; padding-top: .25rem; border-top: 1px solid var(--paper-line); font-size: .82rem; }
.preview-author { gap: .38rem; color: var(--paper-ink); font-weight: 600; }
.preview-author > span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.preview-author time { flex: none; font-weight: 400; }
.preview-counts { gap: 0.24rem 0.55rem; flex-wrap: wrap; color: var(--paper-muted); }
.preview-counts span { white-space: nowrap; }
time { font-size: 0.74rem; color: var(--paper-muted); }

.post-preview--compact {
  background: #f3e2b270;
  padding: .48rem .62rem;
  border-inline-start-color: var(--pine);
  h4 { font-size: clamp(0.88rem, 1.15vw, 1.18rem); }
  .preview-excerpt p { -webkit-line-clamp: 1; }
}

@media (max-width: 46rem) {
  .post-preview, .post-preview--compact { padding: .5rem .55rem; gap: .3rem; }
  .preview-heading h4 { font-size: clamp(.95rem, 3.6vw, 1.1rem); }
  .preview-footer { font-size: .78rem; }
  .preview-author :deep(.author-avatar) { width: 1.4rem; font-size: .7rem; }
  .preview-counts { gap: .2rem .45rem; }
  .preview-topic { font-size: .72rem; }
}

@media (max-width: 26rem) {
  .preview-excerpt img { width: 3rem; }
}

@media (prefers-reduced-motion: reduce) { .post-preview { transition: none; } }
</style>
