package com.example.presentation.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.SearchResult
import com.example.presentation.components.DocumentThumbnailView
import com.example.presentation.components.EmptyState
import com.example.ui.theme.SwissArchival
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    initialQuery: String? = null,
    initialCategoryId: Long? = null,
    onNavigateBack: () -> Unit,
    onNavigateToDocument: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val swiss = SwissArchival.palette

    LaunchedEffect(initialQuery, initialCategoryId) {
        if (initialCategoryId != null) {
            viewModel.setSelectedCategory(initialCategoryId)
        }
        if (initialQuery != null) {
            viewModel.onQueryChange(initialQuery)
        } else if (!uiState.isSearching && uiState.results.isEmpty()) {
            viewModel.onQueryChange("")
        }
    }

    Scaffold(
        modifier = modifier.testTag("search_screen"),
        containerColor = swiss.canvas,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(swiss.canvas)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = onNavigateBack,
                        shape = CircleShape,
                        color = swiss.paper,
                        border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = swiss.ink,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = SwissArchival.PillShape,
                        color = swiss.paper,
                        border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
                    ) {
                        OutlinedTextField(
                            value = uiState.query,
                            onValueChange = { viewModel.onQueryChange(it) },
                            placeholder = {
                                Text(
                                    "Search your documents...",
                                    color = swiss.inkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = null, tint = swiss.accent, modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = {
                                if (uiState.query.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.onQueryChange("") }) {
                                        Icon(Icons.Default.Clear, contentDescription = "Clear", tint = swiss.inkSecondary)
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("search_text_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = swiss.ink,
                                unfocusedTextColor = swiss.ink,
                                cursorColor = swiss.accent
                            )
                        )
                    }
                }

                // Swiss Archival Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SwissSearchChip(
                        label = "AI Semantic",
                        selected = uiState.isSemanticMode,
                        icon = Icons.Default.AutoAwesome,
                        onClick = { viewModel.toggleSemanticMode() }
                    )
                    SwissSearchChip(
                        label = "Favorites",
                        selected = uiState.isFavoritesOnly,
                        icon = Icons.Default.Star,
                        onClick = { viewModel.toggleFavoritesOnly() }
                    )
                    SwissSearchChip(
                        label = "Expiring",
                        selected = uiState.isExpiringOnly,
                        icon = Icons.Default.Warning,
                        onClick = { viewModel.toggleExpiringOnly() }
                    )

                    categories.forEach { category ->
                        SwissSearchChip(
                            label = category.name,
                            selected = uiState.selectedCategoryId == category.id,
                            onClick = { viewModel.setCategoryFilter(category.id) }
                        )
                    }
                }

                if (uiState.isSearching) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = swiss.accent,
                        trackColor = swiss.hairlineSubtle
                    )
                } else {
                    HorizontalDivider(thickness = 0.75.dp, color = swiss.hairline)
                }
            }
        }
    ) { innerPadding ->
        if (uiState.results.isEmpty() && !uiState.isSearching) {
            EmptyState(
                title = "No documents found",
                message = if (uiState.query.isNotBlank())
                    "No vault entries match '${uiState.query}'. Try searching by category, key topics, or date."
                else "No documents available under the selected filters.",
                icon = Icons.Default.Search,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        text = "${uiState.results.size} RESULTS FOUND",
                        style = SwissArchival.monoLabel(
                            color = swiss.inkMuted,
                            fontSizeSp = 10f,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                items(uiState.results) { result ->
                    SearchResultCard(
                        result = result,
                        onClick = { onNavigateToDocument(result.document.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SwissSearchChip(
    label: String,
    selected: Boolean,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val swiss = SwissArchival.palette
    Surface(
        onClick = onClick,
        shape = SwissArchival.PillShape,
        color = if (selected) swiss.ink else swiss.paper,
        border = BorderStroke(SwissArchival.HairlineWidth, if (selected) swiss.ink else swiss.hairline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) swiss.accent else swiss.inkSecondary,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) swiss.canvas else swiss.inkSecondary
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
fun SearchResultCard(
    result: SearchResult,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val swiss = SwissArchival.palette
    val doc = result.document

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("search_result_${doc.id}"),
        shape = SwissArchival.CardShape,
        color = swiss.paper,
        border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 34.dp, height = 44.dp)
                            .clip(SwissArchival.MiniCoverShape)
                            .background(swiss.paperSubtle)
                            .border(0.75.dp, swiss.hairline, SwissArchival.MiniCoverShape)
                            .padding(2.dp)
                    ) {
                        DocumentThumbnailView(
                            fileUri = doc.fileUri,
                            mimeType = doc.mimeType,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 3.dp
                        )
                    }
                    Column {
                        Text(
                            text = doc.name,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = swiss.ink
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${doc.categoryName.uppercase(Locale.getDefault())} · ${doc.formattedSize}",
                            style = SwissArchival.monoLabel(
                                color = swiss.inkMuted,
                                fontSizeSp = 9.5f
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    color = swiss.accentSubtle,
                    border = BorderStroke(0.75.dp, swiss.accentBorder),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = result.matchReason.uppercase(Locale.getDefault()),
                        style = SwissArchival.monoLabel(
                            color = swiss.accent,
                            fontSizeSp = 8.5f,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (result.matchingSnippet.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = swiss.paperSubtle,
                    border = BorderStroke(0.75.dp, swiss.hairlineSubtle),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = result.matchingSnippet,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = swiss.inkSecondary,
                            lineHeight = 17.sp
                        ),
                        modifier = Modifier.padding(10.dp),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
