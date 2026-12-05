<script setup lang="ts">
import { reactive } from 'vue'
import type { Episode, EpisodeDraft, PlaybackLine } from '../api/editorialMedia'
import { defaultTitle, editions, validDuration } from './playbackMetadata'

const props = defineProps<{ initial: EpisodeDraft; lines: PlaybackLine[]; episodes: Episode[]; busy: boolean; editing: boolean }>()
const emit = defineEmits<{ save: [EpisodeDraft]; cancel: [] }>()
const value = reactive({ ...props.initial })
let suggestedTitle = value.title

function suggest(nextNumber = false) {
  if (props.editing) return
  if (nextNumber) {
    const used = new Set(props.episodes.filter(e => e.nodeId === value.nodeId && e.edition === value.edition).map(e => e.number))
    let next = 1
    while (used.has(next)) next++
    value.number = next
  }
  const nextTitle = defaultTitle(value.edition, value.number)
  if (!value.title || value.title === suggestedTitle) value.title = nextTitle
  suggestedTitle = nextTitle
}
</script>

<template>
  <form class="editor-form" @submit.prevent="emit('save', { ...value, durationSeconds: validDuration(value.durationSeconds) ? value.durationSeconds : 0 })">
    <fieldset :disabled="busy">
      <label>播放来源
        <select v-model.number="value.nodeId" required @change="suggest(true)">
          <option v-for="line in lines" :key="line.id" :value="line.id">{{ line.label }}</option>
        </select>
      </label>
      <label>分集类型
        <select v-model="value.edition" @change="suggest(true)">
          <option v-for="(label, edition) in editions" :key="edition" :value="edition">{{ label }}</option>
        </select>
      </label>
      <label>分集编号<input v-model.number="value.number" type="number" min="1" max="999999" required @change="suggest()"></label>
      <label>分集名称<input v-model.trim="value.title" maxlength="180" required></label>
      <label>分集参考时长（秒）<input :value="value.durationSeconds || ''" type="number" min="1" max="9999999" placeholder="待确认"
        @input="value.durationSeconds = Number(($event.target as HTMLInputElement).value)"></label>
      <div class="editor-form-actions">
        <button class="primary" type="submit">保存分集</button>
        <button type="button" @click="emit('cancel')">取消</button>
      </div>
    </fieldset>
  </form>
</template>
