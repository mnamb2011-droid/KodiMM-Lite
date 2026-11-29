package com.tmmdroid.ultimate.feature.tvshows

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tmmdroid.ultimate.core.database.dao.TvShowDao
import com.tmmdroid.ultimate.core.database.entity.TvShowEntity
import com.tmmdroid.ultimate.core.database.relation.TvShowWithSeasonsAndEpisodes
import com.tmmdroid.ultimate.core.model.EpisodeOrderType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TvShowsViewModel @Inject constructor(
    private val tvShowDao: TvShowDao
) : ViewModel() {
    val shows: StateFlow<List<TvShowEntity>> = tvShowDao.observeAllShows()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val selectedShowId = MutableStateFlow<Long?>(null)
    val selectedHierarchy: StateFlow<TvShowWithSeasonsAndEpisodes?> = selectedShowId
        .flatMapLatest { id -> if (id == null) flowOf(null) else tvShowDao.observeShowHierarchy(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun selectShow(id: Long) { selectedShowId.value = id }

    fun setEpisodeOrder(show: TvShowEntity, order: EpisodeOrderType) = viewModelScope.launch {
        tvShowDao.upsertShow(show.copy(episodeOrder = order))
    }
}

@Composable
fun TvShowsScreen(viewModel: TvShowsViewModel = hiltViewModel()) {
    val shows by viewModel.shows.collectAsStateWithLifecycle()
    val hierarchy by viewModel.selectedHierarchy.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shows, key = { it.id }) { show ->
                Card(modifier = Modifier.fillMaxWidth().clickable { viewModel.selectShow(show.id) }) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(show.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "الحلقات الموجودة: ${show.totalEpisodesOwned} | الناقصة: ${show.totalEpisodesMissing} | الترتيب: ${show.episodeOrder.name}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        hierarchy?.let { tree ->
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EpisodeOrderType.entries.forEach { order ->
                    FilterChip(
                        selected = tree.tvShow.episodeOrder == order,
                        onClick = { viewModel.setEpisodeOrder(tree.tvShow, order) },
                        label = { Text(order.name) }
                    )
                }
            }
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tree.seasons.sortedBy { it.season.seasonNumber }.forEach { sw ->
                    item {
                        val seasonLabel = if (sw.season.seasonNumber == 0) "Season 00 (Specials)" else "Season ${sw.season.seasonNumber}"
                        Text(seasonLabel, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                    }
                    items(sw.episodes, key = { it.id }) { ep ->
                        val epCode = buildString {
                            append("S${ep.seasonNumber.toString().padStart(2, '0')}E${ep.episodeNumber.toString().padStart(2, '0')}")
                            ep.episodeEndNumber?.let { append("E${it.toString().padStart(2, '0')}") }
                        }
                        Text(
                            text = if (ep.isMissing) "$epCode - ${ep.title} [حلقة ناقصة]" else "$epCode - ${ep.title}",
                            modifier = Modifier.alpha(if (ep.isMissing) 0.45f else 1f).padding(start = 12.dp)
                        )
                    }
                }
            }
        }
    }
}
