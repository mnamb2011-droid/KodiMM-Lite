package com.tmmdroid.ultimate.feature.movies

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.tmmdroid.ultimate.core.database.entity.ArtworkEntity
import com.tmmdroid.ultimate.core.database.entity.MovieEntity
import com.tmmdroid.ultimate.core.database.entity.RatingEntity
import com.tmmdroid.ultimate.core.database.relation.MediaFileWithStreams
import com.tmmdroid.ultimate.core.model.HdrFormat
import com.tmmdroid.ultimate.core.model.MediaFileType
import com.tmmdroid.ultimate.core.subtitles.SubtitleResult
import com.tmmdroid.ultimate.core.ui.CompletenessDots
import com.tmmdroid.ultimate.core.ui.MediaTechRow

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MoviesScreen(
    isExpandedScreen: Boolean,
    onOpenSettings: () -> Unit = {},
    onStartScan: () -> Unit = {},
    viewModel: MoviesViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedMovie = state.movies.firstOrNull { it.id == state.selectedMovieId }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showSubtitlesDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatus()
        }
    }

    // On Phone (compact screen): show full-screen MovieDetailPane when a movie is selected
    if (!isExpandedScreen && selectedMovie != null) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text(selectedMovie.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = { viewModel.selectMovie(null) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                        }
                    }
                )
            }
        ) { pad ->
            MovieDetailPane(
                movie = selectedMovie,
                ratings = state.selectedRatings,
                artworks = state.selectedArtworks,
                mediaFiles = state.selectedMediaFiles,
                lockedFields = state.lockedFields,
                isBusy = state.isBusy,
                onToggleLock = { key -> viewModel.toggleFieldLock(selectedMovie.id, key) },
                onScrape = viewModel::scrapeSelectedMovie,
                onProbeMediaInfo = viewModel::probeSelectedMediaInfo,
                onSearchSubtitles = {
                    viewModel.searchSubtitlesForSelected()
                    showSubtitlesDialog = true
                },
                modifier = Modifier.padding(pad).fillMaxSize()
            )
        }
    } else {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text("الأفلام (${state.movies.size})", fontWeight = FontWeight.Bold) },
                    actions = {
                        IconButton(onClick = { showFilterSheet = true }) {
                            Icon(Icons.Default.FilterList, contentDescription = "فلترة متقدمة")
                        }
                        IconButton(onClick = viewModel::toggleViewMode) {
                            Icon(
                                if (state.isGridMode) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                                contentDescription = "تبديل العرض"
                            )
                        }
                        IconButton(onClick = onStartScan) {
                            Icon(Icons.Default.Refresh, contentDescription = "فحص المكتبة")
                        }
                    }
                )
            }
        ) { pad ->
            Column(modifier = Modifier.padding(pad).fillMaxSize().padding(horizontal = 12.dp)) {
                OutlinedTextField(
                    value = state.filter.searchQuery,
                    onValueChange = viewModel::updateSearch,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("بحث لحظي بالعربي أو الإنجليزي (FTS)...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.filter.searchQuery.isNotBlank()) {
                            IconButton(onClick = { viewModel.updateSearch("") }) {
                                Icon(Icons.Default.Close, contentDescription = null)
                            }
                        }
                    }
                )

                Spacer(Modifier.height(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.filter.videoFormat == "2160p",
                        onClick = { viewModel.updateFilter { it.copy(videoFormat = if (it.videoFormat == "2160p") null else "2160p") } },
                        label = { Text("4K") }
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
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = { viewModel.bulkMarkWatched(true) }) { Text("شاهدته") }
                                TextButton(onClick = { viewModel.bulkMarkWatched(false) }) { Text("غير مشاهد") }
                                TextButton(onClick = viewModel::clearBulkSelection) { Text("إلغاء") }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                if (state.movies.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Card(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Movie, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("مكتبة الأفلام فارغة حالياً", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "أضف مسار مجلد الأفلام (الذاكرة، SD، USB OTG، أو SMB/SFTP) من الإعدادات ثم اضغط فحص المكتبة.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = onOpenSettings) { Text("إضافة مسار الأفلام") }
                                    OutlinedButton(onClick = onStartScan) { Text("فحص الآن") }
                                }
                            }
                        }
                    }
                } else {
                    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(modifier = Modifier.weight(if (isExpandedScreen && selectedMovie != null) 0.52f else 1f)) {
                            if (state.isGridMode) {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(155.dp),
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
                                ratings = state.selectedRatings,
                                artworks = state.selectedArtworks,
                                mediaFiles = state.selectedMediaFiles,
                                lockedFields = state.lockedFields,
                                isBusy = state.isBusy,
                                onToggleLock = { key -> viewModel.toggleFieldLock(selectedMovie.id, key) },
                                onScrape = viewModel::scrapeSelectedMovie,
                                onProbeMediaInfo = viewModel::probeSelectedMediaInfo,
                                onSearchSubtitles = {
                                    viewModel.searchSubtitlesForSelected()
                                    showSubtitlesDialog = true
                                },
                                modifier = Modifier.weight(0.48f).fillMaxHeight()
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        ModalBottomSheet(onDismissRequest = { showFilterSheet = false }) {
            Column(
                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("الفلتر المركّب (Multi-Criteria Filter)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("2160p", "1080p", "720p").forEach { res ->
                        FilterChip(
                            selected = state.filter.videoFormat == res,
                            onClick = { viewModel.updateFilter { it.copy(videoFormat = if (it.videoFormat == res) null else res) } },
                            label = { Text(res) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("AV1", "HEVC", "H.264").forEach { codec ->
                        FilterChip(
                            selected = state.filter.videoCodec == codec,
                            onClick = { viewModel.updateFilter { it.copy(videoCodec = if (it.videoCodec == codec) null else codec) } },
                            label = { Text(codec) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(HdrFormat.HDR10, HdrFormat.DOLBY_VISION, HdrFormat.HDR10_PLUS).forEach { hdr ->
                        FilterChip(
                            selected = state.filter.hdrFormat == hdr,
                            onClick = { viewModel.updateFilter { it.copy(hdrFormat = if (it.hdrFormat == hdr) null else hdr) } },
                            label = { Text(hdr.name.replace("_", " ")) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.filter.watched == true,
                        onClick = { viewModel.updateFilter { it.copy(watched = if (it.watched == true) null else true) } },
                        label = { Text("تمت المشاهدة") }
                    )
                    FilterChip(
                        selected = state.filter.missingPosterOnly,
                        onClick = { viewModel.updateFilter { it.copy(missingPosterOnly = !it.missingPosterOnly) } },
                        label = { Text("بدون بوستر") }
                    )
                    FilterChip(
                        selected = state.filter.missingClearlogoOnly,
                        onClick = { viewModel.updateFilter { it.copy(missingClearlogoOnly = !it.missingClearlogoOnly) } },
                        label = { Text("بدون Clearlogo") }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { viewModel.clearFilters(); showFilterSheet = false }) { Text("مسح الكل") }
                    Button(onClick = { showFilterSheet = false }) { Text("تطبيق") }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showSubtitlesDialog) {
        AlertDialog(
            onDismissRequest = { showSubtitlesDialog = false },
            title = { Text("ترجمات OpenSubtitles & SubDL") },
            text = {
                if (state.isBusy) {
                    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (state.subtitleResults.isEmpty()) {
                    Text("لا توجد نتائج. تأكد من سحب بيانات الفيلم أولاً وإضافة مفاتيح OpenSubtitles / SubDL في الإعدادات.")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.subtitleResults) { sub: SubtitleResult ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(10.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("[${sub.languageIso.uppercase()}] ${sub.provider}", fontWeight = FontWeight.Bold)
                                        if (sub.isHashMatch) {
                                            Text("✓ Hash 100%", color = Color(0xFF22C55E), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Text(sub.releaseName, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSubtitlesDialog = false }) { Text("إغلاق") }
            }
        )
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
        Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(width = 54.dp, height = 80.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "${movie.title} ${movie.year?.let { "($it)" }.orEmpty()}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    movie.primaryRating?.let {
                        Text(text = "★ ${String.format("%.1f", it)}", fontWeight = FontWeight.Bold, color = Color(0xFFFBBF24))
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
}

@Composable
private fun MovieDetailPane(
    movie: MovieEntity,
    ratings: List<RatingEntity>,
    artworks: List<ArtworkEntity>,
    mediaFiles: List<MediaFileWithStreams>,
    lockedFields: Set<String>,
    isBusy: Boolean,
    onToggleLock: (String) -> Unit,
    onScrape: () -> Unit,
    onProbeMediaInfo: () -> Unit,
    onSearchSubtitles: () -> Unit,
    modifier: Modifier = Modifier
) {
    val posterUrl = artworks.firstOrNull { it.artworkType == MediaFileType.POSTER }?.remoteUrl
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = posterUrl,
                    contentDescription = movie.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 100.dp, height = 150.dp).clip(RoundedCornerShape(10.dp))
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(movie.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (movie.originalTitle.isNotBlank() && movie.originalTitle != movie.title) {
                    Text(movie.originalTitle, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    listOfNotNull(
                        movie.year?.toString(),
                        movie.runtimeMinutes?.let { "$it دقيقة" },
                        movie.certification.takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall
                )
                if (movie.genres.isNotEmpty()) {
                    Text(movie.genres.joinToString("، "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        if (ratings.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ratings.forEach { r ->
                    AssistChip(onClick = {}, label = { Text("${r.source.uppercase()}: ${r.value}/${r.maxValue}") })
                }
            }
        }

        if (movie.plot.isNotBlank()) {
            Text(movie.plot, style = MaterialTheme.typography.bodyMedium)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = onScrape, enabled = !isBusy, modifier = Modifier.weight(1f)) {
                Text("سحب + NFO")
            }
            OutlinedButton(onClick = onProbeMediaInfo, enabled = !isBusy, modifier = Modifier.weight(1f)) {
                Text("MediaInfo")
            }
        }

        Button(
            onClick = onSearchSubtitles,
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
        ) {
            Icon(Icons.Default.Subtitles, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("بحث وتحميل الترجمات (OpenSubtitles & SubDL)")
        }

        // Deep MediaInfo Streams Card
        val primaryVideo = mediaFiles.firstOrNull { it.videoStreams.isNotEmpty() }
        if (primaryVideo != null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("البيانات التقنية (MediaInfo)", fontWeight = FontWeight.Bold)
                    primaryVideo.videoStreams.forEach { v ->
                        Text("فيديو: ${v.resolutionLabel} (${v.width}x${v.height}) • ${v.codec} • ${v.bitDepth}-bit • ${v.hdrFormat.name}", style = MaterialTheme.typography.bodySmall)
                    }
                    primaryVideo.audioStreams.forEach { a ->
                        Text("صوت: ${a.codec} ${a.channelLayout} (${a.languageIso})", style = MaterialTheme.typography.bodySmall)
                    }
                    primaryVideo.subtitleStreams.forEach { s ->
                        Text("ترجمة: ${s.codec} (${s.languageIso})", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        HorizontalDivider()
        Text("قفل الحقول (Field Locking)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("title" to "العنوان", "plot" to "القصة", "artwork" to "الصور", "ratings" to "التقييم").forEach { (key, label) ->
                val locked = key in lockedFields
                FilterChip(
                    selected = locked,
                    onClick = { onToggleLock(key) },
                    label = { Text(label) },
                    leadingIcon = { Icon(if (locked) Icons.Default.Lock else Icons.Default.LockOpen, null, modifier = Modifier.size(16.dp)) }
                )
            }
        }
    }
}
