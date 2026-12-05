package com.fantasylibrary.android.ui.screens.catalog

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fantasylibrary.android.data.network.MediaUrls
import com.fantasylibrary.android.ui.components.*
import com.fantasylibrary.android.ui.theme.*

@Composable
fun AnimeScreen(viewModel: CatalogViewModel, onBack: () -> Unit, onOpenDetail: (Long) -> Unit, onSettings: () -> Unit) {
    CatalogScreen(viewModel, onBack, onOpenDetail, onSettings, games = false)
}

@Composable
fun GameScreen(viewModel: CatalogViewModel, onBack: () -> Unit, onOpenDetail: (Long) -> Unit, onSettings: () -> Unit) {
    CatalogScreen(viewModel, onBack, onOpenDetail, onSettings, games = true)
}

@Composable
private fun CatalogScreen(viewModel: CatalogViewModel, onBack: () -> Unit, onOpenDetail: (Long) -> Unit, onSettings: () -> Unit, games: Boolean) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val list = rememberLazyGridState()
    var query by rememberSaveable { mutableStateOf(state.query) }
    LaunchedEffect(viewModel) { if (query != state.query) viewModel.search(query) }
    val filtered = state.query.isNotBlank() || state.selected.isNotEmpty()
    ScrollRoom(if (games) "游戏" else "追番", onBack, compact = true, header = {
        Box(Modifier.fillMaxWidth().padding(bottom = 9.dp), contentAlignment = Alignment.Center) {
            CatalogSearch(query, { input -> query = input.take(100); viewModel.search(query) },
                if (games) "搜索游戏" else "搜索番剧")
        }
    }) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val columns = when {
                maxWidth >= 920.dp -> if (games) 3 else 5
                maxWidth >= 600.dp -> if (games) 2 else 3
                else -> if (games) 1 else 2
            }
            Column(Modifier.widthIn(max = 1040.dp).fillMaxSize()) {
                if (state.tags.isNotEmpty()) {
                    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { CatalogFilter("全部", state.selected.isEmpty()) { viewModel.filter(null) } }
                        items(state.tags, key = { it.slug }) { tag ->
                            CatalogFilter(tag.name, tag.slug in state.selected) { viewModel.filter(tag.slug) }
                        }
                    }
                }
                CatalogFeed(state, games, filtered, list, viewModel, onOpenDetail, onSettings, columns)
            }
        }
    }
}

@Composable
private fun CatalogFeed(state: CatalogViewModel.UiState, games: Boolean, filtered: Boolean, list: LazyGridState,
    viewModel: CatalogViewModel, onOpenDetail: (Long) -> Unit, onSettings: () -> Unit, columns: Int,
) {
    val feature = if (!games && !filtered && state.items.size > 1) state.items.first() else null
    val visible = if (feature == null) state.items else state.items.drop(1)
    LazyVerticalGrid(GridCells.Fixed(columns), state = list, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 7.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (state.loading) {
            item(span = { GridItemSpan(maxLineSpan) }) { PageStatus("正在查阅馆藏…", busy = true) }
        } else if (state.items.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                when {
                    state.baseUrl.isBlank() -> PageStatus("填写服务器地址后即可查看馆藏。", actionLabel = "连接设置", action = onSettings)
                    state.error != null -> PageStatus(state.error.readerMessage(), action = viewModel::refresh)
                    else -> PageStatus(if (filtered) "没有符合条件的作品。" else "馆藏暂时没有作品。")
                }
            }
        } else {
            if (feature != null) item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ArchiveHeading("馆员精选")
                    CatalogTile(feature, onOpenDetail, wide = true, featured = true)
                }
            }
            if (games && !filtered && state.popular.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    ArchiveHeading("热门游戏", "按馆内热度排序")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.popular.take(8), key = { it.entry.work.id }) { ranked ->
                            val work = ranked.entry.work
                            ArchiveCard(Modifier.width(145.dp), onClick = { onOpenDetail(work.id) }) {
                                CoverArt(MediaUrls.resolve(work.cover?.url, state.baseUrl, com.fantasylibrary.android.BuildConfig.ALLOW_CLEARTEXT),
                                    null, Modifier.fillMaxWidth().padding(5.dp).aspectRatio(1.48f)
                                        .clip(RoundedCornerShape(7.dp)), contentScale = ContentScale.Fit)
                                Text(work.title, Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp), color = PageInk, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                ArchiveHeading(if (filtered) "检索结果" else if (games) "游戏图鉴" else "番剧目录")
            }
            items(visible, key = { it.id }) { entry -> CatalogTile(entry, onOpenDetail, wide = games) }
            if (state.hasMore || state.loadingMore || state.error != null) item(span = { GridItemSpan(maxLineSpan) }) {
                if (state.loadingMore) PageStatus("正在读取下一页…", busy = true)
                else Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    PageButton(if (state.error != null) "重试读取下一页" else "加载更多", viewModel::loadMore)
                }
            }
        }
    }
}

