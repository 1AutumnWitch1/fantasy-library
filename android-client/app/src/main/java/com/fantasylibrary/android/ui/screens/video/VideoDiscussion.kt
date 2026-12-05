package com.fantasylibrary.android.ui.screens.video

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fantasylibrary.android.data.network.ScreeningCommentDto
import com.fantasylibrary.android.data.network.MentionUserDto
import com.fantasylibrary.android.ui.components.*

@Composable
fun VideoDiscussion(viewModel: VideoDiscussionViewModel, state: VideoDiscussionViewModel.State,
    work: Long, base: String, cleartext: Boolean, signedIn: Boolean, list: LazyListState, onLogin: () -> Unit,
    game: Boolean = false, target: Long? = null, avatarKey: String? = null, displayName: String = "",
) {
    val targeted = state.targeted
    LaunchedEffect(target, targeted?.id) {
        if (target == null || targeted == null) return@LaunchedEffect
        val index = state.threads.indexOfFirst { it.comment.id == (targeted.rootId ?: targeted.id) }
        if (index >= 0) list.scrollToItem(index + 1)
    }
    WorkDiscussion(viewModel, state, work, base, cleartext, signedIn, onLogin, game, avatarKey, displayName, target) { comments, composer ->
        Column(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp), content = comments)
            composer()
        }
    }
}

