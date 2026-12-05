<script setup lang="ts">
import { isAxiosError } from 'axios'
import { computed, onScopeDispose, ref, watch } from 'vue'
import { accountError } from '../api/account'
import { setNodeListed } from '../api/admin'
import { deleteEditorialEpisode, deletePlaybackLine, listEditorialEpisodes, listPlaybackLines, saveEditorialEpisode, saveEditorialSource, savePlaybackLine, uploadMedia,
  type Edition, type Episode, type EpisodeDraft, type PlaybackLine, type PlaybackLineDraft, type Source, type SourceDraft } from '../api/editorialMedia'
import PlaybackBatchUpload from './PlaybackBatchUpload.vue'
import PlaybackEpisodeForm from './PlaybackEpisodeForm.vue'
import PlaybackSourceForm from './PlaybackSourceForm.vue'
import { externalAddress, type BatchChanges, type UploadRow } from './playbackBatch'
import { defaultTitle, durationLabel, editions, fileIssue, qualities, validDuration } from './playbackMetadata'
import { confirmResourceRemoval, resourceChangeMessage } from './resourcePublication'

const props = defineProps<{ workId: number; workTitle: string }>()
const blocking = defineModel<boolean>('busy', { default: false })
const episodes = ref<Episode[]>([])
const lines = ref<PlaybackLine[]>([])
const activeLine = ref<number>()
const lineFilter = ref<number>()
const filter = ref<Edition | ''>('')
const selected = ref<number[]>([])
const loading = ref(true)
const busy = ref(false)
const error = ref('')
const notice = ref('')
const drawerError = ref('')
const progress = ref<number | null>(null)
const drawer = ref<HTMLDialogElement>()
const batch = ref<BatchChanges>({})
const stagedBatch = ref<{ ids: number[]; changes: BatchChanges }>()
const emptyEpisode = (nodeId: number, edition: Edition, number: number): EpisodeDraft =>
  ({ nodeId, edition, number, title: defaultTitle(edition, number), durationSeconds: 0 })
type SourceFields = Omit<SourceDraft, 'format'> & { format: SourceDraft['format'] | '' }
type Editor =
  | { kind: 'line'; id?: number; draft: PlaybackLineDraft }
  | { kind: 'episode'; id?: number; draft: EpisodeDraft }
  | { kind: 'source'; original?: { episode: Episode; source: Source }; destination: EpisodeDraft; draft: SourceFields }
  | { kind: 'upload'; line: number }
  | { kind: 'batch' }
const editor = ref<Editor>()
let singleUpload: { file: File; url: string; format?: SourceDraft['format'] } | undefined
let transfer: AbortController | undefined
const playbackError = (failure: unknown) => !isAxiosError(failure) && failure instanceof Error
  ? failure.message : accountError(failure)

const rows = computed(() => {
  const group = new Map<string, { key: string; edition: Edition; number: number; title: string; cells: Map<number, Episode> }>()
  for (const item of episodes.value) {
    const key = item.edition + ':' + item.number
    if (!group.has(key)) group.set(key, { key, edition: item.edition, number: item.number, title: item.title, cells: new Map() })
    group.get(key)!.cells.set(item.nodeId, item)
  }
  const order = Object.keys(editions)
  return [...group.values()].sort((a, b) => order.indexOf(a.edition) - order.indexOf(b.edition) || a.number - b.number)
})
const visibleRows = computed(() => rows.value.filter(row => !filter.value || row.edition === filter.value))
const visibleLines = computed(() => lineFilter.value ? lines.value.filter(line => line.id === lineFilter.value) : lines.value)
const allSources = computed(() => episodes.value.flatMap(episode => episode.sources.map(source => ({ episode, source }))))
const drawerTitle = computed(() => {
  switch (editor.value?.kind) {
    case 'line': return editor.value.id ? '编辑播放来源' : '新增播放来源'
    case 'episode': return editor.value.id ? '编辑分集' : '新增分集'
    case 'source': return editor.value.original ? '编辑视频' : '添加视频'
    case 'upload': return '批量导入'
    case 'batch': return '批量编辑'
    default: return ''
  }
})

