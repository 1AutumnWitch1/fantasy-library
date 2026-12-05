<script setup lang="ts">
import { computed, ref } from 'vue'
import type { Edition, Episode, PlaybackLine, VideoFormat } from '../api/editorialMedia'
import { externalAddress, externalEpisode, type UploadRow } from './playbackBatch'
import { defaultTitle, editions, episodeFromName, fileIssue, formatFromUrl, inspectFile, validNumber, videoAccept } from './playbackMetadata'

const props = defineProps<{ lines: PlaybackLine[]; episodes: Episode[]; nodeId: number; edition: Edition; busy: boolean }>()
const emit = defineEmits<{ save: [UploadRow[]] }>()
const rows = ref<UploadRow[]>([])
let rowId = 0
const line = ref(props.nodeId)
const kind = ref(props.edition)
const uniformQuality = ref('')
const uniformDuration = ref<number>()
const uniformFormat = ref<VideoFormat | ''>('')
const duplicates = ref<string[]>([])
const externalText = ref('')
const externalIssues = ref<string[]>([])
const hover = ref(false)
const pending = computed(() => rows.value.some(row => row.status === 'reading'))
const saveable = computed(() => rows.value.filter(row => (row.status === 'ready' || row.status === 'failed') &&
  !mediaIssue(row) && row.format && validNumber(row.number) && row.title.trim() && (!collision(row) || row.append)))

function newRow(media: UploadRow['media'], detected: { edition: Edition; number: number | null }): UploadRow {
  const title = props.episodes.find(item => item.nodeId === line.value && item.edition === detected.edition &&
    item.number === detected.number)?.title ?? (detected.number ? defaultTitle(detected.edition, detected.number) : '')
  return { id: ++rowId, media, nodeId: line.value, ...detected, quality: '', duration: null, format: '',
    title, progress: 0, status: 'ready', issue: '', append: false }
}

async function add(files: FileList | null) {
  if (!files || props.busy || pending.value) return
  duplicates.value = []
  const keys = new Set(rows.value.flatMap(row => row.media.kind === 'local' ? [identity(row.media.file)] : []))
  for (const file of files) {
    const key = identity(file)
    if (keys.has(key)) {
      duplicates.value.push(file.name)
      continue
    }
    keys.add(key)
    const detected = episodeFromName(file.name, kind.value)
    const issue = fileIssue(file)
    rows.value.push({ ...newRow({ kind: 'local', file }, detected), status: issue ? 'failed' : 'reading', issue })
  }
  // Read at most two local video headers concurrently, even with a long queue.
  const unread = rows.value.filter(row => row.status === 'reading')
  for (let i = 0; i < unread.length; i += 2) await Promise.all(unread.slice(i, i + 2).map(async row => {
    if (row.media.kind !== 'local') return
    try {
      const metadata = await inspectFile(row.media.file)
      row.quality = metadata.quality ?? ''
      row.duration = metadata.duration ?? null
      row.format = metadata.format ?? ''
    } catch { /* Unread metadata stays editable. */ }
    row.status = 'ready'
  }))
}

function addExternal() {
  const remaining: string[] = []
  externalIssues.value = []
  const known = new Set(rows.value.flatMap(row => row.media.kind === 'external'
    ? [JSON.stringify([row.nodeId, row.edition, row.number, row.media.url])] : []))
  for (const [index, raw] of externalText.value.split(/\r?\n/).entries()) {
    const text = raw.trim()
    if (!text) continue
    const match = text.match(/^(?:(.*?)\s*[,，\s]\s*)?(https:\/\/\S+)$/i)
    const url = match?.[2] ?? ''
    const parsed = externalAddress(url)
    if (!parsed) {
      remaining.push(text)
      externalIssues.value.push(`第 ${index + 1} 行须填写有效的 HTTPS 播放地址。`)
      continue
    }
    const prefix = match?.[1]?.trim()
    const detected = prefix ? episodeFromName(prefix, kind.value) : externalEpisode(parsed, kind.value)
    const key = JSON.stringify([line.value, detected.edition, detected.number, url])
    if (known.has(key)) {
      externalIssues.value.push(`第 ${index + 1} 行重复，已跳过。`)
      continue
    }
    known.add(key)
    rows.value.push({ ...newRow({ kind: 'external', url }, detected), format: formatFromUrl(url) ?? '' })
  }
  externalText.value = remaining.join('\n')
}

