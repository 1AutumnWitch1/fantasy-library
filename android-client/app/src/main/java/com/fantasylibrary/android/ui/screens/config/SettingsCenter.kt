package com.fantasylibrary.android.ui.screens.config

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.annotation.ExperimentalCoilApi
import com.fantasylibrary.android.BuildConfig
import com.fantasylibrary.android.data.network.Outcome
import com.fantasylibrary.android.data.settings.AppSettings
import com.fantasylibrary.android.data.settings.ThemePreference
import com.fantasylibrary.android.di.AppContainer
import com.fantasylibrary.android.ui.components.*
import com.fantasylibrary.android.ui.screens.personal.AvatarCropScreen
import com.fantasylibrary.android.ui.screens.personal.ReaderIdentityViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun SettingsColumn(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().imePadding()
            .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp), content = content)
    }
}

@Composable
fun SettingsCenter(identity: ReaderIdentityViewModel.State, cleartext: Boolean,
                   onBack: () -> Unit, onProfile: () -> Unit, onAvatar: () -> Unit,
                   onServer: () -> Unit, onAppearance: () -> Unit) {
    val person = identity.profile
    val name = person?.let { it.displayName.ifBlank { it.username } } ?: "图书馆读者"
    ScrollRoom("设置", onBack, backLabel = "返回", compact = true) {
        SettingsColumn {
            PaperTile(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ReaderAvatar(person?.avatarKey, identity.base, cleartext, name,
                        Modifier.size(54.dp).clip(CircleShape).clickable(onClickLabel = "选择头像", onClick = onAvatar))
                    Column {
                        Text(name, color = PageInk, style = MaterialTheme.typography.titleLarge)
                        Text(person?.let { "@${it.username}" } ?: if (identity.loading) "正在读取个人资料…" else "未登录",
                            color = PageMuted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            SettingsEntry("♙", "个人资料", "头像、昵称与账号", onProfile)
            SettingsEntry("⌁", "服务器连接", "地址、端口与连接检查", onServer)
            SettingsEntry("◐", "外观与存储", "主题、图片缓存与应用版本", onAppearance)
        }
    }
}

@Composable
private fun SettingsEntry(mark: String, title: String, note: String, action: () -> Unit) {
    PaperTile(Modifier.fillMaxWidth(), onClick = action) {
        Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(mark, color = PageAccent, style = MaterialTheme.typography.titleLarge)
            Column(Modifier.weight(1f)) {
                Text(title, color = PageInk, style = MaterialTheme.typography.titleMedium)
                Text(note, color = PageMuted, style = MaterialTheme.typography.bodySmall)
            }
            Text("›", color = PageAccent, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
internal fun SettingsConfirmation(title: String, message: String, actionLabel: String, cancel: () -> Unit, confirm: () -> Unit) {
    AlertDialog(onDismissRequest = cancel, containerColor = PageCard, titleContentColor = PageInk, textContentColor = PageMuted,
        title = { Text(title) }, text = { Text(message) },
        dismissButton = { PageButton("取消", cancel) }, confirmButton = { PageButton(actionLabel, confirm, emphasized = true) })
}

@Composable
fun ProfileSettingsScreen(identity: ReaderIdentityViewModel.State, viewModel: ReaderIdentityViewModel,
                          cleartext: Boolean, pickOnOpen: Boolean, onBack: () -> Unit, onLogin: () -> Unit) {
    val person = identity.profile
    var chosen by rememberSaveable(identity.base, person?.id) { mutableStateOf<String?>(null) }
    var name by rememberSaveable(identity.base, person?.id) { mutableStateOf(person?.displayName.orEmpty()) }
    var bio by rememberSaveable(identity.base, person?.id) { mutableStateOf(person?.bio.orEmpty()) }
    var launched by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var cropFailure by remember { mutableStateOf<String?>(null) }
    var confirmation by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            cropFailure = null
            chosen = uri.toString()
        }
    }
    LaunchedEffect(pickOnOpen, person?.id) {
        if (pickOnOpen && person != null && !launched) {
            launched = true
            picker.launch("image/*")
        }
    }
    val cropUri = chosen
    if (cropUri != null && person != null) {
        AvatarCropScreen(Uri.parse(cropUri), busy, cropFailure, cancel = { chosen = null }, upload = { bytes, png ->
            busy = true
            cropFailure = null
            viewModel.saveAvatar(bytes, png) { result ->
                busy = false
                when (result) {
                    is Outcome.Ok -> { message = "头像已更新。"; chosen = null }
                    is Outcome.Err -> cropFailure = result.failure.readerMessage()
                }
            }
        })
        return
    }
    BackHandler(enabled = busy) { }
    ScrollRoom("个人资料", { if (!busy) onBack() }, backLabel = "返回", compact = true) {
        when {
            identity.loading -> PageStatus("正在读取个人资料…", busy = true)
            !identity.signedIn -> PageStatus("登录后即可管理个人资料。", actionLabel = "登录", action = onLogin)
            person == null -> PageStatus(identity.failure?.readerMessage() ?: "暂时无法读取个人资料。", action = viewModel::refresh)
            else -> SettingsColumn {
                PaperTile(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        ReaderAvatar(person.avatarKey, identity.base, cleartext, person.displayName,
                            Modifier.size(58.dp).clip(CircleShape).clickable(!busy, onClickLabel = "更换头像") { picker.launch("image/*") })
                        Column(Modifier.weight(1f)) {
                            Text("头像", color = PageInk, style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                PageButton("更换头像", { picker.launch("image/*") }, !busy)
                                if (person.avatarKey != null) PageButton("移除头像", { confirmation = "avatar" }, !busy)
                            }
                        }
                    }
                }
                PaperTile(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PageField(name, { name = it.take(60) }, "昵称", Modifier.fillMaxWidth())
                        PageField(bio, { bio = it.take(240) }, "个人简介", Modifier.fillMaxWidth(), singleLine = false)
                        PageButton("保存个人资料", enabled = !busy && name.isNotBlank(), emphasized = true, onClick = {
                            message = null
                            busy = true
                            viewModel.saveProfile(name, bio) { result ->
                                busy = false
                                message = when (result) {
                                    is Outcome.Ok -> "个人资料已保存。"
                                    is Outcome.Err -> result.failure.readerMessage()
                                }
                            }
                        })
                    }
                }
                message?.let { Text(it, color = PageInk, style = MaterialTheme.typography.bodyMedium) }
                PaperTile(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 13.dp, vertical = 6.dp)) {
                        PageButton("退出登录", { confirmation = "logout" }, !busy)
                    }
                }
            }
        }
    }
    if (confirmation == "avatar") SettingsConfirmation("移除头像", "将恢复默认头像。", "移除", { confirmation = null }) {
        confirmation = null
        busy = true
        viewModel.saveAvatar(null, false) { result ->
            busy = false
            message = when (result) {
                is Outcome.Ok -> "已恢复默认头像。"
                is Outcome.Err -> result.failure.readerMessage()
            }
        }
    }
    if (confirmation == "logout") SettingsConfirmation("退出登录", "退出后可重新登录当前服务器。", "退出登录", { confirmation = null }) {
        confirmation = null
        busy = true
        viewModel.signOut { busy = false; onBack() }
    }
}