watch(busy, state => { blocking.value = state }, { flush: 'sync' })
onScopeDispose(() => { blocking.value = false; transfer?.abort() })
watch(() => props.workId, (workId, _, clean) => {
  const request = new AbortController()
  clean(() => request.abort())
  void reload(workId, request.signal)
}, { immediate: true })

async function reload(workId = props.workId, signal?: AbortSignal) {
  loading.value = true
  error.value = ''
  try {
    const request = signal ?? new AbortController().signal
    const [items, available] = await Promise.all([listEditorialEpisodes(workId, request), listPlaybackLines(workId, request)])
    if (request.aborted || workId !== props.workId) return
    episodes.value = items
    lines.value = available
    if (!available.some(line => line.id === activeLine.value)) activeLine.value = available[0]?.id
    if (!available.some(line => line.id === lineFilter.value)) lineFilter.value = undefined
    const ids = new Set(items.flatMap(item => item.sources.map(source => source.id)))
    selected.value = selected.value.filter(id => ids.has(id))
  } catch (failure) {
    if (!signal?.aborted) error.value = playbackError(failure)
  } finally {
    if (!signal?.aborted) loading.value = false
  }
}

function open(value: Editor) {
  if (busy.value || loading.value) return
  drawerError.value = ''
  notice.value = ''
  singleUpload = undefined
  editor.value = value
  drawer.value?.showModal()
}
function close(force = false) {
  if (busy.value && !force) return
  drawer.value?.close()
  editor.value = undefined
  singleUpload = undefined
}
function editLine(line?: PlaybackLine) {
  open({ kind: 'line', id: line?.id, draft: { label: line?.label ?? '', listed: line?.listed ?? true } })
}
function editEpisode(episode?: Episode) {
  const line = episode?.nodeId ?? activeLine.value
  if (!line) return
  const kind = episode?.edition ?? (filter.value || 'EPISODE')
  const used = new Set(episodes.value.filter(item => item.nodeId === line && item.edition === kind).map(item => item.number))
  let next = 1
  while (used.has(next)) next++
  open({ kind: 'episode', id: episode?.id, draft: episode ?? emptyEpisode(line, kind, next) })
}
function editSource(line: PlaybackLine, edition: Edition, number: number, episode?: Episode, source?: Source) {
  activeLine.value = line.id
  open({ kind: 'source', destination: episode ?? emptyEpisode(line.id, edition, number),
    original: episode && source ? { episode, source } : undefined,
    draft: source ? { ...source, quality: source.quality === '待确认' ? '' : source.quality } :
      { label: line.label, quality: '', format: '', url: '', listed: false, durationSeconds: null } })
}

async function mutate(operation: () => Promise<string>, keepOpen = false) {
  if (busy.value) return
  busy.value = true
  notice.value = ''
  drawerError.value = ''
  error.value = ''
  try {
    notice.value = await operation()
    if (!keepOpen) close(true)
    await reload()
  } catch (failure) {
    if (editor.value) drawerError.value = playbackError(failure)
    else error.value = playbackError(failure)
  } finally {
    progress.value = null
    busy.value = false
  }
}
function persistLine() {
  const dialog = editor.value
  if (dialog?.kind !== 'line') return
  void mutate(async () => {
    await savePlaybackLine(props.workId, dialog.id, dialog.draft)
    if (!dialog.id) {
      const current = await listPlaybackLines(props.workId, new AbortController().signal)
      activeLine.value = current.find(line => line.label === dialog.draft.label)?.id
      lineFilter.value = undefined
    }
    return '播放来源已保存。'
  })
}
function removeLine(line: PlaybackLine) {
  if (busy.value || loading.value) return
  const affected = episodes.value.filter(episode => episode.nodeId === line.id)
  const videos = affected.reduce((count, episode) => count + episode.sources.length, 0)
  if (!window.confirm(`永久删除播放来源「${line.label}」及其 ${affected.length} 个分集、${videos} 个视频记录？仅此来源引用的本地文件也会进入清理队列。`)) return
  void mutate(async () => {
    const result = await deletePlaybackLine(props.workId, line.id)
    const cleanup = result.queuedFiles ? ` ${result.queuedFiles} 个本地文件已加入清理队列。` : ''
    const shared = result.sharedFiles ? ` 已保留 ${result.sharedFiles} 个共享文件。` : ''
    return `播放来源「${line.label}」已删除。` + cleanup + shared
  })
}
function persistEpisode(draft: EpisodeDraft) {
  const dialog = editor.value
  if (dialog?.kind !== 'episode') return
  void mutate(async () => {
    await saveEditorialEpisode(props.workId, dialog.id, draft)
    return '分集已保存。'
  })
}

