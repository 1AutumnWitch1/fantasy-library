package com.fantasylibrary.android.ui.screens.recommendation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fantasylibrary.android.data.network.*
import com.fantasylibrary.android.di.AppContainer
import com.fantasylibrary.android.ui.components.*
import com.fantasylibrary.android.ui.screens.community.ArchivePostPreview
import com.fantasylibrary.android.ui.theme.InkGreen
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class RecommendationViewModel(private val container: AppContainer) : ViewModel() {
    data class State(val base: String = "", val feed: Outcome<FeedDto>? = null)
    private val _state = MutableStateFlow(State())
    val state = _state.asStateFlow()
    private val retry = MutableStateFlow(0)
    private val _type = MutableStateFlow<String?>(null)
    val type = _type.asStateFlow()

    fun selectType(type: String?) { _type.value = type }

    init {
        viewModelScope.launch {
            combine(
                container.settingsRepository.settings.map { it.baseUrl }.distinctUntilChanged(),
                container.authRepository.session.map { it.signedIn }.distinctUntilChanged(),
                retry, type,
            ) { base, signedIn, _, type -> Triple(base, signedIn, type) }.collectLatest { (base, signedIn, type) ->
                _state.value = State(base)
                if (base.isNotBlank()) {
                    val repo = container.readerRepository
                    val result = repo.recommendations(base, signedIn, type)
                    val feed = if (signedIn && result is Outcome.Err && result.failure.kind == FailureKind.UNAUTHORIZED) {
                        repo.recommendations(base, type = type)
                    } else result
                    _state.value = State(base, feed)
                }
            }
        }
    }

    fun reload() { retry.update { it + 1 } }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory { initializer { RecommendationViewModel(container) } }
    }
}

@Composable
fun RecommendationScreen(viewModel: RecommendationViewModel, cleartext: Boolean, onBack: () -> Unit,
    onWork: (Long) -> Unit, onPost: (Long) -> Unit, onSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val type by viewModel.type.collectAsStateWithLifecycle()
    var channel by rememberSaveable { mutableStateOf(0) }
    val lists = rememberLazyListState()
    val channels = listOf("馆员荐读", "热门榜", "新入馆藏", "活跃讨论")
    ScrollRoom("推荐", onBack, compact = true) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(channels.size) { index -> ArchiveFilter(channels[index], channel == index) { channel = index } }
                }
                Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(null to "全部作品", "ANIME" to "追番", "GAME" to "游戏").forEach { (value, label) ->
                        ArchiveFilter(label, type == value) { viewModel.selectType(value) }
                    }
                }
                when (val result = state.feed) {
                    null -> if (state.base.isBlank()) PageStatus("连接服务器后即可浏览推荐。", actionLabel = "连接设置", action = onSettings)
                        else PageStatus("正在整理精选…", busy = true)
                    is Outcome.Err -> PageStatus(result.failure.readerMessage(), action = viewModel::reload)
                    is Outcome.Ok -> key(channel) {
                        val feed = result.value
                        LazyColumn(Modifier.fillMaxSize(), state = if (channel == 0) lists else rememberLazyListState(),
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            item {
                                ArchiveHeading(channels[channel], when (channel) {
                                    0 -> when (feed.mode) {
                                        "PERSONALIZED" -> "按你的私人藏书偏好挑选"
                                        "POPULAR" -> "来自馆内真实热度"
                                        "EDITORIAL" -> "馆员整理的作品"
                                        else -> null
                                    }
                                    1 -> "按服务器综合热度排序"
                                    else -> null
                                })
                            }
                            when (channel) {
                                0 -> {
                                    itemsIndexed(feed.forYou.distinctBy { it.entry.work.id }, key = { _, item -> item.entry.work.id }) { index, item ->
                                        RecommendationTile(item.entry, state.base, cleartext, item.reason, onWork, featured = index == 0)
                                    }
                                    if (feed.forYou.isEmpty()) item { PageStatus("暂时没有推荐作品。") }
                                }
                                1 -> {
                                    itemsIndexed(feed.popular.distinctBy { it.entry.work.id }, key = { _, item -> item.entry.work.id }) { rank, item ->
                                        RecommendationTile(item.entry, state.base, cleartext, item.heat.basis(item.entry.work.type), onWork,
                                            featured = rank == 0, rank = rank + 1)
                                    }
                                    if (feed.popular.isEmpty()) item { PageStatus("暂时没有热门作品。") }
                                }
                                2 -> {
                                    items(feed.newest.distinctBy { it.work.id }, key = { it.work.id }) {
                                        RecommendationTile(it, state.base, cleartext, it.addedAt?.take(10)?.let { date -> "$date 入馆" }, onWork)
                                    }
                                    if (feed.newest.isEmpty()) item { PageStatus("暂时没有新增作品。") }
                                }
                                else -> {
                                    items(feed.discussions.distinctBy { it.id }, key = { it.id }) {
                                        ArchivePostPreview(it, state.base, cleartext, horizontal = true) { onPost(it.id) }
                                    }
                                    if (feed.discussions.isEmpty()) item { PageStatus("暂时没有活跃讨论。") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendationTile(
    entry: WorkEntryDto, base: String, cleartext: Boolean, reason: String?, onWork: (Long) -> Unit,
    featured: Boolean = false, rank: Int? = null,
) {
    val work = entry.work
    val type = if (work.type == "GAME") "游戏" else "追番"
    val labels = (listOf(type) + entry.tags.take(2).map { it.name }).joinToString(" · ")
    ArchiveCard(Modifier.fillMaxWidth(), onClick = { onWork(work.id) }, prominent = featured) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val width = if (featured && rank == null) 98.dp else if (rank != null) 60.dp else 82.dp
            CoverArt(MediaUrls.resolve(work.cover?.url, base, cleartext), null, Modifier.width(width).aspectRatio(.76f)
                .clip(RoundedCornerShape(7.dp)), contentScale = ContentScale.Fit)
            Column(Modifier.weight(1f).padding(end = 3.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (rank == null) labels else "$rank  ·  $labels", color = InkGreen, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Text(work.title, color = PageInk, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                work.summary?.takeIf { rank == null && it.isNotBlank() }?.let {
                    Text(it, color = PageInk, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                }
                reason?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = PageMuted, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp))
                }
            }
        }
    }
}

private fun HeatDto.basis(type: String) = if (type == "GAME")
    "$downloadCount 下载 · $favoriteCount 收藏 · $wishlistCount 愿望单"
else "$playCount 播放 · $commentCount 评论 · $favoriteCount 追番"
