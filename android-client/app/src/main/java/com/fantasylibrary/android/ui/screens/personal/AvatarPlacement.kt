package com.fantasylibrary.android.ui.screens.personal

/** All coordinates are relative to the side length of the crop square. */
internal data class AvatarPlacement(val zoom: Float = 1f, val x: Float = 0f, val y: Float = 0f) {
    data class Frame(val left: Float, val top: Float, val width: Float, val height: Float)

    fun frame(width: Int, height: Int): Frame {
        val shortSide = minOf(width, height).toFloat()
        val w = width / shortSide * zoom
        val h = height / shortSide * zoom
        return Frame((1f - w) / 2 + x, (1f - h) / 2 + y, w, h)
    }

    fun transform(width: Int, height: Int, scale: Float, dx: Float = 0f, dy: Float = 0f,
                  focusX: Float = 0f, focusY: Float = 0f): AvatarPlacement {
        val nextZoom = (zoom * scale).coerceIn(1f, MAX_ZOOM)
        val factor = nextZoom / zoom
        val limits = AvatarPlacement(zoom = nextZoom).frame(width, height)
        val horizontal = (limits.width - 1f) / 2
        val vertical = (limits.height - 1f) / 2
        val nextX = (x * factor + focusX * (1f - factor) + dx).coerceIn(-horizontal, horizontal)
        val nextY = (y * factor + focusY * (1f - factor) + dy).coerceIn(-vertical, vertical)
        return AvatarPlacement(nextZoom, nextX, nextY)
    }

    companion object { const val MAX_ZOOM = 6f }
}
