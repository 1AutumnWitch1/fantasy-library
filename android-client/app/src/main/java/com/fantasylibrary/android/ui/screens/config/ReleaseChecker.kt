package com.fantasylibrary.android.ui.screens.config

import com.fantasylibrary.android.data.network.ApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.CookieJar
import okhttp3.Request
import java.util.concurrent.TimeUnit

internal data class ReleaseStatus(val message: String, val showReleases: Boolean = false)

internal class ReleaseChecker(private val client: ApiClient) {
    private val publicHttp = client.http.newBuilder().cookieJar(CookieJar.NO_COOKIES)
        .callTimeout(12, TimeUnit.SECONDS).build()

    suspend fun check(installed: String): ReleaseStatus = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$API_REPOSITORY/releases/latest")
            .header("Accept", "application/vnd.github+json").build()
        try {
            publicHttp.newCall(request).execute().use { response ->
                if (response.code == 404) return@use ReleaseStatus("GitHub 上没有可读取的公开发行版。", true)
                if (!response.isSuccessful) return@use ReleaseStatus("检查更新失败（HTTP ${response.code}）。", true)
                val release = client.json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject
                val tag = release["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val apk = release["assets"]?.jsonArray?.any { asset ->
                    ((asset as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull).orEmpty().endsWith(".apk", ignoreCase = true)
                } == true
                val comparison = compareVersions(tag, installed)
                when {
                    !apk -> ReleaseStatus("最新公开发行版 ${tag.ifBlank { "暂无版本号" }} 未提供 Android APK。", true)
                    comparison == null -> ReleaseStatus("公开发行版：$tag。可在发布页查看。", true)
                    comparison > 0 -> ReleaseStatus("发现可用 Android 版本 $tag。", true)
                    else -> ReleaseStatus("当前没有更新的公开 Android 版本。", true)
                }
            }
        } catch (_: Exception) {
            ReleaseStatus("暂时无法连接 GitHub，请稍后重试。", true)
        }
    }

    companion object {
        private const val API_REPOSITORY = "https://api.github.com/repos/1AutumnWitch1/fantasy-library"
        const val RELEASES_PAGE = "https://github.com/1AutumnWitch1/fantasy-library/releases"
        private val versionPattern = Regex("^(?:android[-_])?v?(\\d+)\\.(\\d+)\\.(\\d+)([-+].*)?$", RegexOption.IGNORE_CASE)

        fun compareVersions(remote: String, installed: String): Int? {
            val a = versionPattern.matchEntire(remote.trim()) ?: return null
            val b = versionPattern.matchEntire(installed.trim()) ?: return null
            for (index in 1..3) {
                val next = a.groupValues[index].toIntOrNull() ?: return null
                val prior = b.groupValues[index].toIntOrNull() ?: return null
                if (next != prior) return next.compareTo(prior)
            }
            return (if (a.groupValues[4].startsWith("-")) 0 else 1)
                .compareTo(if (b.groupValues[4].startsWith("-")) 0 else 1)
        }
    }
}
