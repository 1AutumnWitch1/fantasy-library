package com.fantasylibrary.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fantasylibrary.android.ui.theme.InkGreen
import com.fantasylibrary.android.ui.theme.LocalLibraryDark
import com.fantasylibrary.android.ui.theme.Parchment

private val Cream = Color(0xFFFFF2D6)
private val CreamShade = Color(0xFFF4E3BF)
private val SoftBrass = Color(0xFFE5C384)

@Composable
fun ArchiveCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    prominent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(if (prominent) 15.dp else 11.dp)
    val border = BorderStroke(1.dp, PageLine.copy(alpha = if (prominent) .58f else .34f))
    val elevation = if (prominent) 3.dp else 1.dp
    val start = if (LocalLibraryDark.current) PageCard else Cream
    val end = if (LocalLibraryDark.current) PagePaper else CreamShade
    val body: @Composable () -> Unit = {
        Column(
            Modifier.background(Brush.verticalGradient(listOf(start, end))),
            content = content,
        )
    }
    if (onClick == null) {
        Surface(modifier, shape = shape, color = start, contentColor = PageInk, border = border,
            shadowElevation = elevation, content = body)
    } else {
        Surface(onClick, modifier, shape = shape, color = start, contentColor = PageInk, border = border,
            shadowElevation = elevation, content = body)
    }
}

@Composable
fun ArchiveHeading(title: String, note: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = PageInk)
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = PageMuted)
        HorizontalDivider(color = PageLine.copy(alpha = .38f))
    }
}

@Composable
fun ArchiveFilter(text: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected, onClick,
        label = { Text(text, style = MaterialTheme.typography.bodySmall) },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = PageCard, labelColor = PageInk,
            selectedContainerColor = InkGreen, selectedLabelColor = Parchment,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true, selected = selected, borderColor = PageLine.copy(alpha = .42f),
            selectedBorderColor = InkGreen,
        ),
    )
}

@Composable
fun ArchiveLabel(text: String) {
    Surface(shape = RoundedCornerShape(50), color = PageLine.copy(alpha = .13f), contentColor = PageMuted) {
        Text(text, Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun ArchiveAction(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, primary: Boolean = true,
    interaction: androidx.compose.foundation.interaction.MutableInteractionSource? = null,
) {
    Button(
        onClick = onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled,
        interactionSource = interaction, shape = RoundedCornerShape(9.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) InkGreen else if (LocalLibraryDark.current) PageCard else SoftBrass,
            contentColor = if (primary) Parchment else PageInk,
            disabledContainerColor = PageLine.copy(alpha = .19f),
            disabledContentColor = PageMuted,
        ),
    ) {
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold)
    }
}
