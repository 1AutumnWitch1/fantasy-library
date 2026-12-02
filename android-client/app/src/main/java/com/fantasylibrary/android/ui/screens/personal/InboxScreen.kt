package com.fantasylibrary.android.ui.screens.personal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.fantasylibrary.android.data.network.*
import com.fantasylibrary.android.di.AppContainer
import com.fantasylibrary.android.ui.components.*
import com.fantasylibrary.android.ui.theme.InkGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class NoticeDestination(val work: Boolean, val id: Long, val comment: Long?)

fun NoticeDto.destination(): NoticeDestination? {
    if (!available || targetType == "SYSTEM") return null
    val work = targetType == "ANIME" || targetType == "GAME" || screeningWorkId != null
    val id = targetId ?: screeningWorkId ?: postId
    return id.takeIf { it > 0 }?.let { NoticeDestination(work, it, commentId) }
}

private fun NoticeDto.kindLabel() = when (kind) {
    "MENTION" -> "提到了你"
    "POST_COMMENT" -> "评论了你的手稿"
    "COMMENT_REPLY" -> "回复了你"
    "POST_LIKE" -> "赞了你的手稿"
    "COMMENT_LIKE" -> "赞了你的评论"
    "SYSTEM" -> "系统通知"
    else -> "馆内消息"
}

@Composable
fun InboxScreen(container: AppContainer, base: String, cleartext: Boolean,
    onOpen: (NoticeDestination) -> Unit, onUnread: (Long) -> Unit,
) {
    val repo = container.readerRepository
    var category by rememberSaveable(base) { mutableStateOf(InboxCategory.ALL) }
    var page by remember(base, category) { mutableIntStateOf(1) }
    var retry by remember(base, category) { mutableIntStateOf(0) }
    var notices by remember(base, category) { mutableStateOf<List<NoticeDto>>(emptyList()) }
    var more by remember(base, category) { mutableStateOf(false) }
    var unread by remember(base) { mutableLongStateOf(0) }
    var error by remember(base, category) { mutableStateOf<String?>(null) }
    var loading by remember(base, category) { mutableStateOf(true) }
    var writing by remember(base) { mutableStateOf(false) }
    val lock = remember(base) { Mutex() }
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    fun setUnread(count: Long) { unread = count; onUnread(count) }

    suspend fun fetch(number: Int, foreground: Boolean) {
        if (base.isBlank()) return
        lock.withLock {
            if (foreground) {
                loading = true
                error = null
            }
            try {
                when (val result = repo.inbox(base, number, category)) {
                    is Outcome.Ok -> {
                        val list = result.value.page.items
                        notices = if (number == 1) list else (notices + list).distinctBy { it.id }
                        more = number < result.value.page.totalPages
                        setUnread(result.value.unread)
                    }
                    is Outcome.Err -> if (foreground) error = result.failure.readerMessage()
                }
            } finally {
                if (foreground) loading = false
            }
        }
    }

    LaunchedEffect(base, category, page, retry) { fetch(page, true) }
    LaunchedEffect(base, category, page, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(25_000)
                if (page == 1) fetch(1, false)
                else lock.withLock { (repo.unread(base) as? Outcome.Ok)?.value?.let { setUnread(it.unread) } }
            }
        }
    }

    fun mark(id: Long?, destination: NoticeDestination? = null) {
        if (writing) return
        writing = true
        scope.launch {
            try {
                lock.withLock {
                    val result = if (id == null) repo.markAllRead(base) else repo.markRead(base, id)
                    when (result) {
                        is Outcome.Ok -> {
                            notices = notices.map { if (id == null || it.id == id) it.copy(read = true) else it }
                            setUnread(if (id == null) 0 else (unread - 1).coerceAtLeast(0))
                        }
                        is Outcome.Err -> error = result.failure.readerMessage()
                    }
                }
                if (destination != null) onOpen(destination)
            } finally { writing = false }
        }
    }

    Column(Modifier.fillMaxSize()) {
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(InboxCategory.entries, key = { it.name }) { item ->
                ArchiveFilter(item.label, category == item) { if (!writing) category = item }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            ArchiveLabel(if (unread > 0) "$unread 条未读" else "暂无未读")
            PageButton("全部标记已读", { mark(null) }, enabled = !writing && unread > 0)
        }
        key(category) {
            LazyColumn(Modifier.fillMaxSize(), state = rememberLazyListState(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(notices, key = { it.id }) { notice ->
                    val destination = notice.destination()
                    val open: (() -> Unit)? = destination?.let { route ->
                        { if (!writing) { if (notice.read) onOpen(route) else mark(notice.id, route) } }
                    }
                    ArchiveCard(Modifier.fillMaxWidth(), onClick = open, prominent = !notice.read) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            ReaderAvatar(notice.avatarKey, base, cleartext, notice.actorName, Modifier.size(36.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(notice.actorName + " · " + notice.kindLabel(), color = InkGreen,
                                    style = MaterialTheme.typography.labelMedium)
                                Text(notice.postTitle, color = PageInk, style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                notice.excerpt?.let { Text(it, color = PageInk, maxLines = 3, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall) }
                                Text(notice.createdAt.take(16).replace('T', ' ') + if (notice.read) " · 已读" else " · 未读",
                                    color = PageMuted, style = MaterialTheme.typography.labelSmall)
                                if (!notice.available) Text("原内容已不可用", color = PageMuted, style = MaterialTheme.typography.bodySmall)
                                if (!notice.read) PageButton("标记已读", { mark(notice.id) }, enabled = !writing)
                            }
                        }
                    }
                }
                when {
                    error != null -> item { PageStatus(error.orEmpty(), action = { retry++ }) }
                    loading -> item { PageStatus("正在读取消息…", busy = true) }
                    notices.isEmpty() -> item { PageStatus("此分类暂时没有消息。") }
                    more -> item { PageButton("加载更多", { page++ }) }
                }
            }
        }
    }
}
