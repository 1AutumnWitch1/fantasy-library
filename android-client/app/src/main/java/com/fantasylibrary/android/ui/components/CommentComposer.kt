package com.fantasylibrary.android.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.fantasylibrary.android.data.network.MentionUserDto
import com.fantasylibrary.android.data.network.Outcome
import com.fantasylibrary.android.data.repository.ReaderRepository
import kotlinx.coroutines.delay

private data class MentionQuery(val start: Int, val query: String)

@Composable
fun MentionField(body: String, change: (String) -> Unit, mentions: List<MentionUserDto>,
    updateMentions: (List<MentionUserDto>) -> Unit, repo: ReaderRepository, base: String,
    label: String, limit: Int, enabled: Boolean, modifier: Modifier = Modifier,
) {
    var field by remember { mutableStateOf(TextFieldValue(body, TextRange(body.length))) }
    var dismissed by remember { mutableStateOf(false) }
    LaunchedEffect(body) {
        if (field.text != body) field = TextFieldValue(body, TextRange(body.length))
    }
    val query = if (enabled && !dismissed && field.composition == null && field.selection.collapsed) {
        val prefix = field.text.substring(0, field.selection.start)
        val start = prefix.lastIndexOf('@')
        if (start >= 0 && (start == 0 || !prefix[start - 1].isAsciiWord())) {
            prefix.substring(start + 1).takeIf { it.length <= 60 && it.none { ch -> ch == '@' || ch.isWhitespace() } }
                ?.let { MentionQuery(start, it) }
        } else null
    } else null
    val found by produceState<List<MentionUserDto>>(emptyList(), base, query) {
        value = emptyList()
        if (base.isNotBlank() && query != null) {
            delay(220)
            value = (repo.mentionUsers(base, query.query) as? Outcome.Ok)?.value.orEmpty()
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        OutlinedTextField(value = field, onValueChange = { next ->
            if (next.text.length <= limit) {
                field = next
                change(next.text)
                updateMentions(mentions.filter { marker(it.displayName).containsMatchIn(next.text) })
                dismissed = false
            }
        }, modifier = modifier.fillMaxWidth(), label = { Text(label) }, enabled = enabled, maxLines = 7,
            shape = RoundedCornerShape(12.dp), colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = PageInk, unfocusedTextColor = PageInk, focusedBorderColor = PageAccent,
                unfocusedBorderColor = PageLine, focusedLabelColor = PageAccent, unfocusedLabelColor = PageMuted,
            ))
        if (query != null) found.take(4).forEach { user ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(PageCard).clickable {
                val tag = "@${user.displayName} "
                val chosen = field.text.replaceRange(query.start, field.selection.start, tag)
                if (chosen.length <= limit) {
                    field = TextFieldValue(chosen, TextRange(query.start + tag.length))
                    change(chosen)
                    updateMentions((mentions.filter { marker(it.displayName).containsMatchIn(chosen) } + user).distinctBy { it.id })
                    dismissed = true
                }
            }.padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                ReaderAvatar(user.avatarKey, base, cleartext = true, user.displayName, Modifier.size(26.dp))
                Text(user.displayName, color = PageAccent, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun Char.isAsciiWord() = this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9' || this in "_.+-"

private fun marker(name: String) = Regex("@${Regex.escape(name)}(?![\\p{L}\\p{N}_])")

@Composable
fun MentionText(body: String, mentions: List<MentionUserDto>, style: TextStyle = MaterialTheme.typography.bodyMedium) {
    val colors = SpanStyle(color = PageAccent, fontWeight = FontWeight.SemiBold)
    val text = remember(body, mentions, colors) {
        val ranges = mentions.flatMap { marker(it.displayName).findAll(body).map { match -> match.range }.toList() }
            .sortedWith(compareBy<IntRange> { it.first }.thenByDescending { it.last })
        buildAnnotatedString {
            var index = 0
            for (range in ranges) {
                if (range.first < index) continue
                append(body.substring(index, range.first))
                withStyle(colors) { append(body.substring(range.first, range.last + 1)) }
                index = range.last + 1
            }
            append(body.substring(index))
        }
    }
    Text(text, color = PageInk, style = style)
}

@Composable
fun CommentDraftDialog(title: String, body: String, change: (String) -> Unit, mentions: List<MentionUserDto>,
    updateMentions: (List<MentionUserDto>) -> Unit, repo: ReaderRepository, base: String,
    sending: Boolean, error: String?, onSend: () -> Unit, onDismiss: () -> Unit,
) {
    AlertDialog(onDismissRequest = { if (!sending) onDismiss() }, containerColor = PagePaper, titleContentColor = PageInk,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MentionField(body, change, mentions, updateMentions, repo, base,
                    "写下你的评论", 900, !sending)
                error?.let { Text(it, color = PageMuted, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { PageButton(if (sending) "发送中…" else "发送", onSend, emphasized = true, enabled = body.isNotBlank() && !sending) },
        dismissButton = { PageButton("取消", onDismiss, enabled = !sending) },
    )
}

@Composable
fun CommentAuthor(name: String, avatar: String?, base: String, cleartext: Boolean, enabled: Boolean = true, authorId: Long? = null) {
    val reader = if (authorId != null) currentReader(base, authorId) else null
    val displayName = reader?.displayName ?: name
    val avatarKey = if (reader != null) reader.avatarKey else avatar
    var open by remember(displayName, avatarKey) { mutableStateOf(false) }
    Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled) { open = true }.padding(end = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        ReaderAvatar(avatarKey, base, cleartext, displayName, Modifier.size(30.dp))
        Text(displayName, color = PageAccent, style = MaterialTheme.typography.titleSmall)
    }
    if (open) AlertDialog(onDismissRequest = { open = false }, containerColor = PagePaper,
        title = { Text(displayName, color = PageInk) },
        text = { ReaderAvatar(avatarKey, base, cleartext, displayName, Modifier.size(54.dp)) },
        confirmButton = { PageButton("关闭", { open = false }) })
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun Modifier.highlightComment(selected: Boolean): Modifier {
    val request = remember { BringIntoViewRequester() }
    var glow by remember { mutableStateOf(false) }
    LaunchedEffect(selected) {
        glow = selected
        if (selected) {
            delay(150)
            request.bringIntoView()
            delay(2_650)
            glow = false
        }
    }
    val color by animateColorAsState(if (glow) Color(0xFFE8CD8C) else Color.Transparent, label = "comment highlight")
    return bringIntoViewRequester(request).background(color, RoundedCornerShape(8.dp))
}