@Composable
fun WorkDiscussion(
    viewModel: VideoDiscussionViewModel, state: VideoDiscussionViewModel.State,
    work: Long, base: String, cleartext: Boolean, signedIn: Boolean, onLogin: () -> Unit,
    game: Boolean = false, avatarKey: String? = null, displayName: String = "", target: Long? = null,
    content: @Composable (LazyListScope.() -> Unit, @Composable () -> Unit) -> Unit,
) {
    var editor by rememberSaveable(work) { mutableStateOf(false) }
    var parent by rememberSaveable(work) { mutableStateOf<Long?>(null) }
    var replyName by rememberSaveable(work) { mutableStateOf("") }
    var draft by rememberSaveable(work) { mutableStateOf("") }
    var mentions by remember(work) { mutableStateOf<List<MentionUserDto>>(emptyList()) }
    var opened by rememberSaveable(work, target) { mutableStateOf(false) }
    val reader = currentReader(base)
    val identity = reader?.let { it.displayName to it.avatarKey }
    LaunchedEffect(base, work, signedIn, game, target, identity) {
        viewModel.load(base, work, signedIn, if (game) "GAME" else "ANIME", target, identity)
    }

    val reply: (ScreeningCommentDto?) -> Unit = { target ->
        if (!signedIn) onLogin()
        else {
            viewModel.clearError()
            parent = target?.id
            replyName = target?.authorName.orEmpty()
            editor = true
        }
    }
    LaunchedEffect(state.targeted?.id, signedIn) {
        val selected = state.targeted
        if (signedIn && !opened && selected != null) {
            opened = true
            reply(selected)
        }
    }
    val like: (ScreeningCommentDto) -> Unit = { if (signedIn) viewModel.like(it) else onLogin() }

    val comments: LazyListScope.() -> Unit = {
        item {
            val count = state.total?.let { " · $it" }.orEmpty()
            ArchiveHeading(if (game) "游戏评论$count" else "番剧评论$count",
                if (game) "最新" else "最新 · 同一番剧各集共享评论")
            if (state.targetMissing) PageStatus("这条评论已删除或暂不可用。")
        }
        items(state.threads, key = { it.comment.id }) { thread ->
            val root = thread.comment.id
            val loaded = state.replies[root]
            val replies = loaded?.items?.takeIf { it.isNotEmpty() } ?: thread.replies
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CommentLine(thread.comment, base, cleartext, thread.comment.id in state.likesPending, reply, like, state.targeted?.id == thread.comment.id)
                if (replies.isNotEmpty() || thread.comment.replyCount > 0) {
                    Column(Modifier.padding(start = 39.dp).fillMaxWidth()
                        .background(PageCard, RoundedCornerShape(8.dp)).padding(8.dp)) {
                        replies.forEach { comment ->
                            CommentLine(comment, base, cleartext, comment.id in state.likesPending, reply, like, state.targeted?.id == comment.id)
                        }
                        if (loaded?.loading == true) Text("正在加载回复…", color = PageMuted)
                        else if (loaded?.error != null) PageButton("重试读取回复", { viewModel.moreReplies(root) })
                        else if (loaded?.more == true || (loaded == null && thread.comment.replyCount > replies.size)) {
                            PageButton("查看回复 · ${thread.comment.replyCount}", { viewModel.moreReplies(root) })
                        }
                    }
                }
                HorizontalDivider(color = PageLine.copy(alpha = .34f))
            }
        }
        if (state.error != null) item { PageStatus(state.error.readerMessage(), action = viewModel::loadPage) }
        else if (state.loading) item { PageStatus("正在翻阅评论…", busy = true) }
        else if (state.total == 0L) item { PageStatus("暂时没有评论。") }
        else if (state.page > 0 && state.more) item { PageButton("加载更多评论", viewModel::loadPage) }
        if (!editor && state.writeError != null) item { PageStatus(state.writeError.readerMessage()) }
    }
    val hint = if (game) "写下你的评论……" else "写下你的评论"
    content(comments) {
        if (game) HorizontalDivider(color = PageLine.copy(alpha = .38f))
        Row(Modifier.fillMaxWidth().background(PageCard).padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (signedIn && (reader != null || avatarKey != null)) {
                ReaderAvatar(if (reader != null) reader.avatarKey else avatarKey, base, cleartext,
                    reader?.displayName ?: displayName, Modifier.size(34.dp))
                Spacer(Modifier.width(8.dp))
            }
            Surface(onClick = { reply(null) }, modifier = Modifier.weight(1f).padding(vertical = 5.dp),
                color = PagePaper, border = BorderStroke(1.dp, if (game) PageLine.copy(alpha = .64f) else PageLine),
                shape = RoundedCornerShape(24.dp)) {
                Box(Modifier.heightIn(min = 46.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                    Text(if (signedIn) hint else "登录后发表评论", color = PageMuted,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

    if (editor && signedIn) {
        CommentDraftDialog(
            title = if (replyName.isBlank()) "发表评论" else "回复 $replyName",
            body = draft, change = { draft = it }, mentions = mentions, updateMentions = { mentions = it },
            repo = viewModel.repository, base = base, sending = state.sending, error = state.writeError?.readerMessage(),
            onSend = { viewModel.post(draft, parent, mentions.map { it.id }) { draft = ""; mentions = emptyList(); editor = false } },
            onDismiss = { editor = false },
        )
    }
}

@Composable
private fun CommentLine(comment: ScreeningCommentDto, base: String, cleartext: Boolean, pending: Boolean,
    onReply: (ScreeningCommentDto) -> Unit, onLike: (ScreeningCommentDto) -> Unit, highlighted: Boolean,
) {
    Column(Modifier.fillMaxWidth().highlightComment(highlighted).padding(horizontal = 5.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        val name = comment.authorName.orEmpty()
        CommentAuthor(name.ifBlank { if (comment.removed) "已移除的评论" else "馆内读者" },
            comment.avatarKey, base, cleartext, enabled = !comment.removed)
        Column(Modifier.padding(start = 36.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            comment.replyTo?.takeIf { it.isNotBlank() }?.let {
                Text("回复 $it", color = PageMuted, style = MaterialTheme.typography.labelSmall)
            }
            MentionText(comment.body ?: "该评论已移除。", comment.mentions)
            Text(comment.createdAt.take(16).replace('T', ' '), color = PageMuted, style = MaterialTheme.typography.labelSmall)
            if (!comment.removed) Row(verticalAlignment = Alignment.CenterVertically) {
                PageButton("回复", { onReply(comment) })
                Spacer(Modifier.weight(1f))
                PageButton((if (comment.liked) "已赞 · " else "点赞 · ") + comment.likeCount, { onLike(comment) }, enabled = !pending)
            }
        }
    }
}
