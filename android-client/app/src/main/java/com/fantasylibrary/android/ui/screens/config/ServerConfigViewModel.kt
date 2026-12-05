package com.fantasylibrary.android.ui.screens.config

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fantasylibrary.android.data.network.HealthReport
import com.fantasylibrary.android.data.network.MediaUrls
import com.fantasylibrary.android.data.network.ServerAddress
import com.fantasylibrary.android.data.settings.DEFAULT_LIBRARY_ADDRESS
import com.fantasylibrary.android.di.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

class ServerConfigViewModel(private val container: AppContainer) : ViewModel() {
    data class UiState(
        val scheme: String = "https",
        val host: String = "",
        val port: String = "",
        val loaded: Boolean = false,
        val savedBaseUrl: String = "",
        val normalizedBaseUrl: String = "",
        val inputError: String? = null,
        val warnings: List<String> = emptyList(),
        val saving: Boolean = false,
        val probing: Boolean = false,
        val report: HealthReport? = null,
        val statusMessage: String? = null,
    ) {
        val pending: Boolean get() = !loaded || saving || probing
        val canSubmit: Boolean get() = normalizedBaseUrl.isNotBlank() && !pending
        val defaultPort: Int get() = if (scheme == "https") ServerAddress.DEFAULT_HTTPS_PORT else ServerAddress.DEFAULT_HTTP_PORT
    }

    private val settings = container.settingsRepository
    private val allowCleartext = container.apiClient.allowCleartext
    private val _state = MutableStateFlow(UiState(scheme = if (allowCleartext) "http" else "https"))
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val saved = settings.settings.first().baseUrl
                _state.update { readAddress(it.copy(loaded = true, savedBaseUrl = saved), saved) }
            } catch (error: CancellationException) { throw error }
            catch (_: Exception) { _state.update { it.copy(loaded = true, statusMessage = "无法读取已保存地址。") } }
        }
    }

    fun onSchemeChange(value: String) = edit { it.copy(scheme = value) }
    fun onPortChange(value: String) = edit { it.copy(port = value.filter(Char::isDigit).take(5)) }
    fun onHostChange(value: String) = edit {
        if (value.contains("://") && parse(it.scheme, value, "") is ServerAddress.ParseResult.Ok) readAddress(it, value)
        else it.copy(host = value.trim())
    }

    fun restoreDefault() = edit {
        readAddress(it, DEFAULT_LIBRARY_ADDRESS).copy(statusMessage = "已填入默认地址，保存后生效。")
    }

    private fun readAddress(state: UiState, address: String): UiState {
        if (address.isBlank()) return state
        val scheme = MediaUrls.schemeOf(address) ?: state.scheme
        val default = if (scheme == "https") ServerAddress.DEFAULT_HTTPS_PORT else ServerAddress.DEFAULT_HTTP_PORT
        val port = MediaUrls.portOf(address, default)
        return compute(state.copy(scheme = scheme, host = MediaUrls.hostOf(address) ?: address,
            port = if (port == default) "" else port.toString()))
    }

    private fun parse(scheme: String, host: String, port: String) = ServerAddress.parse(scheme, host, port, allowCleartext)

    private fun edit(update: (UiState) -> UiState) {
        _state.update { if (it.pending) it else compute(update(it.copy(report = null, statusMessage = null))) }
    }

    private fun compute(state: UiState): UiState = when (val result = parse(state.scheme, state.host, state.port)) {
        is ServerAddress.ParseResult.Ok -> state.copy(normalizedBaseUrl = result.address.baseUrl, warnings = result.warnings, inputError = null)
        is ServerAddress.ParseResult.Invalid -> state.copy(normalizedBaseUrl = "", warnings = emptyList(),
            inputError = result.message.takeIf { state.host.isNotBlank() })
    }

    fun save() {
        val draft = state.value
        if (!draft.canSubmit) return
        _state.update { it.copy(saving = true, statusMessage = null) }
        viewModelScope.launch {
            try {
                val changed = draft.savedBaseUrl.toHttpUrlOrNull() != draft.normalizedBaseUrl.toHttpUrlOrNull()
                val signedIn = container.authRepository.session.value.signedIn
                if (changed) container.authRepository.resetForServerChange()
                settings.saveBaseUrl(draft.normalizedBaseUrl)
                _state.update { it.copy(savedBaseUrl = draft.normalizedBaseUrl, statusMessage =
                    if (changed && signedIn) "已切换服务器，请重新登录。" else "服务器地址已保存并生效。") }
            } catch (error: CancellationException) { throw error }
            catch (_: Exception) { _state.update { it.copy(statusMessage = "地址保存失败，请重试。") } }
            finally { _state.update { it.copy(saving = false) } }
        }
    }

    fun testConnection() {
        val draft = state.value
        if (!draft.canSubmit) return
        _state.update { it.copy(probing = true, report = null, statusMessage = null) }
        viewModelScope.launch {
            try {
                val report = container.diagnosticsRepository.checkHealth(draft.normalizedBaseUrl)
                _state.update { it.copy(report = report) }
                if (draft.savedBaseUrl.toHttpUrlOrNull() == draft.normalizedBaseUrl.toHttpUrlOrNull()) {
                    runCatching { settings.recordProbe(report.ok, report.failure?.message ?: "HTTP ${report.httpStatus} · ${report.elapsedMs} ms") }
                }
            } finally { _state.update { it.copy(probing = false) } }
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory { initializer { ServerConfigViewModel(container) } }
    }
}
