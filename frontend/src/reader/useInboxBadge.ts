import { onScopeDispose, readonly, ref, watch } from 'vue'
import { getInboxUnread } from '../api/personal'
import { useAccountStore } from '../stores/account'

const count = ref(0)
export const inboxUnread = readonly(count)
let revision = 0

export function updateInboxBadge(unread: number) {
  revision++
  count.value = unread
}

export function useInboxBadge() {
  const account = useAccountStore()
  let pending: AbortController | undefined
  let timer: number | undefined
  watch(() => account.profile?.id, user => {
    pending?.abort()
    updateInboxBadge(0)
    window.clearInterval(timer)
    if (!user) return
    const check = async () => {
      if (document.hidden) return
      pending?.abort()
      const request = new AbortController()
      const current = revision
      pending = request
      try {
        const unread = await getInboxUnread(request.signal)
        if (!request.signal.aborted && revision === current && account.profile?.id === user) updateInboxBadge(unread)
      } catch {
        // The next poll retries without interrupting the current page.
      }
    }
    void check()
    timer = window.setInterval(check, 45000)
  }, { immediate: true })
  onScopeDispose(() => { pending?.abort(); window.clearInterval(timer) })
  void account.restore()
}
