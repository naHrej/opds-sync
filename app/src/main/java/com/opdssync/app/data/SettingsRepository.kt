package com.opdssync.app.data

import android.content.Context
import android.net.Uri

data class AppSettings(
    val opdsUrl: String = "",
    val username: String = "",
    val password: String = "",
    val folderUri: Uri? = null,
    val trustSelfSigned: Boolean = false,
    val ebooksOnly: Boolean = false
)

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("opds_sync_prefs", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val uriString = prefs.getString("folder_uri", null)
        return AppSettings(
            opdsUrl = prefs.getString("opds_url", "") ?: "",
            username = prefs.getString("username", "") ?: "",
            password = prefs.getString("password", "") ?: "",
            folderUri = uriString?.let { Uri.parse(it) },
            trustSelfSigned = prefs.getBoolean("trust_self_signed", false),
            ebooksOnly = prefs.getBoolean("ebooks_only", false)
        )
    }

    fun save(settings: AppSettings) {
        prefs.edit()
            .putString("opds_url", settings.opdsUrl.trim())
            .putString("username", settings.username)
            .putString("password", settings.password)
            .putString("folder_uri", settings.folderUri?.toString())
            .putBoolean("trust_self_signed", settings.trustSelfSigned)
            .putBoolean("ebooks_only", settings.ebooksOnly)
            .apply()
    }
}