function identity(file: File) { return JSON.stringify([file.name, file.size, file.lastModified]) }
function rowLabel(row: UploadRow) {
  if (row.media.kind === 'local') return row.media.file.name
  const address = externalAddress(row.media.url)
  return address ? address.host + address.pathname : '外部播放地址'
}
function episode(row: UploadRow) {
  return props.episodes.find(item => item.nodeId === row.nodeId && item.edition === row.edition && item.number === row.number)
}
function mediaIssue(row: UploadRow) {
  if (row.media.kind === 'local') return fileIssue(row.media.file)
  const url = row.media.url
  if (!externalAddress(url)) return '须填写有效的 HTTPS 播放地址'
  if (episode(row)?.sources.some(source => source.url === url) ||
    rows.value.some(other => other.id < row.id && other.nodeId === row.nodeId && other.edition === row.edition &&
      other.number === row.number && other.media.kind === 'external' && other.media.url === url)) {
    return '此分集已有相同地址'
  }
  return ''
}
function editAddress(row: UploadRow) {
  if (row.media.kind !== 'external') return
  row.format = formatFromUrl(row.media.url) ?? ''
  row.append = false
  row.issue = ''
}
function collision(row: UploadRow) {
  return Boolean(episode(row)?.sources.length || rows.value.some(other => other.id < row.id &&
    other.nodeId === row.nodeId && other.edition === row.edition && other.number === row.number && row.number !== null))
}
function refreshMatch(row: UploadRow) {
  row.append = false
  row.title = episode(row)?.title ?? (validNumber(row.number) ? defaultTitle(row.edition, row.number) : '')
}
function applyDefaults() {
  for (const row of rows.value) {
    if (row.status === 'saved') continue
    const targetChanged = row.nodeId !== line.value || row.edition !== kind.value
    row.nodeId = line.value
    row.edition = kind.value
    if (uniformQuality.value) row.quality = uniformQuality.value
    if (uniformDuration.value) row.duration = uniformDuration.value
    if (uniformFormat.value && (uniformFormat.value !== 'HLS' || row.media.kind === 'external')) row.format = uniformFormat.value
    if (targetChanged) refreshMatch(row)
  }
}
</script>

