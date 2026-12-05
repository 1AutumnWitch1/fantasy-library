<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import Cropper from 'cropperjs'
import 'cropperjs/dist/cropper.css'

const props = defineProps<{ file: File; busy: boolean; progress: number; uploadError: string }>()
const emit = defineEmits<{ cancel: []; upload: [File] }>()
const dialog = ref<HTMLDialogElement>()
const image = ref<HTMLImageElement>()
const preview = ref<HTMLElement>()
const source = URL.createObjectURL(props.file)
const ready = ref(false)
const exporting = ref(false)
const zoom = ref(1)
const error = ref('')
const working = computed(() => props.busy || exporting.value)
const zoomLimit = 5
const uploadLimit = 2 * 1024 * 1024
let cropper: Cropper | undefined

function minimumRatio() {
  if (!cropper) return 0
  const crop = cropper.getCropBoxData()
  const original = cropper.getCanvasData()
  if (!original.naturalWidth || !original.naturalHeight) return 0
  return Math.max(crop.width / original.naturalWidth, crop.height / original.naturalHeight)
}

function syncZoom() {
  if (!cropper || !ready.value) return
  const minimum = minimumRatio()
  if (minimum) {
    const canvas = cropper.getCanvasData()
    zoom.value = Math.max(1, Math.min(zoomLimit, canvas.width / canvas.naturalWidth / minimum))
  }
}

function setZoom(level: number) {
  if (!ready.value || working.value) return
  cropper?.zoomTo(minimumRatio() * Math.max(1, Math.min(zoomLimit, level)))
  syncZoom()
}

function reset() {
  cropper?.reset()
  syncZoom()
  if (ready.value) error.value = ''
}

function cannotRead() {
  ready.value = false
  error.value = '无法读取这张图片，请重新选择 JPG、JPEG 或 PNG。'
}

onMounted(() => {
  dialog.value?.showModal()
  const target = image.value
  if (!target || !preview.value) return
  cropper = new Cropper(target, {
    aspectRatio: 1,
    viewMode: 1,
    dragMode: 'move',
    autoCropArea: .82,
    cropBoxMovable: false,
    cropBoxResizable: false,
    toggleDragModeOnDblclick: false,
    background: false,
    guides: false,
    center: false,
    zoomOnTouch: true,
    zoomOnWheel: true,
    minContainerWidth: 1,
    minContainerHeight: 1,
    preview: preview.value,
    ready() { ready.value = true; syncZoom() },
    crop: syncZoom,
    zoom(event) {
      const minimum = minimumRatio()
      if (working.value || (minimum && event.detail.ratio > minimum * zoomLimit + .00001)) event.preventDefault()
    },
  })
  if (target.complete && !target.naturalWidth) cannotRead()
})

onBeforeUnmount(() => {
  cropper?.destroy()
  URL.revokeObjectURL(source)
})

function encode(canvas: HTMLCanvasElement, type: string, quality?: number) {
  return new Promise<Blob | null>(resolve => canvas.toBlob(resolve, type, quality))
}

async function save() {
  if (!cropper || !ready.value || working.value) return
  exporting.value = true
  error.value = ''
  try {
    const transparent = props.file.type === 'image/png'
    const type = transparent ? 'image/png' : 'image/jpeg'
    // The smaller sizes are a fallback for encoders that exceed the upload cap.
    for (const size of [512, 384, 256]) {
      const canvas = cropper.getCroppedCanvas({ width: size, height: size,
        fillColor: transparent ? 'transparent' : '#fff', imageSmoothingQuality: 'high' })
      const blob = canvas && await encode(canvas, type, .88)
      if (blob && blob.size > 0 && blob.size <= uploadLimit && blob.type === type) {
        emit('upload', new File([blob], transparent ? 'avatar.png' : 'avatar.jpg', { type }))
        return
      }
    }
    error.value = '无法生成 2 MB 以内的头像，请换一张图片。'
  } catch {
    error.value = '裁剪失败，调整图片后可以重试。'
  } finally { exporting.value = false }
}

function cancel() {
  if (!working.value) emit('cancel')
}
</script>

