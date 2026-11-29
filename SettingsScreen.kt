package com.tmmdroid.ultimate.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tmmdroid.ultimate.core.database.dao.DataSourceDao
import com.tmmdroid.ultimate.core.database.dao.MovieDao
import com.tmmdroid.ultimate.core.database.entity.DataSourceEntity
import com.tmmdroid.ultimate.core.database.prefs.AppPreferencesState
import com.tmmdroid.ultimate.core.database.prefs.TmmSettingsRepository
import com.tmmdroid.ultimate.core.model.DataSourceScope
import com.tmmdroid.ultimate.core.model.NfoStandard
import com.tmmdroid.ultimate.core.model.ScraperMixConfig
import com.tmmdroid.ultimate.core.model.StorageProtocol
import com.tmmdroid.ultimate.core.server.LocalMediaServer
import com.tmmdroid.ultimate.core.sync.TemplateExporter
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dataSourceDao: DataSourceDao,
    private val movieDao: MovieDao,
    private val settingsRepo: TmmSettingsRepository,
    private val exporter: TemplateExporter,
    val mediaServer: LocalMediaServer
) : ViewModel() {

    val dataSources: StateFlow<List<DataSourceEntity>> = dataSourceDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val prefs: StateFlow<AppPreferencesState> = settingsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferencesState())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() { _message.value = null }

    fun toggleRtl() = viewModelScope.launch {
        settingsRepo.setRtl(!prefs.value.isRtl)
    }

    fun setNfoStandard(standard: NfoStandard) = viewModelScope.launch {
        settingsRepo.setNfoStandard(standard)
        _message.value = "تم حفظ معيار NFO: ${standard.name}"
    }

    fun saveApiKeys(updated: ScraperMixConfig) = viewModelScope.launch {
        settingsRepo.saveScraperConfig(updated)
        _message.value = "تم حفظ مفاتيح الـ APIs بشكل دائم"
    }

    fun addDataSource(
        name: String,
        uri: String,
        protocol: StorageProtocol,
        scope: DataSourceScope,
        host: String? = null,
        share: String? = null,
        username: String? = null
    ) = viewModelScope.launch {
        dataSourceDao.upsert(
            DataSourceEntity(
                name = name.ifBlank { if (scope == DataSourceScope.MOVIES) "مسار أفلام" else "مسار مسلسلات" },
                protocol = protocol,
                scope = scope,
                rootUri = uri,
                host = host,
                shareName = share,
                username = username
            )
        )
        _message.value = "تمت إضافة المسار بنجاح"
    }

    fun deleteDataSource(source: DataSourceEntity) = viewModelScope.launch {
        dataSourceDao.delete(source)
        _message.value = "تم حذف المسار"
    }

    fun exportLibrary(format: String) = viewModelScope.launch {
        val movies = movieDao.getAllOwnedMovies()
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
        val (fileName, content) = when (format) {
            "HTML" -> "TMM_Catalog.html" to exporter.exportInteractiveHtmlCatalog(movies)
            "CSV" -> "TMM_Catalog.csv" to exporter.exportMoviesCsv(movies)
            else -> "TMM_Catalog.json" to exporter.exportMoviesJson(movies)
        }
        val outFile = File(dir, fileName)
        outFile.writeText(content)
        _message.value = "تم التصدير بنجاح: ${outFile.name}"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val sources by viewModel.dataSources.collectAsStateWithLifecycle()
    val serverRunning by viewModel.mediaServer.isRunning.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    var tmdbKey by remember(prefs.scraperConfig) { mutableStateOf(prefs.scraperConfig.tmdbApiKey) }
    var omdbKey by remember(prefs.scraperConfig) { mutableStateOf(prefs.scraperConfig.omdbApiKey) }
    var fanartKey by remember(prefs.scraperConfig) { mutableStateOf(prefs.scraperConfig.fanartApiKey) }
    var subdlKey by remember(prefs.scraperConfig) { mutableStateOf(prefs.scraperConfig.subdlApiKey) }
    var openSubsKey by remember(prefs.scraperConfig) { mutableStateOf(prefs.scraperConfig.openSubtitlesApiKey) }
    var traktId by remember(prefs.scraperConfig) { mutableStateOf(prefs.scraperConfig.traktClientId) }

    var pendingScope by remember { mutableStateOf(DataSourceScope.MOVIES) }
    var showNetworkDialogForScope by remember { mutableStateOf<DataSourceScope?>(null) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val label = uri.lastPathSegment?.substringAfterLast(':') ?: "مجلد"
            viewModel.addDataSource(label, uri.toString(), StorageProtocol.SAF_OTG, pendingScope)
        }
    }

    val hasAllFilesAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else true

    val movieSources = sources.filter { it.scope == DataSourceScope.MOVIES }
    val tvSources = sources.filter { it.scope == DataSourceScope.TV_SHOWS }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(title = { Text("الإعدادات والمصادر", fontWeight = FontWeight.Bold) })
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Storage Permission Card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            if (hasAllFilesAccess) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (hasAllFilesAccess) Color(0xFF22C55E) else Color(0xFFF59E0B)
                        )
                        Text(
                            if (hasAllFilesAccess) "صلاحية الوصول الكامل للملفات مفعّلة" else "مطلوب صلاحية الوصول الكامل للملفات (SD / OTG)",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (!hasAllFilesAccess && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Button(onClick = {
                            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        }) { Text("منح صلاحية الوصول للملفات") }
                    }
                }
            }

            // 2. Separate Movies Data Sources Card
            DataSourceSectionCard(
                title = "مسارات الأفلام (Movies Sources)",
                sources = movieSources,
                onPickFolder = {
                    pendingScope = DataSourceScope.MOVIES
                    folderPickerLauncher.launch(null)
                },
                onAddNetwork = { showNetworkDialogForScope = DataSourceScope.MOVIES },
                onDelete = viewModel::deleteDataSource
            )

            // 3. Separate TV Shows Data Sources Card
            DataSourceSectionCard(
                title = "مسارات المسلسلات (TV Shows Sources)",
                sources = tvSources,
                onPickFolder = {
                    pendingScope = DataSourceScope.TV_SHOWS
                    folderPickerLauncher.launch(null)
                },
                onAddNetwork = { showNetworkDialogForScope = DataSourceScope.TV_SHOWS },
                onDelete = viewModel::deleteDataSource
            )

            // 4. API Keys (Persisted in DataStore)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("مفاتيح المحركات المجانية (محفوظة تلقائياً)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = tmdbKey, onValueChange = { tmdbKey = it }, label = { Text("TMDB API Key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = omdbKey, onValueChange = { omdbKey = it }, label = { Text("OMDb API Key (IMDb/RT/Metacritic)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = fanartKey, onValueChange = { fanartKey = it }, label = { Text("Fanart.tv API Key (Clearlogo/Art)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = subdlKey, onValueChange = { subdlKey = it }, label = { Text("SubDL API Key (Subtitles)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = openSubsKey, onValueChange = { openSubsKey = it }, label = { Text("OpenSubtitles.com API Key (Hash Subtitles)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = traktId, onValueChange = { traktId = it }, label = { Text("Trakt.tv Client ID (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            viewModel.saveApiKeys(
                                prefs.scraperConfig.copy(
                                    tmdbApiKey = tmdbKey.trim(),
                                    omdbApiKey = omdbKey.trim(),
                                    fanartApiKey = fanartKey.trim(),
                                    subdlApiKey = subdlKey.trim(),
                                    openSubtitlesApiKey = openSubsKey.trim(),
                                    traktClientId = traktId.trim()
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("حفظ المفاتيح") }
                }
            }

            // 5. NFO Presets & Language
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("معيار ملفات NFO", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(NfoStandard.KODI_V21, NfoStandard.JELLYFIN, NfoStandard.EMBY, NfoStandard.PLEX, NfoStandard.INFUSE).forEach { std ->
                            FilterChip(
                                selected = prefs.nfoStandard == std,
                                onClick = { viewModel.setNfoStandard(std) },
                                label = { Text(std.name.replace("_", " ")) }
                            )
                        }
                    }
                    HorizontalDivider()
                    Button(onClick = viewModel::toggleRtl, modifier = Modifier.fillMaxWidth()) {
                        Text(if (prefs.isRtl) "التبديل إلى English (LTR)" else "التبديل إلى العربية (RTL)")
                    }
                }
            }

            // 6. Local Media Server & Template Exporter
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("سيرفر البث المحلي والتصدير", fontWeight = FontWeight.Bold)
                    Button(
                        onClick = { if (serverRunning) viewModel.mediaServer.stop() else viewModel.mediaServer.start(8089) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (serverRunning) "إيقاف سيرفر البث (Port 8089)" else "تشغيل سيرفر البث المحلي (HTTP/DLNA)")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { viewModel.exportLibrary("HTML") }, modifier = Modifier.weight(1f)) { Text("HTML") }
                        OutlinedButton(onClick = { viewModel.exportLibrary("CSV") }, modifier = Modifier.weight(1f)) { Text("CSV") }
                        OutlinedButton(onClick = { viewModel.exportLibrary("JSON") }, modifier = Modifier.weight(1f)) { Text("JSON") }
                    }
                }
            }
        }
    }

    showNetworkDialogForScope?.let { targetScope ->
        NetworkSourceDialog(
            scope = targetScope,
            onDismiss = { showNetworkDialogForScope = null },
            onConfirm = { name, proto, uri, host, share, user ->
                viewModel.addDataSource(name, uri, proto, targetScope, host, share, user)
                showNetworkDialogForScope = null
            }
        )
    }
}

