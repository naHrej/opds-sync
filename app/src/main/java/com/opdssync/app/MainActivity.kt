package com.opdssync.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.opdssync.app.opds.AcquisitionLink
import com.opdssync.app.opds.OpdsEntry

private val EinkColors = lightColorScheme(
    primary = Color.Black,
    onPrimary = Color.White,
    secondary = Color.Black,
    onSecondary = Color.White,
    background = Color.White,
    onBackground = Color.Black,
    surface = Color.White,
    onSurface = Color.Black,
    surfaceVariant = Color(0xFFF2F2F2),
    onSurfaceVariant = Color.Black,
    outline = Color.Black
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = EinkColors) {
                OpdsSyncApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpdsSyncApp(vm: MainViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()

    BackHandler(enabled = !state.showSettings && state.urlHistory.isNotEmpty()) {
        vm.navigateBack()
    }

    if (state.showSettings) {
        SettingsScreen(
            initialUrl = state.settings.opdsUrl,
            initialUser = state.settings.username,
            initialPass = state.settings.password,
            initialFolder = state.settings.folderUri,
            initialTrustSelfSigned = state.settings.trustSelfSigned,
            initialEbooksOnly = state.settings.ebooksOnly,
            onSave = { url, user, pass, folder, trust, ebooksOnly ->
                vm.saveSettings(url, user, pass, folder, trust, ebooksOnly)
            },
            onCancel = if (state.settings.opdsUrl.isNotBlank()) ({ vm.closeSettings() }) else null
        )
        return
    }

    Scaffold(
        containerColor = Color.White,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White,
                    titleContentColor = Color.Black
                ),
                navigationIcon = {
                    if (state.urlHistory.isNotEmpty()) {
                        IconButton(onClick = { vm.navigateBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                title = {
                    Text(
                        text = state.feed?.title ?: "OPDS Sync",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    if (state.feed?.entries?.any { it.isBook } == true) {
                        IconButton(onClick = { vm.toggleSelectionMode() }) {
                            Icon(
                                imageVector = if (state.selectionMode) Icons.Default.Close else Icons.Default.CheckBox,
                                contentDescription = "Select Multiple"
                            )
                        }
                    }
                    IconButton(onClick = { vm.refresh() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                    IconButton(onClick = { vm.openSettings() }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.White)
        ) {
            HorizontalDivider(color = Color.Black, thickness = 1.dp)

            if (state.errorMessage != null) {
                Text(
                    text = state.errorMessage!!,
                    color = Color.Black,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFEEEEEE))
                        .padding(12.dp)
                )
                HorizontalDivider(color = Color.Black, thickness = 1.dp)
            }

            if (state.statusMessage != null) {
                Text(
                    text = state.statusMessage!!,
                    color = Color.Black,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF5F5F5))
                        .padding(12.dp)
                )
                HorizontalDivider(color = Color.Black, thickness = 1.dp)
            }

            if (state.feed != null && !state.isLoading) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = { vm.updateSearchQuery(it) },
                        placeholder = { Text("Filter or search...") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { vm.submitServerSearch() }),
                        modifier = Modifier.weight(1f)
                    )
                    if (state.feed?.searchUrl != null && state.searchQuery.isNotBlank()) {
                        OutlinedButton(
                            onClick = { vm.submitServerSearch() },
                            border = BorderStroke(1.dp, Color.Black)
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Search Server")
                        }
                    }
                }
                HorizontalDivider(color = Color(0xFFCCCCCC), thickness = 1.dp)
            }

            if (state.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Loading...", fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }
            } else {
                val feed = state.feed
                if (feed == null) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Button(onClick = { vm.openSettings() }) {
                            Text("Configure OPDS URL")
                        }
                    }
                } else {
                    val query = state.searchQuery.trim()
                    val ebooksOnly = state.settings.ebooksOnly
                    val filteredEntries = remember(feed.entries, query, ebooksOnly) {
                        feed.entries
                            .mapNotNull { entry ->
                                if (ebooksOnly && entry.isBook) {
                                    val ebookLinks = entry.acquisitionLinks.filterNot { isAudioLink(it) }
                                    if (ebookLinks.isEmpty()) null else entry.copy(acquisitionLinks = ebookLinks)
                                } else {
                                    entry
                                }
                            }
                            .filter {
                                query.isBlank() ||
                                    it.title.contains(query, ignoreCase = true) ||
                                    (it.author?.contains(query, ignoreCase = true) == true)
                            }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        items(filteredEntries, key = { it.id + it.title }) { entry ->
                            EntryRow(
                                entry = entry,
                                selectionMode = state.selectionMode,
                                isSelected = state.selectedBookIds.contains(entry.id),
                                isDownloading = state.downloadingIds.contains(entry.id),
                                existingFileKeys = state.existingFileKeys,
                                expectedFileKey = { link -> vm.expectedFileKey(entry, link) },
                                onToggleSelect = { vm.toggleBookSelected(entry.id) },
                                onNavigate = { url -> vm.navigateTo(url) },
                                onDownload = { link -> vm.downloadBook(entry, link) }
                            )
                            HorizontalDivider(color = Color(0xFFCCCCCC), thickness = 1.dp)
                        }
                    }

                    if (state.selectionMode && state.selectedBookIds.isNotEmpty()) {
                        HorizontalDivider(color = Color.Black, thickness = 1.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Button(onClick = { vm.downloadSelected() }) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Download Selected (${state.selectedBookIds.size})")
                            }
                        }
                    } else if (feed.prevUrl != null || feed.nextUrl != null) {
                        HorizontalDivider(color = Color.Black, thickness = 1.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            OutlinedButton(
                                onClick = { feed.prevUrl?.let { vm.navigateTo(it) } },
                                enabled = feed.prevUrl != null,
                                border = BorderStroke(1.dp, Color.Black)
                            ) {
                                Text("Previous")
                            }
                            OutlinedButton(
                                onClick = { feed.nextUrl?.let { vm.navigateTo(it) } },
                                enabled = feed.nextUrl != null,
                                border = BorderStroke(1.dp, Color.Black)
                            ) {
                                Text("Next")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryRow(
    entry: OpdsEntry,
    selectionMode: Boolean,
    isSelected: Boolean,
    isDownloading: Boolean,
    existingFileKeys: Set<String>,
    expectedFileKey: (AcquisitionLink) -> String,
    onToggleSelect: () -> Unit,
    onNavigate: (String) -> Unit,
    onDownload: (AcquisitionLink) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = (selectionMode && entry.isBook) || (!entry.isBook && entry.navigationUrl != null)) {
                if (selectionMode && entry.isBook) {
                    onToggleSelect()
                } else {
                    entry.navigationUrl?.let(onNavigate)
                }
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selectionMode && entry.isBook) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleSelect() }
            )
            Spacer(modifier = Modifier.width(8.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.Black
            )
            if (!entry.author.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = entry.author,
                    fontSize = 14.sp,
                    color = Color(0xFF444444)
                )
            }
        }

        if (entry.isBook && !selectionMode) {
            Spacer(modifier = Modifier.width(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                entry.acquisitionLinks.forEach { link ->
                    val alreadySaved = existingFileKeys.contains(expectedFileKey(link))
                    OutlinedButton(
                        onClick = { onDownload(link) },
                        enabled = !isDownloading,
                        border = BorderStroke(1.dp, Color.Black),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (alreadySaved) Icons.Default.Check else Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isDownloading) "..." else link.formatLabel,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        } else if (!entry.isBook && entry.navigationUrl != null) {
            Text(
                text = "›",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    initialUrl: String,
    initialUser: String,
    initialPass: String,
    initialFolder: Uri?,
    initialTrustSelfSigned: Boolean,
    initialEbooksOnly: Boolean,
    onSave: (String, String, String, Uri?, Boolean, Boolean) -> Unit,
    onCancel: (() -> Unit)?
) {
    val context = LocalContext.current
    var url by remember { mutableStateOf(initialUrl) }
    var username by remember { mutableStateOf(initialUser) }
    var password by remember { mutableStateOf(initialPass) }
    var folderUri by remember { mutableStateOf(initialFolder) }
    var trustSelfSigned by remember { mutableStateOf(initialTrustSelfSigned) }
    var ebooksOnly by remember { mutableStateOf(initialEbooksOnly) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
            folderUri = uri
        }
    }

    Scaffold(
        containerColor = Color.White,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White,
                    titleContentColor = Color.Black
                ),
                title = { Text("Settings", fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("OPDS Feed URL") },
                placeholder = { Text("http://192.168.1.100:8080/opds") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password (optional)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { trustSelfSigned = !trustSelfSigned }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Trust self-signed HTTPS", fontWeight = FontWeight.Medium)
                Switch(
                    checked = trustSelfSigned,
                    onCheckedChange = { trustSelfSigned = it }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { ebooksOnly = !ebooksOnly }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Ebooks only (hide audiobooks)", fontWeight = FontWeight.Medium)
                Switch(
                    checked = ebooksOnly,
                    onCheckedChange = { ebooksOnly = it }
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color.Black)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Download Folder", fontWeight = FontWeight.Bold)
                Text(
                    text = folderUri?.toString() ?: "No folder selected",
                    fontSize = 13.sp,
                    color = Color(0xFF444444),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                OutlinedButton(
                    onClick = { folderPicker.launch(null) },
                    border = BorderStroke(1.dp, Color.Black)
                ) {
                    Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Choose Folder")
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (onCancel != null) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, Color.Black)
                    ) {
                        Text("Cancel")
                    }
                }
                Button(
                    onClick = { onSave(url, username, password, folderUri, trustSelfSigned, ebooksOnly) },
                    enabled = url.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save")
                }
            }
        }
    }
}

private val audioFormats = setOf("MP3", "M4B", "M4A", "OGG", "FLAC", "AAC", "OPUS", "WAV")

private fun isAudioLink(link: AcquisitionLink): Boolean {
    return link.type.startsWith("audio/", ignoreCase = true) ||
        audioFormats.contains(link.formatLabel.uppercase())
}