@OptIn(ExperimentalCoilApi::class)
@Composable
fun AppearanceSettingsScreen(container: AppContainer, onBack: () -> Unit) {
    val preferences by container.settingsRepository.settings.collectAsStateWithLifecycle(AppSettings())
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val browser = LocalUriHandler.current
    var bytes by remember { mutableStateOf<Long?>(null) }
    var clearing by remember { mutableStateOf(false) }
    var clearDialog by rememberSaveable { mutableStateOf(false) }
    var cacheMessage by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<ReleaseStatus?>(null) }
    val checker = remember(container) { ReleaseChecker(container.apiClient) }
    fun sizeLabel(size: Long) = android.text.format.Formatter.formatFileSize(context, size)
    LaunchedEffect(container) { bytes = withContext(Dispatchers.IO) { container.imageLoader.diskCache?.size ?: 0L } }
    ScrollRoom("外观与存储", onBack, backLabel = "返回", compact = true) {
        SettingsColumn {
            PaperTile(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("主题", color = PageInk, style = MaterialTheme.typography.titleMedium)
                    ThemePreference.entries.forEach { choice ->
                        PageChip(choice.label, preferences.theme == choice) {
                            scope.launch { container.settingsRepository.saveTheme(choice) }
                        }
                    }
                }
            }
            PaperTile(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("图片缓存", color = PageInk, style = MaterialTheme.typography.titleMedium)
                    Text(bytes?.let { "本机图片缓存  ${sizeLabel(it)}" } ?: "正在读取缓存大小…", color = PageMuted)
                    PageButton(if (clearing) "正在清理…" else "清理图片缓存", { clearDialog = true }, !clearing && bytes != null)
                    cacheMessage?.let { Text(it, color = PageMuted, style = MaterialTheme.typography.bodySmall) }
                }
            }
            PaperTile(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("应用信息", color = PageInk, style = MaterialTheme.typography.titleMedium)
                    Text("幻想图书馆 · ${BuildConfig.VERSION_NAME}", color = PageMuted)
                    PageButton(if (checking) "正在检查…" else "检查更新", enabled = !checking, onClick = {
                        checking = true
                        scope.launch {
                            try { update = checker.check(BuildConfig.VERSION_NAME) }
                            finally { checking = false }
                        }
                    })
                    update?.let { result ->
                        Text(result.message, color = PageMuted, style = MaterialTheme.typography.bodySmall)
                        if (result.showReleases) PageButton("打开发布页", onClick = {
                            runCatching { browser.openUri(ReleaseChecker.RELEASES_PAGE) }.onFailure {
                                update = ReleaseStatus("找不到可以打开发布页的浏览器。", true)
                            }
                        })
                    }
                }
            }
        }
    }
    if (clearDialog) SettingsConfirmation("清理图片缓存", "当前占用 ${sizeLabel(bytes ?: 0)}。只清理本机图片缓存。",
        "清理", { clearDialog = false }) {
        clearDialog = false
        clearing = true
        cacheMessage = null
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val disk = container.imageLoader.diskCache
                    val cleared = runCatching { disk?.clear(); container.imageLoader.memoryCache?.clear() }.isSuccess
                    cleared to (disk?.size ?: 0L)
                }
                bytes = result.second
                cacheMessage = if (result.first) "图片缓存已清理。" else "清理未完成，请重试。"
            } finally { clearing = false }
        }
    }
}
