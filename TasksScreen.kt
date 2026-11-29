package com.tmmdroid.ultimate.feature.tasks

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.tmmdroid.ultimate.core.database.dao.OperationsDao
import com.tmmdroid.ultimate.core.database.entity.TaskQueueEntity
import com.tmmdroid.ultimate.core.server.LiveConsoleLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class TasksViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    operationsDao: OperationsDao,
    val console: LiveConsoleLogger
) : ViewModel() {
    val tasks: StateFlow<List<TaskQueueEntity>> = operationsDao.observeTaskQueue()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun enqueueLibraryScan() {
        WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<LibraryScanWorker>().build())
    }

    fun cancelWork(uuid: String?) {
        uuid?.let { WorkManager.getInstance(context).cancelWorkById(UUID.fromString(it)) }
    }
}

@Composable
fun TasksScreen(viewModel: TasksViewModel = hiltViewModel()) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val logs by viewModel.console.logs.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = viewModel::enqueueLibraryScan) { Text("بدء فحص المكتبة الآن") }
            OutlinedButton(onClick = viewModel.console::clear) { Text("مسح السجل") }
        }
        Text("طابور العمليات (Task Queue)", fontWeight = FontWeight.Bold)
        LazyColumn(modifier = Modifier.weight(0.45f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(tasks, key = { it.id }) { task ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("${task.title} [${task.status.name}]", fontWeight = FontWeight.Bold)
                        if (task.progressTotal > 0) {
                            LinearProgressIndicator(
                                progress = { task.progressCurrent.toFloat() / task.progressTotal.toFloat() },
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(task.currentItemLabel, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = { viewModel.cancelWork(task.workManagerUuid) }) { Text("إيقاف") }
                        }
                    }
                }
            }
        }
        Text("سجل العمليات الحي (Live Console)", fontWeight = FontWeight.Bold)
        Card(modifier = Modifier.weight(0.55f).fillMaxWidth()) {
            LazyColumn(modifier = Modifier.padding(10.dp)) {
                items(logs) { entry ->
                    Text(
                        text = "[${entry.level}][${entry.tag}] ${entry.message}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}
