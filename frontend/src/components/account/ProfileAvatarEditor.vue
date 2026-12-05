<script setup lang="ts">
import { defineAsyncComponent, ref, shallowRef } from 'vue'
import { accountError, needsLogin } from '../../api/account'
import { useAccountStore } from '../../stores/account'
import AuthorAvatar from '../community/AuthorAvatar.vue'

const AvatarCropDialog = defineAsyncComponent(() => import('./AvatarCropDialog.vue'))

const account = useAccountStore()
const upload = ref<HTMLInputElement | null>(null)
const chosen = shallowRef<File | null>(null)
const busy = ref(false)
const progress = ref(0)
const error = ref('')
const notice = ref('')

function cancelCrop() {
  chosen.value = null
  error.value = ''
}

function selectFile(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  error.value = ''
  notice.value = ''
  if (!file.size || !['image/png', 'image/jpeg'].includes(file.type)) {
    error.value = '请选择有效的 JPG、JPEG 或 PNG 图片。'
    return
  }
  chosen.value = file
}

async function save(file: File | null) {
  if (busy.value) return
  busy.value = true
  progress.value = 0
  error.value = ''
  notice.value = ''
  try {
    await account.saveAvatar(file, percent => { progress.value = percent })
    chosen.value = null
    notice.value = file ? '头像已保存。' : '已恢复默认头像。'
  } catch (reason) {
    if (needsLogin(reason)) account.signedOut()
    error.value = accountError(reason)
  } finally { busy.value = false }
}
</script>

<template>
  <section class="avatar-editor" aria-label="头像设置">
    <AuthorAvatar :avatar-key="account.profile?.avatarKey" />
    <div class="avatar-controls">
      <div class="avatar-actions">
        <input ref="upload" type="file" accept=".jpg,.jpeg,.png,image/jpeg,image/png" hidden @change="selectFile">
        <button type="button" :disabled="busy || !!chosen" @click="upload?.click()">选择头像</button>
        <button v-if="account.profile?.avatarKey" type="button" :disabled="busy || !!chosen" @click="save(null)">移除头像</button>
      </div>
      <p v-if="error && !chosen" role="alert" class="avatar-error">{{ error }}</p>
      <p v-else-if="notice" role="status">{{ notice }}</p>
      <p v-else>支持 JPG、JPEG 和 PNG</p>
    </div>
  </section>
  <AvatarCropDialog v-if="chosen" :file="chosen" :busy="busy" :progress="progress" :upload-error="error"
    @cancel="cancelCrop" @upload="save" />
</template>

<style scoped lang="scss">
.avatar-editor {
  --author-avatar-size: clamp(2.65rem, 5.7vw, 3.65rem);
  display: flex; align-items: center; gap: .65rem; padding-block: 0 .7rem; margin-bottom: .75rem;
  border-bottom: 1px solid #95754d75;
}
.avatar-controls { min-width: 0; }
.avatar-actions { display: flex; flex-wrap: wrap; align-items: center; gap: .2rem .42rem; }
button {
  border: 1px solid #9c7747; color: #315044; background: #fff0c670;
  padding: .22rem .41rem; border-radius: .18rem; font: inherit; font-size: .84rem; font-weight: 600; cursor: pointer;
  &:disabled { opacity: .55; cursor: wait; }
  &:focus-visible { outline: 2px solid #496851; outline-offset: 2px; }
}
p { font-size: .77rem; color:#624731; margin: .25rem 0 0; }
.avatar-error { color:#773027; }
</style>
