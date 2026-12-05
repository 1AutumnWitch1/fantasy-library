package com.fantasylibrary.android.ui.screens.community

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fantasylibrary.android.data.network.*
import com.fantasylibrary.android.di.AppContainer
import com.fantasylibrary.android.ui.components.*
import kotlinx.coroutines.launch

@Composable
fun PostScreen(id: Long, container: AppContainer, onBack: () -> Unit, onLogin: () -> Unit, onWork: (Long) -> Unit, targetId: Long? = null) {
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = null)
    val session by container.authRepository.session.collectAsStateWithLifecycle()
    val base = settings?.baseUrl.orEmpty()
    val cleartext = container.apiClient.allowCleartext
    val repo = container.readerRepository
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    var viewed by rememberSaveable(id) { mutableStateOf(false) }
    var detail by remember(base, id) { mutableStateOf<Outcome<PostDetailDto>?>(null) }
    var comments by remember(base, id) { mutableStateOf<List<CommentDto>>(emptyList()) }
    var nextPage by remember(base, id) { mutableIntStateOf(1) }
    var more by remember(base, id) { mutableStateOf(false) }
    var commentError by remember(base, id) { mutableStateOf<String?>(null) }
    var reaction by remember(base, id, session.signedIn) { mutableStateOf<ReactionDto?>(null) }
    var text by rememberSaveable(id) { mutableStateOf("") }
    var mentions by remember(id) { mutableStateOf<List<MentionUserDto>>(emptyList()) }
    var editor by rememberSaveable(id) { mutableStateOf(false) }
    var openedTarget by rememberSaveable(id, targetId) { mutableStateOf(false) }
    var highlighted by remember(id) { mutableStateOf<Long?>(null) }
    var targetMissing by remember(id, targetId) { mutableStateOf(false) }
    val list = rememberLazyListState()
    var replyTo by remember { mutableStateOf<CommentDto?>(null) }
    var writing by remember { mutableStateOf(false) }
    var paging by remember { mutableStateOf(false) }

    suspend fun loadComments(page: Int, replace: Boolean = page == 1) {
        commentError = null
        when (val result = repo.comments(base, id, page)) {
            is Outcome.Ok -> {
                comments = if (replace) result.value.items else (comments + result.value.items).distinctBy { it.id }
                nextPage = page + 1
                more = page < result.value.totalPages
            }
            is Outcome.Err -> commentError = result.failure.readerMessage()
        }
    }

    LaunchedEffect(base, id, reload) {
        if (base.isBlank()) return@LaunchedEffect
        detail = repo.post(base, id, !viewed)
        if (detail is Outcome.Ok) {
            viewed = true
            val target = targetId?.let { (repo.commentLocation(base, id, it) as? Outcome.Ok)?.value }
            loadComments(target?.page ?: 1, replace = true)
            val located = comments.firstOrNull { it.id == targetId }
            if (targetId != null && located == null && commentError == null) targetMissing = true
            highlighted = located?.id
        }
    }
    LaunchedEffect(highlighted, session.signedIn) {
        val post = (detail as? Outcome.Ok)?.value ?: return@LaunchedEffect
        val target = comments.indexOfFirst { it.id == highlighted }
        if (target < 0) return@LaunchedEffect
        val headers = 3 + post.images.distinct().size + if (post.post.workId == null) 0 else 1
        list.scrollToItem(headers + target)
        if (session.signedIn && !openedTarget && highlighted == targetId) {
            openedTarget = true
            replyTo = comments[target]
            editor = true
        }
    }
    LaunchedEffect(base, id, session.signedIn, reload) {
        if (base.isNotBlank() && session.signedIn) {
            reaction = (repo.postReaction(base, id) as? Outcome.Ok)?.value
        }
    }

    ScrollRoom("讨论手稿", onBack, backLabel = "返回") {
        val post = (detail as? Outcome.Ok)?.value
        when {
            post == null && detail is Outcome.Err -> PageStatus((detail as Outcome.Err).failure.readerMessage(), action = { reload++ })
            post == null && settings != null && base.isBlank() -> PageStatus("请先填写服务器地址。")
            post == null -> PageStatus("正在打开手稿…", busy = true)
            else -> LazyColumn(Modifier.fillMaxSize().imePadding(), state = list, contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp)) {
                item {
                    ScrollHeading(post.post.title)
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        CommentAuthor(post.post.authorName, post.post.avatarKey, base, cleartext, authorId = post.post.authorId)
                        Text(post.post.createdAt.take(16).replace('T', ' '), color = PageMuted,
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
                item { MentionText(post.post.body, post.post.mentions, MaterialTheme.typography.bodyLarge) }
                items(post.images.distinct(), key = { it }) { image ->
                    CoverArt(communityImage(image, base, cleartext), "帖子配图", Modifier.fillMaxWidth().aspectRatio(1.3f))
                }
                post.post.workId?.let { work -> item { PageButton("关联作品 · ${post.post.workTitle.orEmpty()}", { onWork(work) }) } }
                item {
                    PageButton(if (reaction?.liked == true) "已点赞 · ${reaction?.count}" else "点赞 · ${reaction?.count ?: post.post.likeCount}",
                        enabled = !writing, onClick = {
                            if (!session.signedIn) onLogin()
                            else {
                                writing = true
                                scope.launch {
                                    try {
                                        when (val result = repo.react(base, id, reaction?.liked != true)) {
                                            is Outcome.Ok -> reaction = result.value
                                            is Outcome.Err -> commentError = result.failure.readerMessage()
                                        }
                                    } finally { writing = false }
                                }
                            }
                        })
                    ArchiveHeading("评论", "${post.post.commentCount} 条 · 按时间排列")
                    if (targetMissing) PageStatus("该评论已删除或暂不可用。")
                    PageButton(if (session.signedIn) "写下你的评论" else "登录后发表评论", {
                        if (session.signedIn) { replyTo = null; editor = true } else onLogin()
                    })
                }
                if (comments.isEmpty() && commentError == null) item { PageStatus("暂无评论。") }
                items(comments, key = { it.id }) { comment ->
                    PaperTile(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().highlightComment(highlighted == comment.id)
                            .padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            CommentAuthor(comment.authorName, comment.avatarKey, base, cleartext, authorId = comment.authorId)
                            comment.replyTo?.let { Text("回复 $it", color = PageMuted, style = MaterialTheme.typography.labelSmall) }
                            MentionText(comment.body, comment.mentions)
                            Text(comment.createdAt.take(16).replace('T', ' '), color = PageMuted,
                                style = MaterialTheme.typography.labelSmall)
                            PageButton("回复", {
                                if (session.signedIn) { replyTo = comment; editor = true } else onLogin()
                            })
                        }
                    }
                }
                if (commentError != null) item { PageStatus(commentError.orEmpty()) }
                if (more || commentError != null) item {
                    PageButton(if (commentError == null) "更多评论" else "重新读取评论", enabled = !paging, onClick = {
                        paging = true
                        scope.launch { try { loadComments(if (comments.isEmpty()) 1 else nextPage) } finally { paging = false } }
                    })
                }
            }
        }
    }

    if (editor && session.signedIn) {
        CommentDraftDialog(
            title = replyTo?.let { "回复 ${it.authorName}" } ?: "发表评论",
            body = text, change = { text = it }, mentions = mentions, updateMentions = { mentions = it },
            repo = repo, base = base, sending = writing, error = commentError,
            onSend = {
                writing = true
                commentError = null
                scope.launch {
                    try {
                        when (val result = repo.comment(base, id, CommentDraft(text.trim(), replyTo?.id, mentions.map { it.id }))) {
                            is Outcome.Ok -> {
                                detail = (detail as? Outcome.Ok)?.value?.let { current ->
                                    Outcome.Ok(current.copy(post = current.post.copy(commentCount = current.post.commentCount + 1)))
                                }
                                text = ""
                                mentions = emptyList()
                                replyTo = null
                                editor = false
                                val target = (repo.commentLocation(base, id, result.value.id) as? Outcome.Ok)?.value
                                loadComments(target?.page ?: 1, replace = true)
                                highlighted = result.value.id
                            }
                            is Outcome.Err -> commentError = result.failure.readerMessage()
                        }
                    } finally { writing = false }
                }
            },
            onDismiss = { editor = false; commentError = null },
        )
    }
}
