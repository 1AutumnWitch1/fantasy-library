package com.fantasylibrary.android.ui.screens.detail

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fantasylibrary.android.data.network.*
import com.fantasylibrary.android.ui.screens.video.VideoDiscussionViewModel
import com.fantasylibrary.android.ui.screens.video.WorkDiscussion
import com.fantasylibrary.android.ui.screens.video.VideoDiscussion
import androidx.compose.foundation.lazy.rememberLazyListState
import com.fantasylibrary.android.ui.screens.video.formatClock
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import com.fantasylibrary.android.di.AppContainer
import com.fantasylibrary.android.ui.components.*
import com.fantasylibrary.android.ui.screens.catalog.CatalogMapper
import com.fantasylibrary.android.ui.theme.InkGreen

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkDetailScreen(viewModel: WorkDetailViewModel, container: AppContainer, onBack: () -> Unit, onLogin: () -> Unit,
    onPlayAnime: (Long) -> Unit, profile: ProfileDto?, initialComment: Long? = null, openDiscussion: Boolean = false,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val detail = state.detail
    val failure = state.error
    val session by container.authRepository.session.collectAsStateWithLifecycle()
    var discussionOnly by rememberSaveable(openDiscussion) { mutableStateOf(openDiscussion) }
    val heading = if (discussionOnly) detail?.work?.title ?: "作品评论" else if (detail?.work?.type == "GAME") "游戏档案" else "作品档案"
    ScrollRoom(heading, onBack, backLabel = "返回", compact = true, actions = {
        if (discussionOnly) androidx.compose.material3.TextButton(onClick = { discussionOnly = false }) {
            Text("档案", color = com.fantasylibrary.android.ui.theme.BrassBright)
        }
    }) {
        when {
            state.loading -> PageStatus("正在取出作品档案…", busy = true)
            failure != null -> PageStatus(failure.readerMessage(), action = viewModel::retry)
            detail == null -> PageStatus("没有找到这部作品。")
            else -> {
                val work = detail.work
                var revision by remember(work.id) { mutableIntStateOf(0) }
                var showAll by rememberSaveable(work.id) { mutableStateOf(false) }
                var progress by remember(work.id, session.username) { mutableStateOf<Outcome<ViewingProgressDto>?>(null) }
                var stats by remember(work.id) { mutableStateOf<PlaybackStatsDto?>(null) }
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { revision++ }
                LaunchedEffect(work.id, state.baseUrl, revision) {
                    if (state.isAnime) {
                        stats = (container.readerRepository.playbackStats(state.baseUrl, work.id) as? Outcome.Ok)?.value
                    }
                }
                LaunchedEffect(work.id, state.baseUrl, session.username, revision) {
                    if (state.isAnime && session.signedIn) progress = container.viewingSync.progress(state.baseUrl, work.id)
                }
                val viewing = (progress as? Outcome.Ok)?.value
                val latest = if (session.signedIn) viewing?.latest else container.viewingSync.localProgress(state.baseUrl, work.id)
                val resume = latest != null && !latest.completed && state.episodes.any {
                    it.edition == "EPISODE" && it.number == latest.episodeNo && it.sources.isNotEmpty()
                }
                val playLabel = if (resume) "继续观看" else if (latest == null) "开始观看" else "观看分集"
                val dossier: LazyListScope.() -> Unit = {
                    item {
                        ArchiveCard(Modifier.fillMaxWidth(), prominent = true) {
                            BoxWithConstraints(Modifier.fillMaxWidth().padding(12.dp)) {
                                val coverWidth = (maxWidth * .34f).coerceIn(76.dp, 144.dp)
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    CoverArt(state.cover, work.cover?.altText,
                                        Modifier.width(coverWidth).aspectRatio(.75f).clip(RoundedCornerShape(8.dp)),
                                        contentScale = ContentScale.Fit)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        work.category?.name?.takeIf { it.isNotBlank() }?.let {
                                            Text(it, color = InkGreen, style = MaterialTheme.typography.labelMedium)
                                        }
                                        val titleStyle = if (state.isAnime) MaterialTheme.typography.headlineSmall
                                            else MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, lineHeight = 24.sp)
                                        Text(work.title, color = PageInk, style = titleStyle, fontWeight = FontWeight.SemiBold)
                                        val metadata = listOfNotNull(
                                            work.releaseDate,
                                            detail.anime?.studio?.takeIf { it.isNotBlank() && it != "未知" },
                                            detail.anime?.episodeCount?.let { "$it 集" },
                                            CatalogMapper.airingLabel(detail.anime?.airingStatus).takeIf { it.isNotBlank() },
                                            detail.game?.developer?.takeIf { it.isNotBlank() },
                                            detail.game?.ageRating?.takeIf { it.isNotBlank() },
                                            detail.game?.platforms?.joinToString(" / ") { it.name }?.takeIf { it.isNotBlank() },
                                        )
                                        if (metadata.isNotEmpty()) {
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                metadata.forEach { ArchiveLabel(it) }
                                            }
                                        }
                                        stats?.let {
                                            Text("${it.followers} 人追番 · ${it.plays} 次播放", color = PageMuted,
                                                style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                            Box(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 9.dp)) {
                                CollectionActions(container, state.baseUrl, work.id, state.isAnime, onLogin,
                                    playLabel = playLabel.takeIf { state.isAnime }, onPlay = { onPlayAnime(work.id) },
                                    onChanged = { revision++ })
                            }
                        }
                    }
                    if (detail.tags.isNotEmpty()) item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            detail.tags.forEach { ArchiveLabel(it.name) }
                        }
                    }
                    work.summary?.takeIf { it.isNotBlank() }?.let { summary ->
                        item {
                            var overflow by remember(summary) { mutableStateOf(false) }
                            ArchiveCard(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    ArchiveHeading("作品简介")
                                    Text(summary, color = PageInk, style = MaterialTheme.typography.bodyMedium,
                                        maxLines = if (showAll) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                                        onTextLayout = { if (!showAll) overflow = it.hasVisualOverflow })
                                    if (overflow || showAll) PageButton(if (showAll) "收起简介" else "展开简介", { showAll = !showAll })
                                }
                            }
                        }
                    }
                    if (state.isAnime) item {
                        ArchiveCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ArchiveHeading("我的观看记录")
                                val recorded = when {
                                    !session.signedIn -> "登录后可在设备间同步观看记录"
                                    progress is Outcome.Err -> "暂时无法读取观看进度"
                                    viewing == null -> "正在读取观看记录…"
                                    latest == null -> "尚未观看"
                                    else -> {
                                        val complete = detail.anime?.episodeCount?.let { viewing.completedEpisodes >= it } == true
                                        val active = if (complete) "已看完" else if (!latest.completed) "正在观看第 ${latest.episodeNo} 集" else null
                                        listOfNotNull("已看 ${viewing.completedEpisodes} 集", active).joinToString(" · ")
                                    }
                            }
                            Text(recorded, color = PageMuted, style = MaterialTheme.typography.bodyMedium)
                            if (latest != null && session.signedIn) {
                                val date = runCatching {
                                    OffsetDateTime.parse(latest.updatedAt).atZoneSameInstant(ZoneId.systemDefault())
                                        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                                }.getOrDefault(latest.updatedAt)
                                Text("最近观看 · 第 ${latest.episodeNo} 集 · ${formatClock(latest.positionMs)}",
                                    color = PageMuted, style = MaterialTheme.typography.bodySmall)
                                Text(date, color = PageMuted, style = MaterialTheme.typography.labelSmall)
                            }
                            if (progress is Outcome.Err) PageButton("重试", { revision++ })
                            }
                        }
                    }
                    if (!state.isAnime) item { DownloadActions(container, state.baseUrl, work.id) }
                    val gallery = state.gallery.filter { it.ok }.distinctBy { it.resolved }
                    if (gallery.isNotEmpty()) item {
                        ArchiveCard(Modifier.fillMaxWidth()) {
                            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                                val pictureWidth = if (gallery.size == 1) maxWidth.coerceAtMost(520.dp)
                                    else (maxWidth * .86f).coerceAtMost(360.dp)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ArchiveHeading("馆藏插图")
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(gallery, key = { it.resolved.orEmpty() }) { image ->
                                            CoverArt(image, "馆藏插图", Modifier.width(pictureWidth).aspectRatio(1.78f)
                                                .clip(RoundedCornerShape(7.dp)))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                val discussion: VideoDiscussionViewModel = viewModel(factory = VideoDiscussionViewModel.factory(container))
                val comments by discussion.state.collectAsStateWithLifecycle()
                val discussionState = comments.takeIf { it.workId == work.id } ?: VideoDiscussionViewModel.State()
                if (discussionOnly) {
                    VideoDiscussion(discussion, discussionState, work.id, state.baseUrl, container.apiClient.allowCleartext,
                        session.signedIn, rememberLazyListState(), onLogin, game = detail.game != null, target = initialComment,
                        avatarKey = profile?.avatarKey, displayName = session.displayName)
                } else {
                    WorkDiscussion(discussion, discussionState,
                        work.id, state.baseUrl, container.apiClient.allowCleartext, session.signedIn, onLogin,
                        game = detail.game != null, avatarKey = profile?.avatarKey, displayName = session.displayName,
                    ) { commentItems, composer ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            Column(Modifier.widthIn(max = 820.dp).fillMaxSize()) {
                                LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
                                    dossier()
                                    commentItems()
                                }
                                composer()
                            }
                        }
                    }
                }
            }
        }
    }
}
