package com.tmmdroid.ultimate.feature.movies

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tmmdroid.ultimate.core.database.entity.MovieEntity
import com.tmmdroid.ultimate.core.model.ScraperMixConfig
import com.tmmdroid.ultimate.core.ui.CompletenessDots
import com.tmmdroid.ultimate.core.ui.MediaTechRow

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MoviesScreen(
    isExpandedScreen: Boolean,
    scraperConfig: ScraperMixConfig,
    viewModel: MoviesViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedMovie = state.movies.firstOrNull { it.id == state.selectedMovieId }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        // Top Search + Quick Filter + View Toggle Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = state.filter.searchQuery,
                onValueChange = viewModel::updateSearch,
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("بحث لحظي في الأفلام (FTS)...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
            )
            IconButton(onClick = viewModel::toggleViewMode) {
                Icon(
                    if (state.isGridMode) Icons.Default.ViewList else Icons.Default.GridView,
                    contentDescription = "تبديل العرض"
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Quick Multi-Criteria Filter Chips
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.filter.videoFormat == "2160p",
                onClick = { viewModel.updateFilter { it.copy(videoFormat = if (it.videoFormat == "2160p") null else "2160p") } },
                label = { Text("4K / 2160p") }
            )
            FilterChip(
                selected = state.filter.missingNfoOnly,
                onClick = { viewModel.updateFilter { it.copy(missingNfoOnly = !it.missingNfoOnly) } },
                label = { Text("بدون NFO") }
            )
            FilterChip(
                selected = state.filter.missingSubtitleOnly,
                onClick = { viewModel.updateFilter { it.copy(missingSubtitleOnly = !it.missingSubtitleOnly) } },
                label = { Text("بدون ترجمة") }
            )
            if (state.duplicates.isNotEmpty()) {
                AssistChip(
                    onClick = {},
                    label = { Text("مكرر: ${state.duplicates.size}") },
                    leadingIcon = { Icon(Icons.Default.Warning, contentDescription = null) }
                )
            }
        }

        // Bulk Editor Action Bar
        if (state.bulkSelectedIds.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(
                    modifier = Modifier.padding(8.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("محدد: ${state.bulkSelectedIds.size} فيلم", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { viewModel.bulkMarkWatched(true) }) { Text("تمت المشاهدة") }
                        TextButton(onClick = viewModel::clearBulkSelection) { Text("إلغاء") }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Master-Detail Adaptive Layout (Tablet/TV side-by-side, Phone single pane)
        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(modifier = Modifier.weight(if (isExpandedScreen && selectedMovie != null) 0.55f else 1f)) {
                if (state.isGridMode) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(150.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.movies, key = { it.id }) { movie ->
                            MovieCardItem(
                                movie = movie,
                                isSelected = movie.id == state.selectedMovieId || movie.id in state.bulkSelectedIds,
                                onClick = { viewModel.selectMovie(movie.id) },
                                onLongClick = { viewModel.toggleBulkSelection(movie.id) }
                            )
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.movies, key = { it.id }) { movie ->
                            MovieCardItem(
                                movie = movie,
                                isSelected = movie.id == state.selectedMovieId || movie.id in state.bulkSelectedIds,
                                onClick = { viewModel.selectMovie(movie.id) },
                                onLongClick = { viewModel.toggleBulkSelection(movie.id) }
                            )
                        }
                    }
                }
            }

            if (isExpandedScreen && selectedMovie != null) {
                MovieDetailPane(
                    movie = selectedMovie,
                    lockedFields = state.lockedFields,
                    isBusy = state.isBusy,
                    onToggleLock = { key -> viewModel.toggleFieldLock(selectedMovie.id, key) },
                    onScrape = { viewModel.scrapeSelectedMovie(scraperConfig) },
                    onProbeMediaInfo = viewModel::probeSelectedMediaInfo,
                    modifier = Modifier.weight(0.45f).fillMaxHeight()
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MovieCardItem(
    movie: MovieEntity,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "${movie.title} ${movie.year?.let { "($it)" }.orEmpty()}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                movie.primaryRating?.let {
                    Text(text = "★ ${String.format("%.1f", it)}", fontWeight = FontWeight.Bold)
                }
            }
            MediaTechRow(
                movie.primaryVideoFormat,
                movie.primaryVideoCodec,
                movie.primaryHdrFormat,
                movie.primaryAudioCodec,
                movie.primaryAudioChannels
            )
            CompletenessDots(movie.hasNfo, movie.hasPoster, movie.hasClearlogo, movie.hasSubtitle)
        }
    }
}

@Composable
private fun MovieDetailPane(
    movie: MovieEntity,
    lockedFields: Set<String>,
    isBusy: Boolean,
    onToggleLock: (String) -> Unit,
    onScrape: () -> Unit,
    onProbeMediaInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(movie.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (movie.tagline.isNotBlank()) Text(movie.tagline, style = MaterialTheme.typography.bodyMedium)
            if (movie.plot.isNotBlank()) Text(movie.plot, style = MaterialTheme.typography.bodySmall)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onScrape, enabled = !isBusy) { Text("سحب البيانات + NFO") }
                OutlinedButton(onClick = onProbeMediaInfo, enabled = !isBusy) { Text("فحص MediaInfo") }
            }

            HorizontalDivider()
            Text("قفل الحقول (Field Locking)", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("title" to "العنوان", "plot" to "القصة", "artwork" to "الصور", "ratings" to "التقييمات").forEach { (key, label) ->
                    val locked = key in lockedFields
                    FilterChip(
                        selected = locked,
                        onClick = { onToggleLock(key) },
                        label = { Text(label) },
                        leadingIcon = { Icon(if (locked) Icons.Default.Lock else Icons.Default.LockOpen, null) }
                    )
                }
            }
        }
    }
}
