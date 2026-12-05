package com.fantasylibrary.android.ui.screens.personal

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as BitmapCanvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fantasylibrary.android.ui.components.*
import com.fantasylibrary.android.ui.theme.BrassBright
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

private data class AvatarImage(val bitmap: Bitmap, val png: Boolean)
private const val MaxAvatarBytes = 2 * 1024 * 1024

@Composable
internal fun AvatarCropScreen(uri: Uri, uploading: Boolean, failure: String?, cancel: () -> Unit,
                              upload: (ByteArray, Boolean) -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var decoded by remember(uri) { mutableStateOf<AvatarImage?>(null) }
    var placement by remember(uri) { mutableStateOf(AvatarPlacement()) }
    var error by remember(uri) { mutableStateOf<String?>(null) }
    var encoding by remember(uri) { mutableStateOf(false) }
    val busy = encoding || uploading
    LaunchedEffect(uri) {
        try {
            decoded = withContext(Dispatchers.IO) { decodeAvatar(resolver, uri) }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { error = "无法读取图片，请选择有效的 JPG 或 PNG。" }
    }
    BackHandler { if (!busy) cancel() }
    ScrollRoom("裁剪头像", { if (!busy) cancel() }, backLabel = "返回") {
        val image = decoded
        if (image == null) {
            PageStatus(error ?: "正在读取图片…", busy = error == null,
                actionLabel = "返回重选", action = if (error != null) cancel else null)
        } else {
            val bitmap = image.bitmap
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(15.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("拖动图片或双指缩放，圆形区域为头像预览", color = PageMuted, style = MaterialTheme.typography.bodySmall)
                Canvas(Modifier.widthIn(max = 360.dp).fillMaxWidth().aspectRatio(1f)
                    .background(Color(0xFF252018)).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                    .semantics { contentDescription = "头像裁剪区域" }
                    .pointerInput(bitmap, busy) {
                        if (busy) return@pointerInput
                        detectTransformGestures { centroid, pan, scale, _ ->
                            if (size.width > 0) {
                                val side = size.width.toFloat()
                                placement = placement.transform(bitmap.width, bitmap.height, scale,
                                    pan.x / side, pan.y / side, centroid.x / side - .5f, centroid.y / side - .5f)
                            }
                        }
                    }) {
                    drawAvatar(bitmap, placement)
                    val oval = Rect(0f, 0f, size.width, size.height)
                    val mask = Path().apply { fillType = PathFillType.EvenOdd; addRect(oval); addOval(oval) }
                    drawPath(mask, Color.Black.copy(alpha = .64f))
                    drawCircle(BrassBright, radius = size.minDimension / 2 - 1.dp.toPx(), style = Stroke(1.dp.toPx()))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Canvas(Modifier.size(52.dp).clip(CircleShape).background(Color(0xFF252018))
                        .semantics { contentDescription = "圆形头像预览" }) { drawAvatar(bitmap, placement) }
                    Text("头像预览", color = PageMuted, style = MaterialTheme.typography.bodySmall)
                    PageButton("缩小", enabled = !busy && placement.zoom > 1f,
                        onClick = { placement = placement.transform(bitmap.width, bitmap.height, .83f) })
                    PageButton("放大", enabled = !busy && placement.zoom < AvatarPlacement.MAX_ZOOM,
                        onClick = { placement = placement.transform(bitmap.width, bitmap.height, 1.2f) })
                }
                (error ?: failure)?.let { Text(it, color = PageInk, style = MaterialTheme.typography.bodySmall) }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    PageButton("取消", cancel, enabled = !busy)
                    PageButton("重置", enabled = !busy, onClick = { placement = AvatarPlacement() })
                    PageButton(when {
                        encoding -> "正在处理…"
                        uploading -> "正在上传…"
                        failure != null -> "重新上传"
                        else -> "确认上传"
                    }, enabled = !busy, emphasized = true, onClick = {
                        encoding = true
                        error = null
                        val crop = placement
                        scope.launch {
                            try { upload(withContext(Dispatchers.Default) { encodeAvatar(image, crop) }, image.png) }
                            catch (cancelled: CancellationException) { throw cancelled }
                            catch (_: Exception) { error = "无法生成 2 MB 以内的头像，请换一张图片。" }
                            finally { encoding = false }
                        }
                    })
                }
            }
        }
    }
}

private fun DrawScope.drawAvatar(bitmap: Bitmap, placement: AvatarPlacement) {
    val frame = placement.frame(bitmap.width, bitmap.height)
    drawContext.canvas.nativeCanvas.drawBitmap(bitmap, null, frame.toPixels(size.width), Paint(Paint.FILTER_BITMAP_FLAG))
}

private fun AvatarPlacement.Frame.toPixels(side: Float) =
    RectF(left * side, top * side, (left + width) * side, (top + height) * side)

private fun decodeAvatar(resolver: ContentResolver, uri: Uri): AvatarImage {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || bounds.outMimeType !in setOf("image/jpeg", "image/png")) {
        throw IOException("Unsupported avatar image")
    }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2
    val bitmap = resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: throw IOException("Cannot decode image")
    val orientation = runCatching {
        resolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }
    }.getOrNull() ?: 1
    val transform = Matrix().apply {
        when (orientation) {
            2 -> setScale(-1f, 1f)
            3 -> setRotate(180f)
            4 -> setScale(1f, -1f)
            5 -> { setRotate(90f); postScale(-1f, 1f) }
            6 -> setRotate(90f)
            7 -> { setRotate(-90f); postScale(-1f, 1f) }
            8 -> setRotate(-90f)
        }
    }
    val corrected = if (transform.isIdentity) bitmap else Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, transform, true)
    if (corrected !== bitmap) bitmap.recycle()
    return AvatarImage(corrected, bounds.outMimeType == "image/png")
}

private fun encodeAvatar(image: AvatarImage, placement: AvatarPlacement): ByteArray {
    val source = image.bitmap
    val format = if (image.png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
    for (side in listOf(512, 384, 256)) {
        val cropped = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        try {
            val canvas = BitmapCanvas(cropped)
            if (!image.png) canvas.drawColor(android.graphics.Color.WHITE)
            canvas.drawBitmap(source, null, placement.frame(source.width, source.height).toPixels(side.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
            val buffer = ByteArrayOutputStream()
            if (cropped.compress(format, 88, buffer) && buffer.size() in 1..MaxAvatarBytes) return buffer.toByteArray()
        } finally { cropped.recycle() }
    }
    throw IOException("Avatar exceeds upload size")
}
