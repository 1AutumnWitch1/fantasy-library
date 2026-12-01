<script setup lang="ts">
import { computed, nextTick, ref, shallowRef, useId, watch } from 'vue'
import { findMentionUsers, type MentionUser } from '../../api/community'
import AuthorAvatar from './AuthorAvatar.vue'

const value = defineModel<string>({ required: true })
const mentions = defineModel<MentionUser[]>('mentions', { required: true })
const props = defineProps<{ id?: string; rows: number; maxlength: number; disabled?: boolean; placeholder?: string }>()
const editor = ref<HTMLTextAreaElement>()
const caret = ref<number>()
const users = shallowRef<MentionUser[]>([])
const loading = ref(false)
const failed = ref(false)
const active = ref(0)
const menuId = useId()

const token = computed(() => {
  if (caret.value === undefined || props.disabled) return
  const preceding = value.value.slice(0, caret.value)
  const from = preceding.lastIndexOf('@')
  if (from < 0 || (from > 0 && /[a-z0-9_.+-]/i.test(preceding[from - 1]))) return
  const query = preceding.slice(from + 1)
  if (/[@\s]/u.test(query) || query.length > 60) return
  return { from, end: caret.value, query }
})

watch(() => token.value?.query, (query, _, onCleanup) => {
  users.value = []
  active.value = 0
  failed.value = false
  loading.value = query !== undefined
  if (query === undefined) return
  const request = new AbortController()
  const timeout = window.setTimeout(async () => {
    try {
      const results = await findMentionUsers(query, request.signal)
      if (!request.signal.aborted) users.value = results
    } catch {
      if (!request.signal.aborted) failed.value = true
    } finally {
      if (!request.signal.aborted) loading.value = false
    }
  }, 200)
  onCleanup(() => { window.clearTimeout(timeout); request.abort() })
})

function update(event: Event) {
  const input = event.currentTarget as HTMLTextAreaElement
  if ((event as InputEvent).isComposing) return
  value.value = input.value
  mentions.value = mentions.value.filter(user => input.value.includes('@' + user.displayName))
  caret.value = input.selectionStart
}

async function select(user: MentionUser) {
  const match = token.value
  if (!match) return
  const mention = '@' + user.displayName + ' '
  const text = value.value.slice(0, match.from) + mention + value.value.slice(match.end)
  if (text.length > props.maxlength) return
  value.value = text
  mentions.value = [...mentions.value.filter(item => item.id !== user.id), user]
  caret.value = undefined
  await nextTick()
  editor.value?.focus()
  editor.value?.setSelectionRange(match.from + mention.length, match.from + mention.length)
}

function keys(event: KeyboardEvent) {
  if (!token.value || event.isComposing) return
  if (event.key === 'Escape') { caret.value = undefined; event.stopPropagation(); return }
  if (!users.value.length) return
  if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
    event.preventDefault()
    const offset = event.key === 'ArrowDown' ? 1 : -1
    active.value = (active.value + offset + users.value.length) % users.value.length
  } else if (event.key === 'Enter') {
    event.preventDefault()
    const user = users.value[active.value]
    if (user) void select(user)
  }
}

defineExpose({ focus: () => editor.value?.focus({ preventScroll: true }) })
</script>

<template>
  <div class="mention-field">
    <textarea ref="editor" :id="id" :value="value" :rows="rows" :maxlength="maxlength" :disabled="disabled"
      :placeholder="placeholder" :aria-controls="token && users.length ? menuId : undefined"
      :aria-activedescendant="token && users.length ? menuId + '-' + active : undefined"
      required @input="update" @compositionend="update" @click="caret = editor?.selectionStart"
      @blur="caret = undefined" @keydown="keys" />
    <div v-if="token" class="mention-menu">
      <p v-if="loading" role="status">正在查找用户…</p>
      <p v-else-if="failed" role="status">暂时无法查找用户</p>
      <p v-else-if="!users.length" role="status">没有找到匹配的用户</p>
      <ul v-else :id="menuId" role="listbox" aria-label="@ 用户">
        <li v-for="(user, index) in users" :id="menuId + '-' + index" :key="user.id" role="option"
          :aria-selected="index === active" @pointerdown.prevent @click="select(user)">
          <AuthorAvatar :avatar-key="user.avatarKey" /> {{ user.displayName }}
        </li>
      </ul>
    </div>
  </div>
</template>

<style scoped>
.mention-field { position: relative; min-width: 0; }
textarea { display: block; width: 100%; }
.mention-menu {
  position: absolute; z-index: 8; inset-inline: 0; top: calc(100% + .25rem);
  border: 1px solid var(--forum-line); border-radius: .35rem; background: #fcf0d3;
  color: var(--paper-ink); box-shadow: 0 .35rem 1rem #2f1e2522; overflow: hidden;
}
.mention-menu p { margin: 0; padding: .6rem .8rem; }
.mention-menu ul { margin: 0; padding: .25rem; list-style: none; max-height: 15rem; overflow: auto; }
.mention-menu li { display: flex; align-items: center; gap: .5rem; padding: .35rem .55rem; cursor: pointer; overflow-wrap: anywhere; }
.mention-menu li:is(:hover, [aria-selected="true"]) { background: #e8d6aa; }
</style>
