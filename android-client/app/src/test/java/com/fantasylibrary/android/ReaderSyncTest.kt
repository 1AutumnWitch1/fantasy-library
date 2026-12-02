package com.fantasylibrary.android

import com.fantasylibrary.android.data.network.CommentDraft
import com.fantasylibrary.android.data.network.HeatDto
import com.fantasylibrary.android.data.network.NoticeDto
import com.fantasylibrary.android.ui.screens.personal.NoticeDestination
import com.fantasylibrary.android.ui.screens.personal.destination
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class ReaderSyncTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun decodesDockerHeatMetrics() {
        val heat = json.decodeFromString<HeatDto>(
            """{"favoriteCount":5,"viewCount":21,"commentCount":4,"playCount":6,"downloadCount":2,"wishlistCount":3,"score":850}"""
        )
        assertEquals(listOf(6L, 2L, 3L, 850L), listOf(heat.playCount, heat.downloadCount, heat.wishlistCount, heat.score))
    }

    @Test fun usesTypedNoticeDestinationAndExactComment() {
        val old = NoticeDto(1,"Reader", 15, "Title", createdAt = "2026-12-01", read = false)
        assertEquals(NoticeDestination(false, 15, null), old.destination())
        val game = old.copy(targetType = "GAME", targetId = 82, commentId = 96)
        assertEquals(NoticeDestination(true, 82, 96), game.destination())
        assertNull(game.copy(available = false).destination())
        assertNull(game.copy(targetType = "SYSTEM").destination())
    }

    @Test fun encodesMentionIdsAndReplyIdIndependently() {
        val payload = json.parseToJsonElement(json.encodeToString(CommentDraft.serializer(),
            CommentDraft("Hello @Reader", 88, listOf(9, 11)))).jsonObject
        assertEquals("[9,11]", payload.getValue("mentionUserIds").jsonArray.toString())
        assertEquals("88", payload.getValue("parentId").toString())
    }
}
