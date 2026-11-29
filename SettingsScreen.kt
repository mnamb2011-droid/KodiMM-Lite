package com.tmmdroid.ultimate.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tmmdroid.ultimate.core.database.dao.DataSourceDao
import com.tmmdroid.ultimate.core.database.entity.DataSourceEntity
import com.tmmdroid.ultimate.core.model.DataSourceScope
import com.tmmdroid.ultimate.core.model.ScraperMixConfig
import com.tmmdroid.ultimate.core.model.StorageProtocol
import com.tmmdroid.ultimate.core.server.LocalMediaServer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val dataSourceDao: DataSourceDao,
    val mediaServer: LocalMediaServer
) : ViewModel() {
    val dataSources = dataSourceDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _scraperConfig = MutableStateFlow(ScraperMixConfig())
    val scraperConfig: StateFlow<ScraperMixConfig> = _scraperConfig.asStateFlow()

    fun updateTmdbKey(k: String) { _scraperConfig.value = _scraperConfig.value.copy(tmdbApiKey = k) }
    fun updateOmdbKey(k: String) { _scraperConfig.value = _scraperConfig.value.copy(omdbApiKey = k) }
    fun updateFanartKey(k: String) { _scraperConfig.value = _scraperConfig.value.copy(fanartApiKey = k) }
    fun updateSubdlKey(k: String) { _scraperConfig.value = _scraperConfig.value.copy(subdlApiKey = k) }

    fun addQuickDataSource(name: String, uri: String, protocol: StorageProtocol, scope: DataSourceScope) =
        viewModelScope.launch {
            dataSourceDao.upsert(DataSourceEntity(name = name, protocol = protocol, scope = scope, rootUri = uri))
        }
}

@Composable
fun SettingsScreen(
    isRtl: Boolean,
    onToggleLanguage: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val cfg by viewModel.scraperConfig.collectAsStateWithLifecycle()
    val serverRunning by viewModel.mediaServer.isRunning.collectAsStateWithLifecycle()
    val sources by viewModel.dataSources.collectAsStateWithLifecycle()
    var newSourceUri by remember { mutableStateOf("smb://192.168.1.10/Movies") }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("اللغة والواجهة (RTL / LTR)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Button(onClick = onToggleLanguage) {
            Text(if (isRtl) "التبديل إلى English (LTR)" else "التبديل إلى العربية (RTL)")
        }

        HorizontalDivider()
        Text("مفاتيح الـ APIs المجانية (Universal Scraper)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = cfg.tmdbApiKey, onValueChange = viewModel::updateTmdbKey, label = { Text("TMDB API Key (Free)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = cfg.omdbApiKey, onValueChange = viewModel::updateOmdbKey, label = { Text("OMDb API Key (1000/day Free)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = cfg.fanartApiKey, onValueChange = viewModel::updateFanartKey, label = { Text("Fanart.tv API Key (Free)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = cfg.subdlApiKey, onValueChange = viewModel::updateSubdlKey, label = { Text("SubDL API Key (Free)") }, modifier = Modifier.fillMaxWidth())

        HorizontalDivider()
        Text("مصادر التخزين والشبكة (Local / OTG / SMB / SFTP / WebDAV)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = newSourceUri, onValueChange = { newSourceUri = it }, label = { Text("مسار المصدر (URI)") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            val proto = when {
                newSourceUri.startsWith("smb://") -> StorageProtocol.SMB
                newSourceUri.startsWith("sftp://") -> StorageProtocol.SFTP
                newSourceUri.startsWith("http") -> StorageProtocol.WEBDAV
                else -> StorageProtocol.LOCAL
            }
            viewModel.addQuickDataSource("مصدر ${sources.size + 1}", newSourceUri, proto, DataSourceScope.MOVIES)
        }) { Text("إضافة مصدر مكتبة") }
        sources.forEach { src ->
            Text("• ${src.name} [${src.protocol.name}]: ${src.rootUri}", style = MaterialTheme.typography.bodySmall)
        }

        HorizontalDivider()
        Text("سيرفر البث المحلي (Ktor HTTP/DLNA)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Button(onClick = { if (serverRunning) viewModel.mediaServer.stop() else viewModel.mediaServer.start(8089) }) {
            Text(if (serverRunning) "إيقاف السيرفر (Port 8089)" else "تشغيل سيرفر البث المحلي")
        }
    }
}
