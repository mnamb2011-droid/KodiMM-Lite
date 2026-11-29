package com.tmmdroid.ultimate.feature.moviesets

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tmmdroid.ultimate.core.database.dao.MovieSetDao
import com.tmmdroid.ultimate.core.database.relation.MovieSetWithMovies
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MovieSetsViewModel @Inject constructor(
    movieSetDao: MovieSetDao
) : ViewModel() {
    val sets: StateFlow<List<MovieSetWithMovies>> = movieSetDao.observeAllSetsWithMovies()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

@Composable
fun MovieSetsScreen(viewModel: MovieSetsViewModel = hiltViewModel()) {
    val sets by viewModel.sets.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(sets, key = { it.movieSet.id }) { item ->
            val owned = item.movies.count { !it.isMissingInSet }
            val missing = item.movies.count { it.isMissingInSet }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(item.movieSet.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("موجود: $owned | ناقص في السلسلة: $missing", style = MaterialTheme.typography.bodySmall)
                    item.movies.forEach { m ->
                        Text(
                            text = if (m.isMissingInSet) "• ${m.title} (${m.year ?: ""}) [ناقص]" else "• ${m.title} (${m.year ?: ""})",
                            modifier = Modifier.alpha(if (m.isMissingInSet) 0.45f else 1f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}
