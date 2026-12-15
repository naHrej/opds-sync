package com.opdssync.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.opdssync.app.data.AppSettings
import com.opdssync.app.data.SettingsRepository
import com.opdssync.app.opds.AcquisitionLink
import com.opdssync.app.opds.OpdsClient
import com.opdssync.app.opds.OpdsEntry
import com.opdssync.app.opds.OpdsFeed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.URLEncoder

data class MainUiState(
    val settings: AppSettings = AppSettings(),
    val feed: OpdsFeed? = null,
    val urlHistory: List<String> = emptyList(),
    val currentUrl: String = "",
    val searchQuery: String = "",
    val selectionMode: Boolean = false,
    val selectedBookIds: Set<String> = emptySet(),
    val isLoading: Boolean = false,
    val downloadingIds: Set<String> = emptySet(),
    val existingFileKeys: Set<String> = emptySet(),
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val showSettings: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    private val opdsClient = OpdsClient(application)

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        val saved = settingsRepo.load()
        val existing = opdsClient.listExistingFileKeys(saved.folderUri)
        _uiState.update {
            it.copy(
                settings = saved,
                existingFileKeys = existing,
                showSettings = saved.opdsUrl.isBlank()
            )
        }
        if (saved.opdsUrl.isNotBlank()) {
            loadFeed(saved.opdsUrl, pushHistory = false)
        }
    }

    fun openSettings() {
        _uiState.update { it.copy(showSettings = true, errorMessage = null) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettings = false) }
    }

    fun saveSettings(
        opdsUrl: String,
        username: String,
        password: String,
        folderUri: Uri?,
        trustSelfSigned: Boolean,
        ebooksOnly: Boolean
    ) {
        val updated = AppSettings(
            opdsUrl = opdsUrl.trim(),
            username = username,
            password = password,
            folderUri = folderUri,
            trustSelfSigned = trustSelfSigned,
            ebooksOnly = ebooksOnly
        )
        settingsRepo.save(updated)
        val existing = opdsClient.listExistingFileKeys(folderUri)
        _uiState.update {
            it.copy(
                settings = updated,
                existingFileKeys = existing,
                showSettings = false,
                urlHistory = emptyList(),
                selectionMode = false,
                selectedBookIds = emptySet(),
                errorMessage = null
            )
        }
        if (updated.opdsUrl.isNotBlank()) {
            loadFeed(updated.opdsUrl, pushHistory = false)
        }
    }

    fun refresh() {
        val url = _uiState.value.currentUrl.ifBlank { _uiState.value.settings.opdsUrl }
        if (url.isNotBlank()) {
            val existing = opdsClient.listExistingFileKeys(_uiState.value.settings.folderUri)
            _uiState.update { it.copy(existingFileKeys = existing) }
            loadFeed(url, pushHistory = false)
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun submitServerSearch() {
        val template = _uiState.value.feed?.searchUrl ?: return
        val query = _uiState.value.searchQuery.trim()
        if (query.isBlank()) return
        val encoded = URLEncoder.encode(query, "UTF-8")
        val targetUrl = template.replace("{searchTerms}", encoded)
        loadFeed(targetUrl, pushHistory = true)
    }

    fun toggleSelectionMode() {
        _uiState.update {
            it.copy(
                selectionMode = !it.selectionMode,
                selectedBookIds = emptySet()
            )
        }
    }

    fun toggleBookSelected(entryId: String) {
        _uiState.update { state ->
            val next = if (state.selectedBookIds.contains(entryId)) {
                state.selectedBookIds - entryId
            } else {
                state.selectedBookIds + entryId
            }
            state.copy(selectedBookIds = next)
        }
    }

    fun downloadSelected() {
        val state = _uiState.value
        val entries = state.feed?.entries.orEmpty()
            .filter { it.isBook && state.selectedBookIds.contains(it.id) }
        if (entries.isEmpty()) return

        val folderUri = state.settings.folderUri
        if (folderUri == null) {
            _uiState.update { it.copy(errorMessage = "Please select a download folder in Settings first.") }
            return
        }

        val settings = state.settings
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    downloadingIds = it.downloadingIds + entries.map { e -> e.id },
                    selectionMode = false,
                    selectedBookIds = emptySet(),
                    errorMessage = null,
                    statusMessage = "Downloading ${entries.size} book(s)..."
                )
            }
            var successCount = 0
            var lastError: String? = null
            for (entry in entries) {
                val link = entry.acquisitionLinks.firstOrNull() ?: continue
                val ext = link.formatLabel.lowercase()
                val suggestedName = "${entry.title}.$ext"
                try {
                    opdsClient.downloadBook(
                        url = link.url,
                        username = settings.username,
                        password = settings.password,
                        trustSelfSigned = settings.trustSelfSigned,
                        folderUri = folderUri,
                        author = entry.author,
                        suggestedFileName = suggestedName,
                        mimeType = link.type
                    )
                    successCount++
                } catch (e: Exception) {
                    lastError = e.message
                } finally {
                    _uiState.update { it.copy(downloadingIds = it.downloadingIds - entry.id) }
                }
            }
            val existing = opdsClient.listExistingFileKeys(folderUri)
            _uiState.update {
                it.copy(
                    existingFileKeys = existing,
                    statusMessage = "Downloaded $successCount of ${entries.size} book(s)",
                    errorMessage = lastError?.let { err -> "Some downloads failed: $err" }
                )
            }
        }
    }

    fun navigateTo(url: String) {
        loadFeed(url, pushHistory = true)
    }

    fun navigateBack(): Boolean {
        val history = _uiState.value.urlHistory
        if (history.isEmpty()) return false
        val previousUrl = history.last()
        _uiState.update {
            it.copy(
                urlHistory = history.dropLast(1),
                selectionMode = false,
                selectedBookIds = emptySet()
            )
        }
        loadFeed(previousUrl, pushHistory = false)
        return true
    }

    private fun loadFeed(url: String, pushHistory: Boolean) {
        val current = _uiState.value.currentUrl
        val settings = _uiState.value.settings
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    statusMessage = null,
                    selectionMode = false,
                    selectedBookIds = emptySet(),
                    urlHistory = if (pushHistory && current.isNotBlank()) it.urlHistory + current else it.urlHistory,
                    currentUrl = url
                )
            }
            try {
                val feed = opdsClient.fetchFeed(
                    url = url,
                    username = settings.username,
                    password = settings.password,
                    trustSelfSigned = settings.trustSelfSigned
                )
                _uiState.update { it.copy(feed = feed, isLoading = false, searchQuery = "") }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.message ?: "Failed to load OPDS feed"
                    )
                }
            }
        }
    }

    fun downloadBook(entry: OpdsEntry, link: AcquisitionLink) {
        val folderUri = _uiState.value.settings.folderUri
        if (folderUri == null) {
            _uiState.update {
                it.copy(errorMessage = "Please select a download folder in Settings first.")
            }
            return
        }

        val settings = _uiState.value.settings
        val ext = link.formatLabel.lowercase()
        val suggestedName = "${entry.title}.$ext"

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    downloadingIds = it.downloadingIds + entry.id,
                    errorMessage = null,
                    statusMessage = null
                )
            }
            try {
                val savedPath = opdsClient.downloadBook(
                    url = link.url,
                    username = settings.username,
                    password = settings.password,
                    trustSelfSigned = settings.trustSelfSigned,
                    folderUri = folderUri,
                    author = entry.author,
                    suggestedFileName = suggestedName,
                    mimeType = link.type
                )
                val existing = opdsClient.listExistingFileKeys(folderUri)
                _uiState.update {
                    it.copy(
                        downloadingIds = it.downloadingIds - entry.id,
                        existingFileKeys = existing,
                        statusMessage = "Saved: $savedPath"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        downloadingIds = it.downloadingIds - entry.id,
                        errorMessage = "Download failed: ${e.message}"
                    )
                }
            }
        }
    }

    fun expectedFileKey(entry: OpdsEntry, link: AcquisitionLink): String =
        opdsClient.expectedFileKey(entry.author, entry.title, link.formatLabel)
}
