package com.opdssync.app.opds

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class OpdsClient(private val context: Context) {

    private val defaultHttp = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val unsafeHttp: OkHttpClient by lazy {
        val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        })
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, trustAllCerts, SecureRandom())
        }
        OkHttpClient.Builder()
            .sslSocketFactory(sslContext.socketFactory, trustAllCerts[0] as X509TrustManager)
            .hostnameVerifier { _, _ -> true }
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private fun clientFor(trustSelfSigned: Boolean): OkHttpClient =
        if (trustSelfSigned) unsafeHttp else defaultHttp

    suspend fun fetchFeed(
        url: String,
        username: String,
        password: String,
        trustSelfSigned: Boolean
    ): OpdsFeed = withContext(Dispatchers.IO) {
        val requestBuilder = Request.Builder().url(url)
        if (username.isNotBlank()) {
            requestBuilder.header("Authorization", Credentials.basic(username, password))
        }
        clientFor(trustSelfSigned).newCall(requestBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${response.message}")
            }
            val body = response.body ?: throw IOException("Empty response body")
            OpdsParser.parse(body.byteStream(), url)
        }
    }

    suspend fun downloadBook(
        url: String,
        username: String,
        password: String,
        trustSelfSigned: Boolean,
        folderUri: Uri,
        author: String?,
        suggestedFileName: String,
        mimeType: String
    ): String = withContext(Dispatchers.IO) {
        val rootTree = DocumentFile.fromTreeUri(context, folderUri)
            ?: throw IOException("Cannot access selected folder")

        val authorFolderName = sanitizeSegment(author?.takeIf { it.isNotBlank() } ?: "Unknown Author")
        val authorTree = rootTree.findFile(authorFolderName)?.takeIf { it.isDirectory }
            ?: rootTree.createDirectory(authorFolderName)
            ?: throw IOException("Failed to create author folder: $authorFolderName")

        val requestBuilder = Request.Builder().url(url)
        if (username.isNotBlank()) {
            requestBuilder.header("Authorization", Credentials.basic(username, password))
        }

        clientFor(trustSelfSigned).newCall(requestBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${response.message}")
            }
            val body = response.body ?: throw IOException("Empty download body")

            val safeName = sanitizeSegment(suggestedFileName).ifBlank { "book.epub" }
            authorTree.findFile(safeName)?.delete()

            val targetFile = authorTree.createFile(mimeType.ifBlank { "application/octet-stream" }, safeName)
                ?: throw IOException("Failed to create file in $authorFolderName")

            context.contentResolver.openOutputStream(targetFile.uri)?.use { out ->
                body.byteStream().copyTo(out)
            } ?: throw IOException("Cannot open output stream")

            "$authorFolderName/$safeName"
        }
    }

    fun listExistingFileKeys(folderUri: Uri?): Set<String> {
        if (folderUri == null) return emptySet()
        val rootTree = DocumentFile.fromTreeUri(context, folderUri) ?: return emptySet()
        val keys = mutableSetOf<String>()
        for (child in rootTree.listFiles()) {
            val childName = child.name ?: continue
            if (child.isDirectory) {
                for (bookFile in child.listFiles()) {
                    val bookName = bookFile.name ?: continue
                    keys.add("$childName/$bookName")
                }
            } else {
                keys.add(childName)
            }
        }
        return keys
    }

    fun expectedFileKey(author: String?, title: String, formatLabel: String): String {
        val authorFolder = sanitizeSegment(author?.takeIf { it.isNotBlank() } ?: "Unknown Author")
        val ext = formatLabel.lowercase()
        val fileName = sanitizeSegment("$title.$ext").ifBlank { "book.$ext" }
        return "$authorFolder/$fileName"
    }

    private fun sanitizeSegment(name: String): String {
        return name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
    }
}