function lookup(target: EpisodeDraft) {
  return episodes.value.find(item => item.nodeId === target.nodeId && item.edition === target.edition && item.number === target.number)
}
async function ensureEpisode(target: EpisodeDraft) {
  const found = lookup(target)
  if (found) return found.id
  try {
    const id = await saveEditorialEpisode(props.workId, undefined, target)
    if (!id) throw new Error('没有收到新分集编号，请重新读取分集。')
    episodes.value.push({ ...target, id, sources: [] })
    return id
  } catch (failure) {
    if (!isAxiosError(failure) || failure.response?.status !== 409) throw failure
    episodes.value = await listEditorialEpisodes(props.workId)
    const recent = lookup(target)
    if (!recent) throw failure
    return recent.id
  }
}
async function upload(file: File, onProgress: (percent: number) => void) {
  const issue = fileIssue(file)
  if (issue) throw new Error(issue)
  const controller = new AbortController()
  transfer = controller
  try { return await uploadMedia('playback', file, controller.signal, onProgress) }
  finally { transfer = undefined }
}
function persistSource(draft: SourceDraft, target: EpisodeDraft, file?: File) {
  const dialog = editor.value
  if (dialog?.kind !== 'source') return
  void mutate(async () => {
    if (file) {
      if (singleUpload?.file !== file) {
        progress.value = 0
        singleUpload = { file, ...await upload(file, percent => { progress.value = percent }) }
      }
      if (singleUpload.format && singleUpload.format !== draft.format) throw new Error('选择的格式与上传文件不一致。')
      draft.url = singleUpload.url
    }
    const targetId = await ensureEpisode(target)
    const original = dialog.original
    await saveEditorialSource(props.workId, original?.episode.id ?? targetId, original?.source.id,
      { ...draft, targetEpisodeId: original ? targetId : undefined })
    return '视频已保存。'
  })
}
function removeSource(source: Source) {
  if (!confirmResourceRemoval(source.label)) return
  void mutate(async () => resourceChangeMessage(await setNodeListed({ id: source.id, kind: 'PLAYBACK' }, false, true)))
}
function removeEpisode(line: PlaybackLine, episode: Episode) {
  if (busy.value || loading.value || episode.sources.length) return
  const title = defaultTitle(episode.edition, episode.number)
  if (!window.confirm(`删除「${line.label}」线路的「${title}」？`)) return
  void mutate(async () => {
    await deleteEditorialEpisode(props.workId, episode.id)
    return `「${line.label}」的「${title}」已删除。`
  })
}
function selectSource(id: number, checked: boolean) {
  selected.value = checked ? [...selected.value, id] : selected.value.filter(value => value !== id)
}
function openBatchEdit() {
  batch.value = { ...stagedBatch.value?.changes }
  open({ kind: 'batch' })
}
function stageBatchEdit() {
  const current = { ...batch.value }
  if (!Object.values(current).some(value => value !== undefined && value !== '')) {
    drawerError.value = '请选择至少一个要修改的字段。'
    return
  }
  stagedBatch.value = { ids: [...selected.value], changes: current }
  close()
  notice.value = `已准备修改 ${selected.value.length} 个视频，请点击「保存批量修改」。`
}
function persistBatchEdit() {
  const plan = stagedBatch.value
  if (!plan) return
  const current = plan.changes
  const items = allSources.value.filter(({ source }) => plan.ids.includes(source.id))
  void mutate(async () => {
    const failures: string[] = []
    const failedIds: number[] = []
    for (const { episode, source } of items) {
      try {
        const target = current.nodeId && current.nodeId !== episode.nodeId
          ? await ensureEpisode({ nodeId: current.nodeId, edition: episode.edition, number: episode.number,
            title: episode.title, durationSeconds: episode.durationSeconds }) : episode.id
        await saveEditorialSource(props.workId, episode.id, source.id, { ...source, targetEpisodeId: target,
          quality: current.quality || source.quality, format: current.format ?? source.format,
          durationSeconds: validDuration(current.duration) ? current.duration : source.durationSeconds,
          listed: current.listed ?? source.listed })
        selectSource(source.id, false)
      } catch (failure) {
        failedIds.push(source.id)
        failures.push(source.label + ' · ' + defaultTitle(episode.edition, episode.number) + '：' + playbackError(failure))
      }
    }
    stagedBatch.value = failedIds.length ? { ids: failedIds, changes: current } : undefined
    return `已保存 ${items.length - failures.length} 项${failures.length ? `，失败 ${failures.length} 项。\n${failures.join('\n')}` : '。'}`
  }, true)
}
function persistUploads(items: UploadRow[]) {
  void mutate(async () => {
    let saved = 0
    for (const row of items) {
      row.status = 'uploading'
      row.issue = ''
      try {
        if (!row.number || !row.format) throw new Error('请确认集号和视频格式。')
        const line = lines.value.find(item => item.id === row.nodeId)
        if (!line) throw new Error('播放来源已不存在。')
        const media = row.media
        let url: string
        if (media.kind === 'local') {
          if (!media.uploaded) media.uploaded = await upload(media.file, value => { row.progress = value })
          if (media.uploaded.format && media.uploaded.format !== row.format) throw new Error('选择的格式与上传文件不一致。')
          url = media.uploaded.url
        } else {
          if (!externalAddress(media.url)) throw new Error('须填写有效的 HTTPS 播放地址。')
          url = media.url
        }
        const duration = validDuration(row.duration) ? row.duration : null
        const id = await ensureEpisode({ nodeId: line.id, edition: row.edition, number: row.number,
          title: row.title, durationSeconds: duration ?? 0 })
        await saveEditorialSource(props.workId, id, undefined, { label: line.label, quality: row.quality || '待确认',
          format: row.format, url, durationSeconds: duration, listed: false })
        row.status = 'saved'
        saved++
      } catch (failure) {
        row.status = 'failed'
        row.issue = playbackError(failure)
      }
    }
    return `已保存 ${saved} 项，失败 ${items.length - saved} 项。新视频等待上架。`
  }, true)
}
</script>

