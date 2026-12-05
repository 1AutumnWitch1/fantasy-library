<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import type { Episode, EpisodeDraft, PlaybackLine, SourceDraft, VideoFormat } from '../api/editorialMedia'
import { defaultTitle, editions, episodeFromName, fileIssue, formatFromUrl, inspectFile, qualities,
  readVideoMetadata, validDuration, validNumber, videoAccept } from './playbackMetadata'

type MediaFields = Omit<SourceDraft, 'format'> & { format: VideoFormat | '' }
const props = defineProps<{ initial: MediaFields; destination: EpisodeDraft; lines: PlaybackLine[];
  episodes: Episode[]; busy: boolean; progress: number | null }>()
const emit = defineEmits<{ save: [SourceDraft, EpisodeDraft, File | undefined]; cancel: [] }>()
const value = reactive({ ...props.initial })
const target = reactive({ ...props.destination })
const file = ref<File>()
const reading = ref(false)
const hint = ref('')
const invalid = ref('')
const match = computed(() => props.episodes.find(item => item.nodeId === target.nodeId &&
  item.edition === target.edition && item.number === target.number))

function switchLine(event: Event) {
  const before = props.lines.find(line => line.id === target.nodeId)?.label
  target.nodeId = Number((event.target as HTMLSelectElement).value)
  if (!value.label || value.label === before) value.label = props.lines.find(line => line.id === target.nodeId)?.label ?? ''
}

function changeUrl() {
  file.value = undefined
  value.format = formatFromUrl(value.url) ?? ''
  value.durationSeconds = null
  value.quality = ''
  hint.value = ''
  invalid.value = ''
}

async function choose(event: Event) {
  const input = event.target as HTMLInputElement
  const selected = input.files?.[0]
  input.value = ''
  if (!selected) return
  invalid.value = fileIssue(selected)
  if (invalid.value) return
  file.value = selected
  value.url = ''
  value.quality = ''
  value.durationSeconds = null
  value.format = ''
  reading.value = true
  try {
    const info = await inspectFile(selected)
    value.format = info.format ?? ''
    value.quality = info.quality ?? ''
    value.durationSeconds = info.duration ?? null
    const detected = episodeFromName(selected.name, target.edition)
    hint.value = detected.number ? '文件名识别为「' + defaultTitle(detected.edition, detected.number) + '」' : '文件名未识别出集号'
  } catch {
    hint.value = '无法读取文件元数据，请手动确认'
  } finally {
    reading.value = false
  }
}

async function probeUrl() {
  if (!/^https:\/\//i.test(value.url) && !value.url.startsWith('/api/media/playback/')) return
  invalid.value = ''
  reading.value = true
  try {
    value.format = formatFromUrl(value.url) ?? value.format
    const info = await readVideoMetadata(value.url)
    if (info.quality) value.quality = info.quality
    if (info.duration) value.durationSeconds = info.duration
    hint.value = info.duration && info.quality ? '已读取视频元数据' : '部分信息无法读取，可手动填写'
  } finally {
    reading.value = false
  }
}

function save() {
  if (!value.format || !validNumber(target.number)) return
  const durationSeconds = validDuration(value.durationSeconds) ? value.durationSeconds : null
  emit('save', { ...value, quality: value.quality || '待确认', format: value.format, durationSeconds },
    { ...target, title: match.value?.title ?? defaultTitle(target.edition, target.number),
      durationSeconds: durationSeconds ?? 0 }, file.value)
}
</script>

<template>
  <form class="editor-form" @submit.prevent="save">
    <fieldset :disabled="props.busy || reading">
      <label>播放来源
        <select :value="target.nodeId" @change="switchLine">
          <option v-for="line in lines" :key="line.id" :value="line.id">{{ line.label }}</option>
        </select>
      </label>
      <label>分集类型<select v-model="target.edition">
        <option v-for="(label, edition) in editions" :key="edition" :value="edition">{{ label }}</option>
      </select></label>
      <label>分集编号<input v-model.number="target.number" type="number" min="1" max="999999" required></label>
      <label>视频名称<input v-model.trim="value.label" required maxlength="100"></label>
      <p class="wide metadata-hint">{{ match?.title ?? (validNumber(target.number) ? '将创建「' + defaultTitle(target.edition, target.number) + '」' : '请选择分集') }}</p>
      <label class="wide">视频地址
        <input v-model.trim="value.url" :required="!file" maxlength="1000" placeholder="HTTPS 视频地址，或选择本地文件" @input="changeUrl">
      </label>
      <div class="wide file-actions">
        <label>本地视频（最多 5 GiB）<input type="file" :accept="videoAccept" @change="choose"></label>
        <button type="button" :disabled="!value.url" @click="probeUrl">读取地址元数据</button>
      </div>
      <p v-if="file" class="wide metadata-hint">{{ file.name }}</p>
      <label>分辨率<input v-model.trim="value.quality" list="playback-qualities" maxlength="40" placeholder="待确认"></label>
      <label>视频格式<select v-model="value.format" required>
        <option value="" disabled>待确认</option><option>MP4</option><option>WEBM</option><option>HLS</option>
      </select></label>
      <label>时长（秒）<input v-model.number="value.durationSeconds" type="number" min="1" max="9999999" placeholder="待确认"></label>
      <label class="checkbox"><input v-model="value.listed" type="checkbox">上架视频</label>
      <div class="editor-form-actions">
        <button class="primary" type="submit">保存视频</button><button type="button" @click="emit('cancel')">取消</button>
      </div>
    </fieldset>
    <p v-if="reading || hint" class="metadata-hint" role="status">{{ reading ? '正在读取视频信息…' : hint }}</p>
    <p v-if="invalid" class="forum-error" role="alert">{{ invalid }}</p>
    <p v-if="progress !== null" role="status">上传进度 {{ progress }}%</p>
  </form>
</template>