<template>
  <dialog ref="dialog" class="crop-dialog" aria-label="裁剪头像" @cancel.prevent="cancel">
    <header class="crop-heading">
      <h2>裁剪头像</h2>
      <p>拖动图片调整位置，用滚轮、双指或滑块缩放。</p>
    </header>
    <div class="crop-layout">
      <div class="crop-stage" :class="{ locked: working }">
        <img ref="image" :src="source" alt="待裁剪的头像" @error="cannotRead">
      </div>
      <div class="crop-preview">
        <div ref="preview" class="preview-circle" role="img" aria-label="圆形头像预览"></div>
        <span>头像预览</span>
      </div>
    </div>
    <div class="crop-zoom">
      <button type="button" aria-label="缩小" :disabled="!ready || working || zoom <= 1.005" @click="setZoom(zoom - .2)">−</button>
      <input aria-label="缩放" type="range" min="1" :max="zoomLimit" step=".01" :value="zoom" :disabled="!ready || working"
        @input="setZoom(Number(($event.target as HTMLInputElement).value))">
      <button type="button" aria-label="放大" :disabled="!ready || working || zoom >= zoomLimit - .005" @click="setZoom(zoom + .2)">＋</button>
    </div>
    <div v-if="busy" class="crop-upload" role="status">
      <label>{{ progress < 100 ? '正在上传 ' + progress + '%' : '正在保存头像…' }}
        <progress :value="progress" max="100"></progress>
      </label>
    </div>
    <p v-else-if="exporting" role="status" class="crop-message">正在生成头像…</p>
    <p v-else-if="error || uploadError" role="alert" class="crop-message crop-error">{{ error || uploadError }}</p>
    <footer class="crop-actions">
      <button type="button" :disabled="working" @click="cancel">取消</button>
      <button type="button" :disabled="!ready || working" @click="reset">重置</button>
      <button class="crop-confirm" type="button" :disabled="!ready || working" @click="save">
        {{ uploadError ? '重新上传' : '确认裁剪并上传' }}
      </button>
    </footer>
  </dialog>
</template>

<style scoped lang="scss">
.crop-dialog {
  box-sizing:border-box; width:min(95vw, 38rem); max-height:94dvh; overflow:auto;
  padding:clamp(.85rem, 3vw, 1.45rem); color:#30271d;
  border:1px solid #a28353; border-radius:.7rem; background:#f4e6c9;
  box-shadow:0 .75rem 2.5rem #110d0970;
  &::backdrop { background:#171711bb; }
}
.crop-heading h2 { margin:0; font-size:1.35rem; color:#213d32; }
.crop-heading p { margin:.35rem 0 .85rem; color:#695037; font-size:.87rem; }
.crop-layout { display:grid; grid-template-columns:minmax(0, 1fr) 6rem; gap:clamp(.55rem, 2vw, 1rem); align-items:center; }
.crop-stage {
  min-width:0; height:clamp(10rem, 52dvh, 22rem); position:relative;
  overflow:hidden; background:#282620; border-radius:.4rem; touch-action:none;
  > img { display:block; max-width:100%; max-height:100%; margin:auto; }
  &.locked { pointer-events:none; }
  :deep(.cropper-modal) { background:#141811; opacity:.65; }
  :deep(.cropper-view-box) { outline:1px solid #efd398; outline-color:#efd398; }
  :deep(.cropper-face) { opacity:0; }
}
.crop-preview { display:grid; gap:.45rem; justify-items:center; color:#695037; font-size:.77rem; }
.preview-circle {
  width:5.3rem; height:5.3rem; border:1px solid #9b7c4e; overflow:hidden;
  border-radius:50%; background:#e5d3ab; box-shadow:0 .15rem .5rem #3929081f;
  :deep(img) { max-width:none; max-height:none; }
}
.crop-zoom { display:flex; gap:.65rem; align-items:center; margin-top:.8rem; }
.crop-zoom input { flex:1; min-width:0; accent-color:#284538; }
.crop-zoom button { width:2.35rem; padding:0; font-size:1.1rem; }
.crop-actions { display:flex; flex-wrap:wrap; gap:.46rem; justify-content:flex-end; margin-top:.9rem; }
button {
  min-height:2.35rem; border:1px solid #a68658; border-radius:.34rem; background:#faf1dc;
  color:#284538; padding:.28rem .64rem; font:inherit; cursor:pointer;
  &:disabled { opacity:.5; cursor:default; }
  &:focus-visible { outline:2px solid #456e56; outline-offset:2px; }
}
.crop-confirm { background:#284538; border-color:#284538; color:#fff3d6; font-weight:600; }
.crop-upload, .crop-message { margin:.65rem 0 0; font-size:.86rem; }
.crop-upload progress { display:block; width:100%; margin-top:.25rem; accent-color:#284538; }
.crop-error { color:#7e3024; }
@media (max-width:450px) {
  .crop-layout { grid-template-columns:minmax(0, 1fr); }
  .crop-stage { height:clamp(10rem, 45dvh, 18rem); }
  .crop-preview { display:flex; align-items:center; justify-content:center; }
  .preview-circle { width:3.2rem; height:3.2rem; }
}
</style>
