package com.tmmdroid.ultimate.feature.renamer

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tmmdroid.ultimate.core.database.dao.MovieDao
import com.tmmdroid.ultimate.core.model.RenamerTemplateConfig
import com.tmmdroid.ultimate.core.renamer.RenamePreviewItem
import com.tmmdroid.ultimate.core.renamer.RenamerService
import com.tmmdroid.ultimate.core.server.LiveConsoleLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RenamerViewModel @Inject constructor(
    private val movieDao: MovieDao,
    private val renamerService: RenamerService,
    private val console: LiveConsoleLogger
) : ViewModel() {
    private val _config = MutableStateFlow(RenamerTemplateConfig())
    val config: StateFlow<RenamerTemplateConfig> = _config.asStateFlow()

    private val _diffs = MutableStateFlow<List<RenamePreviewItem>>(emptyList())
    val diffs: StateFlow<List<RenamePreviewItem>> = _diffs.asStateFlow()

    fun updateFolderPattern(p: String) { _config.value = _config.value.copy(movieFolderPattern = p) }
    fun updateFilePattern(p: String) { _config.value = _config.value.copy(movieFilePattern = p) }

    fun runDryPreview() = viewModelScope.launch {
        val movies = movieDao.getAllOwnedMovies()
        _diffs.value = renamerService.previewMovieRenames(movies, _config.value)
        console.info("Renamer", "Dry-Run generated ${_diffs.value.size} rename operations")
    }

    fun executeRenames() = viewModelScope.launch {
        val batchId = renamerService.executeRenames(_diffs.value)
        console.info("Renamer", "Executed rename batch $batchId")
        _diffs.value = emptyList()
    }

    fun rollbackLastBatch() = viewModelScope.launch {
        val count = renamerService.rollbackLatestBatch()
        console.info("Renamer", "Rolled back $count items safely")
    }
}

@Composable
fun RenamerScreen(viewModel: RenamerViewModel = hiltViewModel()) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val diffs by viewModel.diffs.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = config.movieFolderPattern,
            onValueChange = viewModel::updateFolderPattern,
            label = { Text("قالب المجلد (Folder Pattern)") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = config.movieFilePattern,
            onValueChange = viewModel::updateFilePattern,
            label = { Text("قالب الملف (File Pattern)") },
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = viewModel::runDryPreview) { Text("معاينة حية (Dry Run)") }
            Button(onClick = viewModel::executeRenames, enabled = diffs.isNotEmpty()) { Text("تنفيذ (${diffs.size})") }
            OutlinedButton(onClick = viewModel::rollbackLastBatch) { Text("تراجع (Undo)") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(diffs) { diff ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("القديم: ${diff.oldUri.substringAfterLast('/')}", style = MaterialTheme.typography.bodySmall)
                        Text("الجديد: ${diff.newUri.substringAfterLast('/')}", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