@Composable
private fun CatalogSearch(value: String, onChange: (String) -> Unit, label: String) {
    val focus = LocalFocusManager.current
    val shape = RoundedCornerShape(24.dp)
    BasicTextField(
        value, onChange,
        modifier = Modifier.widthIn(max = 1040.dp).fillMaxWidth().padding(horizontal = 14.dp)
            .heightIn(min = 46.dp).background(InkGreen, shape)
            .border(1.dp, BrassDim.copy(alpha = .85f), shape)
            .semantics { contentDescription = label },
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = Parchment),
        cursorBrush = SolidColor(BrassBright),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        decorationBox = { field ->
            Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(horizontal = 13.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Canvas(Modifier.size(17.dp)) {
                    val width = 1.5.dp.toPx()
                    drawCircle(BrassBright, radius = size.minDimension * .30f,
                        center = Offset(size.width * .42f, size.height * .42f), style = Stroke(width))
                    drawLine(BrassBright, Offset(size.width * .65f, size.height * .65f),
                        Offset(size.width * .9f, size.height * .9f), strokeWidth = width, cap = StrokeCap.Round)
                }
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(label, color = ParchmentSoft, style = MaterialTheme.typography.bodyMedium)
                    field()
                }
            }
        },
    )
}

@Composable
private fun CatalogFilter(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected, onClick, label = { Text(label, style = MaterialTheme.typography.bodySmall) },
        modifier = Modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = PageCard, labelColor = PageInk,
            selectedContainerColor = InkGreen, selectedLabelColor = Parchment,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true, selected = selected, borderColor = PageLine.copy(alpha = .52f),
            selectedBorderColor = InkGreen,
        ),
    )
}

@Composable
private fun CatalogTile(item: CatalogCard, onOpen: (Long) -> Unit, wide: Boolean, featured: Boolean = false) {
    ArchiveCard(Modifier.fillMaxWidth(), onClick = { onOpen(item.id) }, prominent = featured) {
        if (wide) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val posterWidth = if (featured) 112.dp else 91.dp
                CoverArt(item.cover, null, Modifier.width(posterWidth).aspectRatio(.76f)
                    .clip(RoundedCornerShape(7.dp)), if (item.kind == CatalogKind.GAME) "⚔" else "☾",
                    contentScale = ContentScale.Fit)
                CatalogTileText(item, Modifier.weight(1f).padding(end = 2.dp), fixed = false, featured = featured)
            }
        } else {
            CoverArt(item.cover, null, Modifier.fillMaxWidth().padding(5.dp).aspectRatio(.76f)
                .clip(RoundedCornerShape(7.dp)), "☾", contentScale = ContentScale.Fit)
            CatalogTileText(item, Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp), fixed = true)
        }
    }
}

@Composable
private fun CatalogTileText(item: CatalogCard, modifier: Modifier, fixed: Boolean, featured: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(item.title, color = PageInk,
            style = if (featured) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold, minLines = if (fixed) 2 else 1, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
        val labels = (listOf(item.category, item.badge) + item.tags.take(2))
            .filter { it.isNotBlank() }.distinct().joinToString(" · ")
        if (fixed || labels.isNotEmpty()) Text(labels, color = PageAccent, style = MaterialTheme.typography.bodySmall,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (fixed || item.summary.isNotBlank()) Text(item.summary, color = PageInk, style = MaterialTheme.typography.bodySmall,
            minLines = if (fixed) 2 else 1, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (fixed || item.metaLine.isNotBlank()) Text(item.metaLine, color = PageMuted,
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), maxLines = 1,
            overflow = TextOverflow.Ellipsis)
    }
}
