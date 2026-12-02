package com.fantasylibrary.android.ui.screens.personal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fantasylibrary.android.data.network.*
import com.fantasylibrary.android.di.AppContainer
import com.fantasylibrary.android.ui.components.*
import com.fantasylibrary.android.ui.theme.BrassBright
import com.fantasylibrary.android.ui.theme.InkGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Section(val title: String) {
    Anime("我的追番"), Games("游戏收藏"), Wishlist("游戏愿望单"), History("观看记录"), Inbox("消息中心")
}

fun watchStatusLabel(status: String?) = when (status) {
    "PLAN_TO_WATCH" -> "想看"
    "WATCHING" -> "在看"
    "COMPLETED" -> "已看"
    "ON_HOLD" -> "搁置"
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(container: AppContainer, onBack: () -> Unit, onLogin: () -> Unit,
    onSettings: () -> Unit, onWork: (Long) -> Unit, onNotice: (NoticeDestination) -> Unit,
    openHistory: Boolean = false, openInbox: Boolean = false, person: ProfileDto? = null,
) {
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = null)
    val session by container.authRepository.session.collectAsStateWithLifecycle()
    val base = settings?.baseUrl.orEmpty()
    val cleartext = container.apiClient.allowCleartext
    val repo = container.readerRepository
    val scope = rememberCoroutineScope()
    var section by rememberSaveable { mutableStateOf(if (openInbox) Section.Inbox else if (openHistory) Section.History else Section.Anime) }
    var retry by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var unread by remember(base, session.signedIn) { mutableLongStateOf(0L) }
    LaunchedEffect(base, session.signedIn, section) {
        if (base.isBlank() || !session.signedIn || section == Section.Inbox) return@LaunchedEffect
        while (true) {
            (repo.unread(base) as? Outcome.Ok)?.value?.let { unread = it.unread }
            delay(35_000)
        }
    }
    val collection by produceState<Outcome<List<SavedWorkDto>>?>(null, base, session.signedIn, retry) {
        value = if (base.isNotBlank() && session.signedIn) repo.collection(base) else null
    }

    ScrollRoom(if (section == Section.Inbox && session.signedIn) "消息中心" else "个人书架", onBack, compact = true, actions = {
        TextButton(onClick = onSettings, colors = ButtonDefaults.textButtonColors(contentColor = BrassBright)) { Text("设置") }
    }) {
        if (!session.signedIn) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(14.dp)) {
                    ArchiveHeading("私人藏书室")
                    PageStatus(message ?: "登录后即可同步追番进度、收藏、愿望单和馆内消息。",
                        actionLabel = "登录图书馆", action = onLogin)
                }
            }
            return@ScrollRoom
        }

        val saved = (collection as? Outcome.Ok)?.value
        val name = person?.displayName?.ifBlank { session.username } ?: session.displayName.ifBlank { session.username }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                if (section != Section.Inbox) ArchiveCard(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 10.dp), prominent = true) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        ReaderAvatar(person?.avatarKey, base, cleartext, name, Modifier.size(44.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(name, color = PageInk, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(person?.bio?.takeIf { it.isNotBlank() } ?: "@${person?.username ?: session.username}", color = PageMuted,
                                style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        PageButton("退出", enabled = !busy, onClick = {
                            busy = true
                            scope.launch {
                                try {
                                    val result = container.authRepository.logout(base)
                                    if (result is Outcome.Err) message = "本机已退出，服务器暂未确认。"
                                } finally { busy = false }
                            }
                        })
                    }
                    if (saved != null) {
                        HorizontalDivider(Modifier.padding(horizontal = 11.dp), color = PageLine.copy(alpha = .27f))
                        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            ArchiveLabel("${saved.count { it.workType == "ANIME" && it.favorite == 1 }} 部追番")
                            ArchiveLabel("${saved.count { it.workType == "GAME" && it.favorite == 1 }} 游戏收藏")
                            ArchiveLabel("${saved.count { it.workType == "GAME" && it.wishlist == 1 }} 愿望单")
                        }
                    }
                }
                LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(Section.entries, key = { it.name }) { choice ->
                        val label = if (choice == Section.Inbox && unread > 0) "消息中心 · ${if (unread > 99) "99+" else unread}" else choice.title
                        ArchiveFilter(label, section == choice) { section = choice }
                    }
                }
                key(section) {
                    when (section) {
                        Section.History -> HistoryList(container, base, cleartext, onWork)
                        Section.Inbox -> InboxScreen(container, base, cleartext, onNotice) { unread = it }
                        else -> when (val result = collection) {
                            null -> PageStatus("正在取出私人藏书…", busy = true)
                            is Outcome.Err -> PageStatus(result.failure.readerMessage(), action = { retry++ })
                            is Outcome.Ok -> {
                                val entries = result.value.filter {
                                    when (section) {
                                        Section.Anime -> it.workType == "ANIME" && it.favorite == 1
                                        Section.Games -> it.workType == "GAME" && it.favorite == 1
                                        Section.Wishlist -> it.workType == "GAME" && it.wishlist == 1
                                        else -> false
                                    }
                                }
                                if (entries.isEmpty()) PageStatus(when (section) {
                                    Section.Wishlist -> "愿望单暂无游戏。可在游戏档案中加入。"
                                    Section.Games -> "暂无已收藏的游戏。"
                                    else -> "暂无追番作品。可在作品档案中追番。"
                                })
                                else LazyColumn(Modifier.fillMaxSize(), state = rememberLazyListState(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                    item { ArchiveHeading(section.title, "${entries.size} 部 · 按最近更新排序") }
                                    items(entries.distinctBy { it.workId }, key = { it.workId }) { item ->
                                        val meta = if (item.workType == "ANIME")
                                            progressLabel(item.watchedEpisodes, item.episodeCount)
                                        else if (section == Section.Wishlist) "愿望单" else "已收藏"
                                        PersonalEntry(item.title, item.coverUrl, meta, base, cleartext) { onWork(item.workId) }
                                    }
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
private fun HistoryList(container: AppContainer, base: String, cleartext: Boolean, onWork: (Long) -> Unit) {
    var page by remember(base) { mutableIntStateOf(1) }
    var retry by remember(base) { mutableIntStateOf(0) }
    var records by remember(base) { mutableStateOf<List<WatchEventDto>>(emptyList()) }
    var more by remember(base) { mutableStateOf(false) }
    var error by remember(base) { mutableStateOf<String?>(null) }
    var busy by remember(base) { mutableStateOf(true) }
    LaunchedEffect(base, page, retry) {
        if (base.isBlank()) return@LaunchedEffect
        busy = true
        error = null
        when (val result = container.readerRepository.history(base, page)) {
            is Outcome.Ok -> {
                records = (records + result.value.items).distinctBy { it.id }
                more = page < result.value.totalPages
            }
            is Outcome.Err -> error = result.failure.readerMessage()
        }
        busy = false
    }
    LazyColumn(Modifier.fillMaxSize(), state = rememberLazyListState(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        items(records, key = { it.id }) { record ->
            val meta = listOfNotNull(watchStatusLabel(record.watchStatus),
                progressLabel(record.watchedEpisodes, record.episodeCount)).joinToString(" · ")
            PersonalEntry(record.title, record.coverUrl, meta, base, cleartext, date = record.recordedAt.take(10)) {
                onWork(record.workId)
            }
        }
        when {
            error != null -> item { PageStatus(error.orEmpty(), action = { retry++ }) }
            busy -> item { PageStatus("正在读取…", busy = true) }
            records.isEmpty() -> item { PageStatus("暂时没有观看记录。") }
            more -> item { PageButton("加载更多", { page++ }) }
        }
    }
}

@Composable
private fun PersonalEntry(
    title: String, cover: String?, meta: String, base: String, cleartext: Boolean,
    date: String? = null, open: () -> Unit,
) {
    ArchiveCard(Modifier.fillMaxWidth(), open) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CoverArt(MediaUrls.resolve(cover, base, cleartext), null, Modifier.width(56.dp).aspectRatio(.76f)
                .clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Fit)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = PageInk, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(meta, color = InkGreen, style = MaterialTheme.typography.bodySmall)
                if (!date.isNullOrBlank()) Text(date, color = PageMuted,
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp))
            }
        }
    }
}

private fun progressLabel(watched: Int, total: Int?) = if (total != null) "$watched / $total 集" else "已记录 $watched 集"