<template>
  <div class="batch-upload">
    <form class="editor-form" @submit.prevent="applyDefaults">
      <fieldset :disabled="busy || pending">
        <label>播放来源<select v-model.number="line">
          <option v-for="item in lines" :key="item.id" :value="item.id">{{ item.label }}</option>
        </select></label>
        <label>分集类型<select v-model="kind">
          <option v-for="(label, value) in editions" :key="value" :value="value">{{ label }}</option>
        </select></label>
        <label>统一分辨率<input v-model.trim="uniformQuality" list="playback-qualities" maxlength="40" placeholder="保留各文件识别值"></label>
        <label>统一时长（秒）<input v-model.number="uniformDuration" type="number" min="1" max="9999999" placeholder="保留各文件识别值"></label>
        <label>统一格式<select v-model="uniformFormat"><option value="">保留各项识别值</option><option>MP4</option><option>WEBM</option><option>HLS</option></select></label>
        <div class="file-actions"><button type="submit" :disabled="!rows.length">应用到待导入项</button></div>
      </fieldset>
    </form>
    <label class="drop-target" :class="{ hover }" @dragover.prevent="hover = true" @dragleave="hover = false"
      @drop.prevent="hover = false; add($event.dataTransfer?.files ?? null)">
      <strong>拖入 MP4 或 WebM 视频</strong>
      <span>每个文件最多 5 GiB</span>
      <input type="file" multiple :accept="videoAccept" :disabled="busy || pending"
        @change="add(($event.target as HTMLInputElement).files); ($event.target as HTMLInputElement).value = ''">
    </label>
    <form class="editor-form external-links" @submit.prevent="addExternal">
      <label>粘贴外部播放地址
        <textarea v-model="externalText" rows="4" :disabled="busy || pending" spellcheck="false"
          placeholder="1 https://media.example.com/01/index.m3u8"></textarea>
      </label>
      <p>每行一个 HTTPS 直链。链接前可加集号，例如「1 地址」。</p>
      <button type="submit" :disabled="busy || pending || !externalText.trim()">添加链接到预览</button>
      <ul v-if="externalIssues.length" class="external-issues" role="status">
        <li v-for="issue in externalIssues" :key="issue">{{ issue }}</li>
      </ul>
    </form>
    <p v-if="duplicates.length" class="forum-error" role="status">重复文件已跳过 · {{ duplicates.join('、') }}</p>
    <ul class="upload-preview">
      <li v-for="row in rows" :key="row.id">
        <div class="queue-title">
          <strong>{{ rowLabel(row) }}</strong>
          <button v-if="row.status !== 'saved'" type="button" :disabled="busy || pending" @click="rows = rows.filter(item => item.id !== row.id)">移除</button>
        </div>
        <fieldset :disabled="busy || pending || row.status === 'saved'">
          <label v-if="row.media.kind === 'external'" class="queue-address">外部播放地址
            <input v-model.trim="row.media.url" maxlength="1000" type="url" @change="editAddress(row)">
          </label>
          <label>来源<select v-model.number="row.nodeId" @change="refreshMatch(row)">
            <option v-for="item in lines" :key="item.id" :value="item.id">{{ item.label }}</option>
          </select></label>
          <label>类型<select v-model="row.edition" @change="refreshMatch(row)">
            <option v-for="(label, value) in editions" :key="value" :value="value">{{ label }}</option>
          </select></label>
          <label>集号<input v-model.number="row.number" type="number" min="1" max="999999" placeholder="待匹配" @change="refreshMatch(row)"></label>
          <label>分集名称<input v-model.trim="row.title" maxlength="180" :disabled="!!episode(row)" :placeholder="episode(row)?.title ?? '待确认'"></label>
          <label>分辨率<input v-model.trim="row.quality" list="playback-qualities" maxlength="40" placeholder="待确认"></label>
          <label>格式<select v-model="row.format"><option value="">待确认</option><option>MP4</option><option>WEBM</option>
            <option v-if="row.media.kind === 'external'">HLS</option></select></label>
          <label>时长（秒）<input v-model.number="row.duration" type="number" min="1" max="9999999" placeholder="待确认"></label>
          <label v-if="collision(row) && row.status !== 'saved'" class="checkbox"><input v-model="row.append" type="checkbox">确认追加视频</label>
        </fieldset>
        <progress v-if="row.status === 'uploading' && row.media.kind === 'local'" :value="row.progress" max="100" :aria-label="rowLabel(row) + ' 上传进度'"></progress>
        <p class="queue-status" :data-state="row.status">
          {{ row.status === 'saved' ? '保存成功 · 待上架' : row.status === 'uploading' ? (row.media.kind === 'local' && row.progress < 100 ? '上传 ' + row.progress + '%' : '正在登记视频…')
            : row.status === 'reading' ? '正在识别…' : mediaIssue(row) || row.issue || (!validNumber(row.number) ? '未匹配集号' : !row.format ? '格式待确认'
              : collision(row) && !row.append ? '该单元格已有视频或候选文件，请确认追加'
              : episode(row) ? '匹配到已有分集' : '将创建分集') }}
        </p>
      </li>
    </ul>
    <div class="editor-form-actions">
      <button class="primary" type="button" :disabled="busy || pending || !saveable.length" @click="emit('save', saveable)">
        {{ saveable.some(row => row.media.kind === 'external') ? '导入并保存' : '上传并保存' }}{{ saveable.length ? ' · ' + saveable.length + ' 项' : '' }}
      </button>
    </div>
  </div>
</template>

<style scoped>
.batch-upload, .upload-preview { display:grid; gap:.7rem; }
.drop-target { padding:1rem; display:grid; gap:.4rem; border:1px dashed #9b805b; border-radius:.4rem; background:#f5ecd9; }
.drop-target.hover { background:#e7ecd9; border-color:#315044; }
.upload-preview { list-style:none; margin:0; padding:0; }
.upload-preview li { padding:.65rem; border:1px solid var(--paper-line); border-radius:.4rem; background:#fcf8ed; }
.upload-preview fieldset { display:grid; grid-template-columns:repeat(auto-fit,minmax(min(8rem,100%),1fr)); gap:.55rem; }
.external-links { display:grid; gap:.55rem; }
.external-links textarea { width:100%; resize:vertical; }
.external-links p, .external-issues { font-size:.85rem; color:var(--paper-muted); }
.external-links button { justify-self:start; }
.external-issues { margin:0; padding-left:1.25rem; }
.queue-address { grid-column:1/-1; }
.queue-title { display:flex; justify-content:space-between; align-items:center; gap:.5rem; margin-bottom:.55rem; overflow-wrap:anywhere; }
.queue-status { color:var(--paper-muted); font-size:.85rem; }
.queue-status[data-state="failed"] { color:#8a3126; }
.queue-status[data-state="saved"] { color:#315044; }
progress { width:100%; }
</style>
