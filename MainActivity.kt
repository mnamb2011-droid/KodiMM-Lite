package com.tmmdroid.ultimate

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.tmmdroid.ultimate.core.database.prefs.AppPreferencesState
import com.tmmdroid.ultimate.core.database.prefs.TmmSettingsRepository
import com.tmmdroid.ultimate.core.ui.TmmDroidTheme
import com.tmmdroid.ultimate.feature.movies.MoviesScreen
import com.tmmdroid.ultimate.feature.moviesets.MovieSetsScreen
import com.tmmdroid.ultimate.feature.renamer.RenamerScreen
import com.tmmdroid.ultimate.feature.settings.SettingsScreen
import com.tmmdroid.ultimate.feature.tasks.LibraryScanWorker
import com.tmmdroid.ultimate.feature.tasks.TasksScreen
import com.tmmdroid.ultimate.feature.tvshows.TvShowsScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

private enum class TmmDestination(val labelRes: Int, val icon: ImageVector) {
    MOVIES(R.string.nav_movies, Icons.Default.Movie),
    SETS(R.string.nav_sets, Icons.Default.CollectionsBookmark),
    TV(R.string.nav_tv, Icons.Default.Tv),
    RENAMER(R.string.nav_renamer, Icons.Default.DriveFileRenameOutline),
    TASKS(R.string.nav_tasks, Icons.Default.Terminal),
    SETTINGS(R.string.nav_settings, Icons.Default.Settings)
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settingsRepo: TmmSettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val prefs by settingsRepo.preferences.collectAsStateWithLifecycle(initialValue = AppPreferencesState())
            var currentTab by remember { mutableStateOf(TmmDestination.MOVIES) }
            val screenWidthDp = LocalConfiguration.current.screenWidthDp
            val isExpanded = screenWidthDp >= 720

            val triggerScan = {
                WorkManager.getInstance(applicationContext)
                    .enqueue(OneTimeWorkRequestBuilder<LibraryScanWorker>().build())
                currentTab = TmmDestination.TASKS
            }

            TmmDroidTheme(isRtl = prefs.isRtl) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    if (isExpanded) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            NavigationRail {
                                TmmDestination.entries.forEach { dest ->
                                    NavigationRailItem(
                                        selected = currentTab == dest,
                                        onClick = { currentTab = dest },
                                        icon = { Icon(dest.icon, contentDescription = null) },
                                        label = { Text(stringResource(dest.labelRes)) }
                                    )
                                }
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                TmmTabContent(
                                    tab = currentTab,
                                    isExpanded = isExpanded,
                                    onOpenSettings = { currentTab = TmmDestination.SETTINGS },
                                    onStartScan = triggerScan
                                )
                            }
                        }
                    } else {
                        Scaffold(
                            bottomBar = {
                                NavigationBar {
                                    TmmDestination.entries.forEach { dest ->
                                        NavigationBarItem(
                                            selected = currentTab == dest,
                                            onClick = { currentTab = dest },
                                            icon = { Icon(dest.icon, contentDescription = null) },
                                            label = { Text(stringResource(dest.labelRes)) }
                                        )
                                    }
                                }
                            }
                        ) { padding ->
                            Box(modifier = Modifier.padding(padding).fillMaxSize()) {
                                TmmTabContent(
                                    tab = currentTab,
                                    isExpanded = isExpanded,
                                    onOpenSettings = { currentTab = TmmDestination.SETTINGS },
                                    onStartScan = triggerScan
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TmmTabContent(
    tab: TmmDestination,
    isExpanded: Boolean,
    onOpenSettings: () -> Unit,
    onStartScan: () -> Unit
) {
    when (tab) {
        TmmDestination.MOVIES -> MoviesScreen(
            isExpandedScreen = isExpanded,
            onOpenSettings = onOpenSettings,
            onStartScan = onStartScan
        )
        TmmDestination.SETS -> MovieSetsScreen()
        TmmDestination.TV -> TvShowsScreen()
        TmmDestination.RENAMER -> RenamerScreen()
        TmmDestination.TASKS -> TasksScreen()
        TmmDestination.SETTINGS -> SettingsScreen()
    }
}