<template>
  <section class="admin-panel workbench">
    <header class="workbench-header">
      <div>
        <h2>番剧播放来源</h2>
        <p class="work-name">{{ workTitle }}</p>
      </div>
      <div class="actions">
        <button type="button" :disabled="busy || loading || !activeLine" @click="open({ kind: 'upload', line: activeLine! })">批量导入</button>
        <button type="button" :disabled="busy || loading || !selected.length" @click="openBatchEdit">批量编辑{{ selected.length ? ' · ' + selected.length : '' }}</button>
        <button class="primary" type="button" :disabled="busy || loading || !stagedBatch" @click="persistBatchEdit">保存批量修改</button>
      </div>
      <dl class="inventory">
        <div><dt>播放来源</dt><dd>{{ lines.length }}</dd></div>
        <div><dt>分集</dt><dd>{{ rows.length }}</dd></div>
        <div><dt>已配置视频</dt><dd>{{ allSources.length }}</dd></div>
      </dl>
    </header>

    <p v-if="loading" role="status">正在读取来源和分集…</p>
    <p v-if="notice" role="status" class="notice">{{ notice }}</p>
    <p v-if="error" role="alert" class="forum-error">{{ error }} <button type="button" :disabled="busy || loading" @click="reload()">重试读取</button></p>
    <div class="line-tools">
      <div class="line-list" aria-label="选择批量导入来源">
        <div v-for="(line, index) in lines" :key="line.id" class="line-card" :data-accent="index % 4" :class="{ active: activeLine === line.id }">
          <button type="button" :aria-pressed="activeLine === line.id" :disabled="busy || loading" @click="activeLine = line.id">
            {{ line.label }} <small v-if="!line.listed">已隐藏</small>
          </button>
          <button type="button" class="line-edit" :aria-label="'编辑来源 ' + line.label" :disabled="busy || loading" @click="editLine(line)">编辑</button>
          <button type="button" class="line-edit" :aria-label="'删除来源 ' + line.label" :disabled="busy || loading" @click="removeLine(line)">删除</button>
        </div>
      </div>
      <button type="button" :disabled="busy || loading" @click="editLine()">＋ 新增来源</button>
    </div>

    <div v-if="lines.length" class="filters">
      <label>筛选来源<select v-model="lineFilter" :disabled="busy || loading">
        <option :value="undefined">全部来源</option><option v-for="line in lines" :key="line.id" :value="line.id">{{ line.label }}</option>
      </select></label>
      <label>分集类型<select v-model="filter" :disabled="busy || loading">
        <option value="">全部类型</option><option v-for="(label, edition) in editions" :key="edition" :value="edition">{{ label }}</option>
      </select></label>
      <button type="button" :disabled="busy || loading" @click="editEpisode()">＋ 新增分集</button>
    </div>

    <div v-if="visibleRows.length && visibleLines.length" class="matrix-scroll" tabindex="0" aria-label="分集资源矩阵，可横向滚动">
      <table class="resource-matrix">
        <thead><tr><th scope="col">分集</th><th v-for="line in visibleLines" :key="line.id" scope="col">{{ line.label }} <small v-if="!line.listed">已隐藏</small></th></tr></thead>
        <tbody>
          <tr v-for="row in visibleRows" :key="row.key">
            <th scope="row"><small>{{ defaultTitle(row.edition, row.number) }}</small><strong>{{ row.title }}</strong></th>
            <td v-for="line in visibleLines" :key="line.id">
              <span class="mobile-line">{{ line.label }} <small v-if="!line.listed">已隐藏</small></span>
              <template v-for="cell in [row.cells.get(line.id)]" :key="line.id">
                <div v-for="source in cell?.sources ?? []" :key="source.id" class="media-record">
                  <label class="select-record">
                    <input type="checkbox" :checked="selected.includes(source.id)" :disabled="busy || loading"
                      :aria-label="'选择 ' + line.label + ' ' + row.title + ' ' + source.label"
                      @change="selectSource(source.id, ($event.target as HTMLInputElement).checked)">
                  </label>
                  <button type="button" class="media-edit" :disabled="busy || loading" @click="editSource(line, row.edition, row.number, cell, source)">
                    <strong>{{ source.label }}</strong>
                    <span>{{ source.quality }} · {{ source.format }} · {{ durationLabel(source.durationSeconds) }}</span>
                    <small :class="{ published: source.listed && line.listed }">{{ !line.listed ? '来源已隐藏' : source.listed ? '已上架' : '已配置 · 未上架' }}</small>
                  </button>
                  <button type="button" class="remove-button" :disabled="busy || loading" :aria-label="'删除视频 ' + source.label" @click="removeSource(source)">删除</button>
                </div>
                <div class="cell-actions">
                  <button type="button" :class="{ 'empty-cell': !cell?.sources.length }" :disabled="busy || loading"
                    @click="editSource(line, row.edition, row.number, cell)">＋ 添加视频</button>
                  <button v-if="cell" type="button" :disabled="busy || loading" @click="editEpisode(cell)">编辑分集</button>
                  <button v-if="cell && !cell.sources.length" type="button" class="remove-button" :disabled="busy || loading"
                    @click="removeEpisode(line, cell)">删除分集</button>
                </div>
              </template>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-else-if="!loading && !error" class="empty-state">
      {{ !lines.length ? '新增播放来源后，可以批量导入本地视频或外部地址。' : '当前筛选没有分集，可新增分集或直接批量导入。' }}
    </p>

    <datalist id="playback-qualities"><option v-for="quality in qualities" :key="quality" :value="quality"></option></datalist>
    <dialog ref="drawer" class="workbench-drawer" aria-labelledby="playback-drawer-title" @cancel.prevent="close()">
      <header class="drawer-header">
        <h3 id="playback-drawer-title">{{ drawerTitle }}</h3>
        <button type="button" :disabled="busy" @click="close()">关闭</button>
      </header>
      <p v-if="drawerError" class="forum-error drawer-message" role="alert">{{ drawerError }}</p>
      <p v-if="notice && (editor?.kind === 'batch' || editor?.kind === 'upload')" class="notice drawer-message" role="status">{{ notice }}</p>
      <form v-if="editor?.kind === 'line'" class="editor-form" @submit.prevent="persistLine">
        <fieldset :disabled="busy">
          <label class="wide">来源名称<input v-model.trim="editor.draft.label" maxlength="100" required></label>
          <label class="checkbox"><input v-model="editor.draft.listed" type="checkbox">显示此来源</label>
          <div class="editor-form-actions"><button class="primary" type="submit">保存播放来源</button></div>
        </fieldset>
      </form>
      <PlaybackEpisodeForm v-if="editor?.kind === 'episode'" :initial="editor.draft" :lines="lines" :episodes="episodes"
        :editing="!!editor.id" :busy="busy" @save="persistEpisode" @cancel="close()" />
      <PlaybackSourceForm v-if="editor?.kind === 'source'" :initial="editor.draft" :destination="editor.destination" :lines="lines"
        :episodes="episodes" :busy="busy" :progress="progress" @save="persistSource" @cancel="close()" />
      <PlaybackBatchUpload v-if="editor?.kind === 'upload'" :lines="lines" :episodes="episodes" :node-id="editor.line"
        :edition="filter || 'EPISODE'" :busy="busy" @save="persistUploads" />
      <form v-if="editor?.kind === 'batch'" class="editor-form" @submit.prevent="stageBatchEdit">
        <p>已选 {{ selected.length }} 个视频。留空的字段保留原值。</p>
        <fieldset :disabled="busy || !selected.length">
          <label>移动到来源<select v-model="batch.nodeId">
            <option :value="undefined">保留来源</option><option v-for="line in lines" :key="line.id" :value="line.id">{{ line.label }}</option>
          </select></label>
          <label>分辨率<input v-model.trim="batch.quality" list="playback-qualities" maxlength="40" placeholder="保留原值"></label>
          <label>格式<select v-model="batch.format"><option :value="undefined">保留原值</option><option>MP4</option><option>WEBM</option><option>HLS</option></select></label>
          <label>时长（秒）<input v-model.number="batch.duration" type="number" min="1" max="9999999" placeholder="保留原值"></label>
          <label>上架状态<select v-model="batch.listed">
            <option :value="undefined">保留原状态</option><option :value="true">上架</option><option :value="false">下架</option>
          </select></label>
          <div class="editor-form-actions"><button class="primary" type="submit">确认修改内容</button></div>
        </fieldset>
      </form>
    </dialog>
  </section>
</template>

<style scoped src="./playback-workbench.css"></style>