@Composable
private fun DataSourceSectionCard(
    title: String,
    sources: List<DataSourceEntity>,
    onPickFolder: () -> Unit,
    onAddNetwork: () -> Unit,
    onDelete: (DataSourceEntity) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onPickFolder, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("مجلد محلي / OTG")
                }
                OutlinedButton(onClick = onAddNetwork, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Lan, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("SMB / SFTP")
                }
            }
            if (sources.isEmpty()) {
                Text("لم تتم إضافة أي مسار بعد", style = MaterialTheme.typography.bodySmall)
            } else {
                sources.forEach { src ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("${src.name} [${src.protocol.name}]", fontWeight = FontWeight.SemiBold)
                            Text(src.rootUri, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        IconButton(onClick = { onDelete(src) }) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkSourceDialog(
    scope: DataSourceScope,
    onDismiss: () -> Unit,
    onConfirm: (String, StorageProtocol, String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf(if (scope == DataSourceScope.MOVIES) "أفلام الشبكة" else "مسلسلات الشبكة") }
    var protocol by remember { mutableStateOf(StorageProtocol.SMB) }
    var host by remember { mutableStateOf("192.168.1.10") }
    var share by remember { mutableStateOf(if (scope == DataSourceScope.MOVIES) "Movies" else "TVShows") }
    var username by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة مسار شبكة (${if (scope == DataSourceScope.MOVIES) "أفلام" else "مسلسلات"})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(StorageProtocol.SMB, StorageProtocol.SFTP, StorageProtocol.WEBDAV).forEach { p ->
                        FilterChip(selected = protocol == p, onClick = { protocol = p }, label = { Text(p.name) })
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("الاسم") }, singleLine = true)
                OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("عنوان السيرفر / IP") }, singleLine = true)
                OutlinedTextField(value = share, onValueChange = { share = it }, label = { Text("المجلد المشارك (Share / Path)") }, singleLine = true)
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("اسم المستخدم (اختياري)") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = {
                val uri = when (protocol) {
                    StorageProtocol.SMB -> "smb://${host.trim()}/${share.trim().trimStart('/')}"
                    StorageProtocol.SFTP -> "sftp://${host.trim()}:22/${share.trim().trimStart('/')}"
                    else -> "https://${host.trim()}/${share.trim().trimStart('/')}"
                }
                onConfirm(name.trim(), protocol, uri, host.trim(), share.trim(), username.trim())
            }) { Text("إضافة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
