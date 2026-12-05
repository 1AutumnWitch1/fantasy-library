package com.fantasylibrary.android.ui.screens.community

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fantasylibrary.android.data.network.MediaUrls
import com.fantasylibrary.android.data.network.PostDto
import com.fantasylibrary.android.data.network.Topic
import com.fantasylibrary.android.ui.components.*
import com.fantasylibrary.android.ui.theme.BrassBright

@Composable
fun CommunityScreen(viewModel: CommunityViewModel, cleartext: Boolean, onBack: () -> Unit, onPost: (Long) -> Unit,
    onCompose: () -> Unit, onSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val grid = rememberLazyStaggeredGridState()
    val failure = state.error
    ScrollRoom("社区", onBack, compact = true, actions = {
        TextButton(onClick = onCompose, colors = ButtonDefaults.textButtonColors(contentColor = BrassBright)) { Text("撰写手稿") }
    }) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val columns = when {
                maxWidth >= 920.dp -> 4
                maxWidth >= 600.dp -> 3
                else -> 2
            }
            Column(Modifier.widthIn(max = 1040.dp).fillMaxSize()) {
                Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ArchiveFilter("最新", !state.hot) { viewModel.select(state.topic, false) }
                    ArchiveFilter("热门", state.hot) { viewModel.select(state.topic, true) }
                }
                HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = PageLine.copy(alpha = .3f))
                LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { ArchiveFilter("全部话题", state.topic == null) { viewModel.select(null, state.hot) } }
                    items(Topic.entries, key = { it.name }) { topic ->
                        ArchiveFilter(topic.label, state.topic == topic) { viewModel.select(topic, state.hot) }
                    }
                }
                LazyVerticalStaggeredGrid(StaggeredGridCells.Fixed(columns), Modifier.fillMaxSize(),
                    state = grid, contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 16.dp),
                    verticalItemSpacing = 10.dp, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    item(span = StaggeredGridItemSpan.FullLine) { ArchiveHeading("讨论档案") }
                    items(state.items, key = { it.id }) { post ->
                        ArchivePostPreview(post, state.base, cleartext) { onPost(post.id) }
                    }
                    if (state.items.isEmpty() || state.more || state.error != null) item(span = StaggeredGridItemSpan.FullLine) {
                        when {
                            state.busy -> PageStatus("正在翻阅手稿…", busy = true)
                            state.base.isBlank() -> PageStatus("填写服务器地址即可浏览社区。", actionLabel = "连接设置", action = onSettings)
                            failure != null -> PageStatus(failure.readerMessage(), action = { viewModel.load(state.items.isEmpty()) })
                            state.items.isEmpty() -> PageStatus("这个话题还没有手稿。")
                            else -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                PageButton("加载更多手稿", { viewModel.load(false) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PostPreview(post: PostDto, base: String, cleartext: Boolean, onClick: () -> Unit) {
    val own = currentReader(base, post.authorId)
    val name = own?.displayName ?: post.authorName
    val avatar = if (own != null) own.avatarKey else post.avatarKey
    PaperTile(Modifier.fillMaxWidth(), onClick) {
        if (!post.previewImage.isNullOrBlank()) {
            CoverArt(communityImage(post.previewImage, base, cleartext), null,
                Modifier.fillMaxWidth().aspectRatio(if (post.id % 2L == 0L) 1.05f else .86f), "❖")
        }
        Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(Topic.entries.find { it.name == post.topic }?.label.orEmpty(), color = PageMuted, style = MaterialTheme.typography.labelSmall)
            Text(post.title, color = PageInk, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            if (post.previewImage.isNullOrBlank()) Text(post.body, color = PageMuted, maxLines = 3, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                ReaderAvatar(avatar, base, cleartext, name, Modifier.size(23.dp))
                Text(name, Modifier.weight(1f), color = PageInk, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall)
                Text("♡ ${post.likeCount}", color = PageMuted, style = MaterialTheme.typography.labelSmall)
            }
            Text("${post.commentCount} 评论 · ${post.viewCount} 浏览", color = PageMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
internal fun ArchivePostPreview(
    post: PostDto, base: String, cleartext: Boolean, horizontal: Boolean = false, onClick: () -> Unit,
) {
    val own = currentReader(base, post.authorId)
    val name = own?.displayName ?: post.authorName
    val avatar = if (own != null) own.avatarKey else post.avatarKey
    ArchiveCard(Modifier.fillMaxWidth(), onClick) {
        val content: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Topic.entries.find { it.name == post.topic }?.label?.let {
                    Text(it, color = PageAccent, style = MaterialTheme.typography.bodySmall)
                }
                Text(post.title, color = PageInk, style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (post.previewImage.isNullOrBlank()) {
                    Text(post.body, color = PageInk, style = MaterialTheme.typography.bodySmall,
                        maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    ReaderAvatar(avatar, base, cleartext, name, Modifier.size(22.dp))
                    Text(name, Modifier.weight(1f), color = PageMuted, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    Text("♡ ${post.likeCount}", color = PageMuted, style = MaterialTheme.typography.bodySmall)
                }
                Text("${post.commentCount} 评论 · ${post.viewCount} 浏览", color = PageMuted,
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp))
            }
        }
        val image = post.previewImage?.takeIf { it.isNotBlank() }?.let { communityImage(it, base, cleartext) }
        if (horizontal && image != null) {
            Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically) {
                CoverArt(image, null, Modifier.width(82.dp).aspectRatio(1f).clip(RoundedCornerShape(7.dp)), "❖")
                content(Modifier.weight(1f))
            }
        } else {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                if (image != null) CoverArt(image, null, Modifier.fillMaxWidth().aspectRatio(1.2f)
                    .clip(RoundedCornerShape(7.dp)), "❖")
                content(Modifier.fillMaxWidth())
            }
        }
    }
}

fun communityImage(key: String, base: String, cleartext: Boolean) =
    MediaUrls.resolve("/api/community/media/" + android.net.Uri.encode(key), base, cleartext)
