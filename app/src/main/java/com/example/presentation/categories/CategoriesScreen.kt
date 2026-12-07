package com.example.presentation.categories

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.presentation.components.CategoryIcon
import com.example.presentation.components.EmptyState
import com.example.presentation.home.HomeViewModel
import com.example.ui.theme.SwissArchival
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(
    homeViewModel: HomeViewModel,
    onNavigateBack: () -> Unit,
    onCategoryClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val categories by homeViewModel.categories.collectAsState()
    val categoryDocCounts by homeViewModel.categoryDocCounts.collectAsState()
    val scope = rememberCoroutineScope()
    val swiss = SwissArchival.palette
    var showAddDialog by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }
    var categoryError by remember { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = modifier.testTag("categories_screen"),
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
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        onClick = onNavigateBack,
                        shape = CircleShape,
                        color = swiss.paper,
                        border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = swiss.ink,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Column {
                        Text(
                            text = "Collections",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = swiss.ink
                            )
                        )
                        Text(
                            text = "${categories.size} ARCHIVAL FOLDERS",
                            style = SwissArchival.monoLabel(swiss.inkMuted, fontSizeSp = 9.5f)
                        )
                    }
                }
                HorizontalDivider(thickness = 0.75.dp, color = swiss.hairline)
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                shape = CircleShape,
                containerColor = swiss.accent,
                contentColor = swiss.onAccent,
                modifier = Modifier.testTag("add_category_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add category")
            }
        }
    ) { innerPadding ->
        if (categories.isEmpty()) {
            EmptyState(
                title = "No categories yet",
                message = "Create custom categories to organize your documents, or let DocMind organize them automatically.",
                actionButtonText = "Create Category",
                onActionClick = { showAddDialog = true },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(categories) { category ->
                    val count = categoryDocCounts[category.id] ?: category.documentCount
                    Surface(
                        onClick = { onCategoryClick(category.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(126.dp)
                            .testTag("category_grid_item_${category.id}"),
                        shape = SwissArchival.CardShape,
                        color = swiss.paper,
                        border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(swiss.paperSubtle)
                                    .border(0.75.dp, swiss.hairline, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                CategoryIcon(
                                    iconName = category.iconName,
                                    modifier = Modifier.size(20.dp),
                                    tint = swiss.accent
                                )
                            }

                            Column {
                                Text(
                                    text = category.name,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = swiss.ink,
                                        fontSize = 15.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "$count DOCUMENTS",
                                    style = SwissArchival.monoLabel(
                                        color = swiss.inkMuted,
                                        fontSizeSp = 9.5f
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = swiss.paper,
            title = { Text("New Category", color = swiss.ink) },
            text = {
                Column {
                    OutlinedTextField(
                        value = newCategoryName,
                        onValueChange = {
                            newCategoryName = it
                            categoryError = null
                        },
                        label = { Text("Category Name") },
                        isError = categoryError != null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (categoryError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = categoryError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = swiss.danger
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = newCategoryName.trim()
                        if (name.isBlank()) {
                            categoryError = "Category name cannot be empty."
                        } else {
                            scope.launch {
                                homeViewModel.createCategory(name)
                                    .onSuccess {
                                        showAddDialog = false
                                        newCategoryName = ""
                                        categoryError = null
                                    }
                                    .onFailure { error ->
                                        categoryError = error.message ?: "Could not create category."
                                    }
                            }
                        }
                    }
                ) {
                    Text("Create", color = swiss.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
