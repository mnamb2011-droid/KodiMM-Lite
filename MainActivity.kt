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
import com.tmmdroid.ultimate.core.model.ScraperMixConfig
import com.tmmdroid.ultimate.core.ui.TmmDroidTheme
import com.tmmdroid.ultimate.feature.movies.MoviesScreen
import com.tmmdroid.ultimate.feature.moviesets.MovieSetsScreen
import com.tmmdroid.ultimate.feature.renamer.RenamerScreen
import com.tmmdroid.ultimate.feature.settings.SettingsScreen
import com.tmmdroid.ultimate.feature.tasks.TasksScreen
import com.tmmdroid.ultimate.feature.tvshows.TvShowsScreen
import dagger.hilt.android.AndroidEntryPoint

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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var isRtl by remember { mutableStateOf(true) }
            var currentTab by remember { mutableStateOf(TmmDestination.MOVIES) }
            val screenWidthDp = LocalConfiguration.current.screenWidthDp
            val isExpanded = screenWidthDp >= 720

            TmmDroidTheme(isRtl = isRtl) {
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
                                TmmTabContent(currentTab, isExpanded, isRtl) { isRtl = !isRtl }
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
                                TmmTabContent(currentTab, isExpanded, isRtl) { isRtl = !isRtl }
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
    isRtl: Boolean,
    onToggleLanguage: () -> Unit
) {
    when (tab) {
        TmmDestination.MOVIES -> MoviesScreen(isExpandedScreen = isExpanded, scraperConfig = ScraperMixConfig())
        TmmDestination.SETS -> MovieSetsScreen()
        TmmDestination.TV -> TvShowsScreen()
        TmmDestination.RENAMER -> RenamerScreen()
        TmmDestination.TASKS -> TasksScreen()
        TmmDestination.SETTINGS -> SettingsScreen(isRtl = isRtl, onToggleLanguage = onToggleLanguage)
    }
}
