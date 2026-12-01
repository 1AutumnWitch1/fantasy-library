<script setup lang="ts">
import { computed } from 'vue'
import type { MentionUser } from '../../api/community'

const props = defineProps<{ text: string; mentions?: MentionUser[] }>()
const parts = computed(() => {
  const names = [...new Set(props.mentions?.map(user => '@' + user.displayName))].sort((a, b) => b.length - a.length)
  if (!names.length) return [{ text: props.text, mention: false }]
  const result: { text: string; mention: boolean }[] = []
  let offset = 0
  for (let at = props.text.indexOf('@'); at >= 0; at = props.text.indexOf('@', at + 1)) {
    if (at < offset) continue
    const match = names.find(name => props.text.startsWith(name, at) &&
      !/[\p{L}\p{N}_]/u.test(props.text.charAt(at + name.length)))
    if (!match) continue
    if (at > offset) result.push({ text: props.text.slice(offset, at), mention: false })
    result.push({ text: match, mention: true })
    offset = at + match.length
  }
  if (offset < props.text.length) result.push({ text: props.text.slice(offset), mention: false })
  return result
})
</script>

<template>
  <template v-for="(part, index) in parts" :key="index"><strong v-if="part.mention" class="mention">{{ part.text }}</strong><template v-else>{{ part.text }}</template></template>
</template>

<style scoped>
.mention { color: var(--pine); background: #c4a75d2b; padding-inline: .12em; border-radius: .2em; }
</style>
