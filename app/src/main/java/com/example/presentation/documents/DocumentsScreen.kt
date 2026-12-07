package com.example.presentation.documents

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ingestion.DocumentFileUtils
import com.example.data.ingestion.DocumentSource
import com.example.domain.model.CategoryItem
import com.example.domain.model.DocumentItem
import com.example.presentation.components.DocumentThumbnailView
import com.example.presentation.components.DocumentTypeIcon
import com.example.presentation.components.EmptyState
import com.example.presentation.components.EmptyStateIllustration
import com.example.presentation.components.DocumentActionBottomSheet
import com.example.presentation.components.FileInfoBottomSheet
import com.example.presentation.components.FilesDateHeader
import com.example.presentation.components.FilesDocumentGridTile
import com.example.presentation.components.FilesDocumentRow
import com.example.presentation.home.HomeViewModel
import com.example.presentation.viewer.shareDocumentFile
import com.example.presentation.viewer.shareMultipleDocumentFiles
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.TopAppBarDefaults
import com.example.ui.theme.SwissArchival
import java.util.Locale

enum class DocumentSortOrder {
    DATE_DESC,
    DATE_ASC,
    NAME_ASC,
    NAME_DESC,
    SIZE_DESC,
    SIZE_ASC
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentsScreen(
    homeViewModel: HomeViewModel,
    onNavigateToDocument: (Long) -> Unit,
    onNavigateToSearch: (String?) -> Unit,
    onNavigateToScanner: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit = {},
    isTabActive: Boolean = true
) {
    val allDocs by homeViewModel.allDocuments.collectAsState()
    val archivedDocs by homeViewModel.archivedDocuments.collectAsState()
    val duplicatePrompt by homeViewModel.duplicatePromptState.collectAsState()
    val categories by homeViewModel.categories.collectAsState()
    val docPrefs by homeViewModel.documentPreferences.collectAsState()

    var selectedFilterTag by remember { mutableStateOf("ALL") }
    var isGridView by remember(docPrefs.defaultGridView) { mutableStateOf(docPrefs.defaultGridView) }
    var sortOrder by remember(docPrefs.defaultSort) {
        mutableStateOf(
            when (docPrefs.defaultSort) {
                com.example.data.preferences.DocumentSortOption.NAME -> DocumentSortOrder.NAME_ASC
                com.example.data.preferences.DocumentSortOption.SIZE -> DocumentSortOrder.SIZE_DESC
                else -> DocumentSortOrder.DATE_DESC
            }
        )
    }

    var showAddBottomSheet by remember { mutableStateOf(false) }
    val activeFilterCategoryId = remember(selectedFilterTag) {
        if (selectedFilterTag.startsWith("CAT_")) selectedFilterTag.removePrefix("CAT_").toLongOrNull() else null
    }
    var selectedImportCategoryId by remember(activeFilterCategoryId) { mutableStateOf<Long?>(activeFilterCategoryId) }
    var contextualDoc by remember { mutableStateOf<DocumentItem?>(null) }
    var showFileInfoSheet by remember { mutableStateOf(false) }
    var docForFileInfo by remember { mutableStateOf<DocumentItem?>(null) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var showMoveCategoryDialog by remember { mutableStateOf(false) }
    var showBatchMoveCategoryDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInputText by remember { mutableStateOf("") }
    var showTopOverflowMenu by remember { mutableStateOf(false) }

    var selectedDocIds by remember { mutableStateOf(setOf<Long>()) }
    val isSelectionMode = selectedDocIds.isNotEmpty()

    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState()
    val actionSheetState = rememberModalBottomSheetState()

    BackHandler(enabled = isTabActive && isSelectionMode) {
        selectedDocIds = emptySet()
    }

    // SAF Multi-Document Picker
    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val sources = uris.map { uri ->
                val fileName = DocumentFileUtils.queryDisplayName(context, uri)
                val mimeType = DocumentFileUtils.resolveMimeType(context, uri, fileName)
                DocumentSource.PickedFile(uri, fileName, mimeType)
            }
            homeViewModel.processMultipleDocuments(sources, targetCategoryId = selectedImportCategoryId) { createdIds ->
                if (createdIds.size == 1) {
                    onNavigateToDocument(createdIds.first())
                }
            }
        }
    }

    // Photo Multi-Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val sources = uris.mapIndexed { index, uri ->
                val base = DocumentFileUtils.queryDisplayName(context, uri)
                val fileName = if (base.startsWith("image", ignoreCase = true) || base.contains(".")) {
                    base
                } else {
                    "Scanned_Photo_${System.currentTimeMillis() % 10000}_$index.jpg"
                }
                val mimeType = DocumentFileUtils.resolveMimeType(context, uri, fileName)
                DocumentSource.GalleryImage(
                    uri = uri,
                    fileName = fileName,
                    mimeType = mimeType
                )
            }
            homeViewModel.processMultipleDocuments(sources, targetCategoryId = selectedImportCategoryId) { createdIds ->
                if (createdIds.size == 1) {
                    onNavigateToDocument(createdIds.first())
                }
            }
        }
    }

    // Filter documents by smart collections / category and sort order using canonical real data
    val filteredDocs = remember(allDocs, archivedDocs, selectedFilterTag, sortOrder) {
        val base = when {
            selectedFilterTag == "FAVORITES" -> allDocs.filter { it.isFavorite }
            selectedFilterTag == "RECENT" -> allDocs.sortedByDescending { it.createdAt }.take(15)
            selectedFilterTag == "EXPIRING" -> allDocs.filter { it.isExpiringSoon || it.isExpired }
            selectedFilterTag == "ARCHIVED" -> archivedDocs
            selectedFilterTag.startsWith("CAT_") -> {
                val catId = selectedFilterTag.removePrefix("CAT_").toLongOrNull()
                if (catId != null) allDocs.filter { it.categoryId == catId } else allDocs
            }
            else -> allDocs
        }

        when (sortOrder) {
            DocumentSortOrder.DATE_DESC -> base.sortedWith(
                compareByDescending<DocumentItem> { if (it.createdAt > 0) it.createdAt else it.modifiedAt }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
            )
            DocumentSortOrder.DATE_ASC -> base.sortedWith(
                compareBy<DocumentItem> { if (it.createdAt > 0) it.createdAt else it.modifiedAt }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
            )
            DocumentSortOrder.NAME_ASC -> base.sortedBy { it.name.lowercase(Locale.ROOT) }
            DocumentSortOrder.NAME_DESC -> base.sortedByDescending { it.name.lowercase(Locale.ROOT) }
            DocumentSortOrder.SIZE_DESC -> base.sortedByDescending { it.size }
            DocumentSortOrder.SIZE_ASC -> base.sortedBy { it.size }
        }
    }

    // Document grouping according to active sort order
    val dateGroups = remember(filteredDocs, sortOrder) {
        DocumentGroupingUtils.groupDocuments(filteredDocs, sortOrder)
    }

    val swiss = SwissArchival.palette
    Scaffold(
        modifier = modifier.testTag("documents_screen"),
        containerColor = swiss.canvas,
        topBar = {
            if (isSelectionMode) {
                Surface(
                    color = swiss.paper,
                    border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
                ) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = swiss.paper,
                            titleContentColor = swiss.ink,
                            navigationIconContentColor = swiss.ink,
                            actionIconContentColor = swiss.ink
                        ),
                        title = {
                            Text(
                                text = "${selectedDocIds.size} selected",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        navigationIcon = {
                            IconButton(
                                onClick = { selectedDocIds = emptySet() },
                                modifier = Modifier.size(40.dp).testTag("selection_clear_button")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Clear selection")
                            }
                        },
                        actions = {
                            val allFilteredSelected = filteredDocs.isNotEmpty() && selectedDocIds.size == filteredDocs.size
                            IconButton(
                                onClick = {
                                    selectedDocIds = if (allFilteredSelected) {
                                        emptySet()
                                    } else {
                                        filteredDocs.map { it.id }.toSet()
                                    }
                                },
                                modifier = Modifier
                                    .size(38.dp)
                                    .testTag("document_selection")
                            ) {
                                Icon(
                                    imageVector = if (allFilteredSelected) Icons.Default.Deselect else Icons.Default.SelectAll,
                                    contentDescription = if (allFilteredSelected) "Deselect all" else "Select all",
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    val selectedDocs = filteredDocs.filter { it.id in selectedDocIds }
                                    shareMultipleDocumentFiles(context, selectedDocs)
                                },
                                modifier = Modifier.size(38.dp).testTag("selection_batch_share_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Share selected", modifier = Modifier.size(20.dp))
                            }

                            val anyNotFav = filteredDocs.any { it.id in selectedDocIds && !it.isFavorite }
                            IconButton(
                                onClick = {
                                    homeViewModel.toggleFavoriteBatch(selectedDocIds, anyNotFav)
                                },
                                modifier = Modifier.size(38.dp).testTag("selection_batch_favorite_button")
                            ) {
                                Icon(
                                    imageVector = if (anyNotFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                    contentDescription = if (anyNotFav) "Add selected to favorites" else "Remove selected from favorites",
                                    tint = if (!anyNotFav) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = { showBatchMoveCategoryDialog = true },
                                modifier = Modifier.size(38.dp).testTag("selection_batch_move_button")
                            ) {
                                Icon(
                                    Icons.Default.Folder,
                                    contentDescription = "Move selected to category",
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = { showBatchDeleteDialog = true },
                                modifier = Modifier.size(38.dp).testTag("selection_batch_delete_button")
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete selected",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    )
                }
            } else {
                Column(modifier = Modifier.background(swiss.canvas)) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = swiss.canvas,
                            titleContentColor = swiss.ink,
                            navigationIconContentColor = swiss.ink,
                            actionIconContentColor = swiss.ink
                        ),
                        title = {
                            Text(
                                text = "Documents",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = swiss.ink
                                )
                            )
                        },
                        navigationIcon = {
                            IconButton(
                                onClick = onNavigateBack,
                                modifier = Modifier.testTag("documents_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { onNavigateToSearch(null) },
                                modifier = Modifier.testTag("documents_search")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Search documents",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            IconButton(
                                onClick = { isGridView = !isGridView },
                                modifier = Modifier.testTag("documents_view_toggle")
                            ) {
                                Icon(
                                    imageVector = if (isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                                    contentDescription = if (isGridView) "Switch to list view" else "Switch to grid view",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Box {
                                IconButton(
                                    onClick = { showTopOverflowMenu = true },
                                    modifier = Modifier.testTag("documents_more_menu_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "More options",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                DropdownMenu(
                                    expanded = showTopOverflowMenu,
                                    onDismissRequest = { showTopOverflowMenu = false }
                                ) {
                                    if (filteredDocs.isNotEmpty()) {
                                        DropdownMenuItem(
                                            text = { Text("Select all") },
                                            leadingIcon = { Icon(Icons.Default.SelectAll, contentDescription = null) },
                                            onClick = {
                                                selectedDocIds = filteredDocs.map { it.id }.toSet()
                                                showTopOverflowMenu = false
                                            },
                                            modifier = Modifier.testTag("documents_enter_select_mode_button")
                                        )
                                        HorizontalDivider()
                                    }

                                    DropdownMenuItem(
                                        text = { Text("Sort by Date (Newest first)") },
                                        trailingIcon = if (sortOrder == DocumentSortOrder.DATE_DESC) {
                                            { Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary) }
                                        } else null,
                                        onClick = {
                                            sortOrder = DocumentSortOrder.DATE_DESC
                                            showTopOverflowMenu = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Sort by Date (Oldest first)") },
                                        trailingIcon = if (sortOrder == DocumentSortOrder.DATE_ASC) {
                                            { Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary) }
                                        } else null,
                                        onClick = {
                                            sortOrder = DocumentSortOrder.DATE_ASC
                                            showTopOverflowMenu = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Sort by Name (A-Z)") },
                                        trailingIcon = if (sortOrder == DocumentSortOrder.NAME_ASC) {
                                            { Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary) }
                                        } else null,
                                        onClick = {
                                            sortOrder = DocumentSortOrder.NAME_ASC
                                            showTopOverflowMenu = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Sort by Name (Z-A)") },
                                        trailingIcon = if (sortOrder == DocumentSortOrder.NAME_DESC) {
                                            { Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary) }
                                        } else null,
                                        onClick = {
                                            sortOrder = DocumentSortOrder.NAME_DESC
                                            showTopOverflowMenu = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Sort by Size (Largest first)") },
                                        trailingIcon = if (sortOrder == DocumentSortOrder.SIZE_DESC) {
                                            { Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary) }
                                        } else null,
                                        onClick = {
                                            sortOrder = DocumentSortOrder.SIZE_DESC
                                            showTopOverflowMenu = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Sort by Size (Smallest first)") },
                                        trailingIcon = if (sortOrder == DocumentSortOrder.SIZE_ASC) {
                                            { Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary) }
                                        } else null,
                                        onClick = {
                                            sortOrder = DocumentSortOrder.SIZE_ASC
                                            showTopOverflowMenu = false
                                        }
                                    )

                                    HorizontalDivider()

                                    DropdownMenuItem(
                                        text = { Text("Settings") },
                                        leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                        onClick = {
                                            showTopOverflowMenu = false
                                            onNavigateToSettings()
                                        },
                                        modifier = Modifier.testTag("documents_settings_button")
                                    )
                                }
                            }
                        }
                    )
                }
            }
        },
        floatingActionButton = {
            if (!isSelectionMode) {
                FloatingActionButton(
                    onClick = { showAddBottomSheet = true },
                    shape = CircleShape,
                    containerColor = swiss.accent,
                    contentColor = swiss.onAccent,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = 82.dp)
                        .sizeIn(minWidth = 56.dp, minHeight = 56.dp)
                        .testTag("add_document_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Document")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Horizontal Category / Filter Row directly below the top app bar
            val filterTabs = remember(categories) {
                listOf(
                    "ALL" to "All",
                    "FAVORITES" to "Favorites",
                    "RECENT" to "Recent",
                    "EXPIRING" to "Expiring Soon",
                    "ARCHIVED" to "Archived"
                ) + categories.map { "CAT_${it.id}" to it.name }
            }

            LaunchedEffect(filterTabs) {
                if (filterTabs.none { it.first == selectedFilterTag }) {
                    selectedFilterTag = "ALL"
                }
            }

            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .testTag("documents_category_filter"),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filterTabs, key = { it.first }) { (key, title) ->
                    val isSelected = selectedFilterTag == key
                    val chipModifier = if (key == "ALL") Modifier.testTag("filter_all") else Modifier
                    Surface(
                        onClick = { selectedFilterTag = key },
                        modifier = chipModifier,
                        shape = SwissArchival.PillShape,
                        color = if (isSelected) swiss.ink else swiss.paper,
                        border = BorderStroke(
                            SwissArchival.HairlineWidth,
                            if (isSelected) swiss.ink else swiss.hairline
                        )
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (isSelected) swiss.canvas else swiss.inkSecondary
                            ),
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                            maxLines = 1
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.75.dp, color = swiss.hairline)

            // Central Documents View: Content First
            if (filteredDocs.isEmpty()) {
                val emptyTitle: String
                val emptyMsg: String
                val emptyIll: EmptyStateIllustration
                val showAdd: Boolean

                when (selectedFilterTag) {
                    "ARCHIVED" -> {
                        emptyTitle = "No Archived Documents"
                        emptyMsg = "Archived documents are safely preserved away from your active views. You can restore them anytime."
                        emptyIll = EmptyStateIllustration.ARCHIVED
                        showAdd = false
                    }
                    "FAVORITES" -> {
                        emptyTitle = "No Favorite Documents"
                        emptyMsg = "Star documents you frequently access for quick one-tap lookup."
                        emptyIll = EmptyStateIllustration.FAVORITES
                        showAdd = false
                    }
                    "EXPIRING" -> {
                        emptyTitle = "No Expiring Documents"
                        emptyMsg = "All your documents and IDs are up to date with no upcoming deadlines."
                        emptyIll = EmptyStateIllustration.EXPIRING
                        showAdd = false
                    }
                    "ALL" -> {
                        emptyTitle = "No documents yet"
                        emptyMsg = "Import or scan your first document to start building your private document vault."
                        emptyIll = EmptyStateIllustration.DOCUMENTS
                        showAdd = true
                    }
                    else -> {
                        emptyTitle = "No matching documents"
                        emptyMsg = "No documents found in this section. Add documents or adjust your filter."
                        emptyIll = EmptyStateIllustration.DOCUMENTS
                        showAdd = true
                    }
                }

                EmptyState(
                    title = emptyTitle,
                    message = emptyMsg,
                    illustration = emptyIll,
                    actionButtonText = if (showAdd) "Add Document" else null,
                    onActionClick = if (showAdd) { { showAddBottomSheet = true } } else null,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("documents_empty_state")
                )
            } else if (!isGridView) {
                // List Mode: Chronologically grouped lightweight document rows
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("document_item"),
                    contentPadding = PaddingValues(bottom = 118.dp)
                ) {
                    dateGroups.forEachIndexed { groupIndex, group ->
                        val groupDocIds = group.documents.map { it.id }.toSet()
                        val allGroupSelected = isSelectionMode && groupDocIds.all { it in selectedDocIds }

                        item(key = "header_${group.groupKey}") {
                            FilesDateHeader(
                                title = group.title,
                                monthYearLabel = if (groupIndex == 0) group.monthYearLabel else null,
                                isAllSelected = allGroupSelected,
                                onToggleGroupSelection = {
                                    selectedDocIds = if (allGroupSelected) {
                                        selectedDocIds - groupDocIds
                                    } else {
                                        selectedDocIds + groupDocIds
                                    }
                                }
                            )
                        }

                        items(group.documents, key = { it.id }) { doc ->
                            val isSelected = doc.id in selectedDocIds
                            FilesDocumentRow(
                                document = doc,
                                isSelected = isSelected,
                                isSelectionMode = isSelectionMode,
                                onClick = {
                                    if (isSelectionMode) {
                                        selectedDocIds = if (isSelected) selectedDocIds - doc.id else selectedDocIds + doc.id
                                    } else {
                                        onNavigateToDocument(doc.id)
                                    }
                                },
                                onLongClick = {
                                    selectedDocIds = if (isSelected) selectedDocIds - doc.id else selectedDocIds + doc.id
                                },
                                onMoreClick = {
                                    contextualDoc = doc
                                }
                            )
                        }
                    }
                }
            } else {
                // Grid Mode: 2-column compact tiles grouped by chronological date
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("document_item"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 118.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    dateGroups.forEachIndexed { groupIndex, group ->
                        val groupDocIds = group.documents.map { it.id }.toSet()
                        val allGroupSelected = isSelectionMode && groupDocIds.all { it in selectedDocIds }

                        item(
                            key = "header_${group.groupKey}",
                            span = { GridItemSpan(2) }
                        ) {
                            FilesDateHeader(
                                title = group.title,
                                monthYearLabel = if (groupIndex == 0) group.monthYearLabel else null,
                                isAllSelected = allGroupSelected,
                                onToggleGroupSelection = {
                                    selectedDocIds = if (allGroupSelected) {
                                        selectedDocIds - groupDocIds
                                    } else {
                                        selectedDocIds + groupDocIds
                                    }
                                },
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                            )
                        }

                        items(group.documents, key = { it.id }) { doc ->
                            val isSelected = doc.id in selectedDocIds
                            FilesDocumentGridTile(
                                document = doc,
                                isSelected = isSelected,
                                isSelectionMode = isSelectionMode,
                                onClick = {
                                    if (isSelectionMode) {
                                        selectedDocIds = if (isSelected) selectedDocIds - doc.id else selectedDocIds + doc.id
                                    } else {
                                        onNavigateToDocument(doc.id)
                                    }
                                },
                                onLongClick = {
                                    selectedDocIds = if (isSelected) selectedDocIds - doc.id else selectedDocIds + doc.id
                                },
                                onMoreClick = {
                                    contextualDoc = doc
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Contextual Document Actions Bottom Sheet
    if (contextualDoc != null) {
        DocumentActionBottomSheet(
            document = contextualDoc!!,
            onDismiss = { contextualDoc = null },
            sheetState = actionSheetState,
            onOpen = { doc ->
                contextualDoc = null
                onNavigateToDocument(doc.id)
            },
            onOpenWith = { doc ->
                contextualDoc = null
                DocumentFileUtils.openWithDocumentFile(context, doc.fileUri, doc.mimeType, doc.name)
            },
            onShare = { doc ->
                contextualDoc = null
                DocumentFileUtils.shareDocumentFile(context, doc.fileUri, doc.mimeType, doc.name)
            },
            onRename = { doc ->
                renameInputText = doc.name
                showRenameDialog = true
            },
            onMove = { doc ->
                showMoveCategoryDialog = true
            },
            onCopy = { doc ->
                contextualDoc = null
                homeViewModel.copyDocument(doc.id)
            },
            onToggleFavorite = { doc ->
                contextualDoc = null
                homeViewModel.toggleFavorite(doc.id, doc.isFavorite)
            },
            onArchiveToggle = { doc ->
                contextualDoc = null
                if (doc.isArchived) {
                    homeViewModel.restoreDocument(doc.id)
                } else {
                    homeViewModel.archiveDocument(doc.id)
                }
            },
            onShowFileInfo = { doc ->
                docForFileInfo = doc
                showFileInfoSheet = true
            },
            onDelete = { doc ->
                showDeleteConfirmDialog = true
            }
        )
    }

    // File Information Sheet
    if (showFileInfoSheet && docForFileInfo != null) {
        FileInfoBottomSheet(
            document = docForFileInfo!!,
            onDismiss = {
                showFileInfoSheet = false
                docForFileInfo = null
            }
        )
    }

    // Duplicate Import Confirmation Dialog
    if (duplicatePrompt != null) {
        val prompt = duplicatePrompt!!
        AlertDialog(
            onDismissRequest = { homeViewModel.dismissDuplicatePrompt() },
            title = { Text("Duplicate Document Detected") },
            text = {
                Text("A document with this content already exists in your vault: \"${prompt.duplicateDoc.name}\". Keep both or cancel?")
            },
            confirmButton = {
                Button(
                    onClick = { homeViewModel.confirmDuplicateImport() }
                ) {
                    Text("Import Anyway")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { homeViewModel.dismissDuplicatePrompt() }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Move to Category Dialog
    if (showMoveCategoryDialog && contextualDoc != null) {
        val targetDoc = contextualDoc!!
        AlertDialog(
            onDismissRequest = { showMoveCategoryDialog = false },
            title = { Text("Move to Category") },
            text = {
                Column {
                    Text(
                        text = "Select a category for '${targetDoc.name}':",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    categories.forEach { category ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    homeViewModel.updateDocumentCategory(targetDoc.id, category.id)
                                    showMoveCategoryDialog = false
                                    contextualDoc = null
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = targetDoc.categoryId == category.id,
                                onClick = {
                                    homeViewModel.updateDocumentCategory(targetDoc.id, category.id)
                                    showMoveCategoryDialog = false
                                    contextualDoc = null
                                }
                            )
                            Text(
                                text = category.name,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showMoveCategoryDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Rename Dialog
    if (showRenameDialog && contextualDoc != null) {
        val targetDoc = contextualDoc!!
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Document") },
            text = {
                OutlinedTextField(
                    value = renameInputText,
                    onValueChange = { renameInputText = it },
                    label = { Text("Document Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (renameInputText.isNotBlank()) {
                            homeViewModel.renameDocument(targetDoc.id, renameInputText)
                        }
                        showRenameDialog = false
                        contextualDoc = null
                    }
                ) {
                    Text("Rename", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Delete Confirmation Dialog
    if (showDeleteConfirmDialog && contextualDoc != null) {
        val docToDelete = contextualDoc!!
        AlertDialog(
            onDismissRequest = {
                showDeleteConfirmDialog = false
            },
            title = { Text("Delete Document") },
            text = { Text("Are you sure you want to permanently delete '${docToDelete.name}' from your vault?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        homeViewModel.deleteDocument(docToDelete.id)
                        showDeleteConfirmDialog = false
                        contextualDoc = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Batch Delete Confirmation Dialog
    if (showBatchDeleteDialog && selectedDocIds.isNotEmpty()) {
        val count = selectedDocIds.size
        AlertDialog(
            onDismissRequest = { showBatchDeleteDialog = false },
            title = { Text("Delete $count document${if (count > 1) "s" else ""}?") },
            text = { Text("Are you sure you want to permanently delete $count selected document${if (count > 1) "s" else ""} from your vault? This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        homeViewModel.deleteDocuments(selectedDocIds)
                        selectedDocIds = emptySet()
                        showBatchDeleteDialog = false
                    },
                    modifier = Modifier.testTag("confirm_batch_delete_button")
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteDialog = false }) {
                    Text("Cancel")
                }
            },
            modifier = Modifier.testTag("batch_delete_dialog")
        )
    }

    // Batch Move to Category Dialog
    if (showBatchMoveCategoryDialog && selectedDocIds.isNotEmpty()) {
        val count = selectedDocIds.size
        AlertDialog(
            onDismissRequest = { showBatchMoveCategoryDialog = false },
            title = { Text("Move $count document${if (count > 1) "s" else ""} to Category") },
            text = {
                Column {
                    Text(
                        text = "Select a target category:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    categories.forEach { category ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    homeViewModel.updateDocumentsCategory(selectedDocIds, category.id)
                                    showBatchMoveCategoryDialog = false
                                    selectedDocIds = emptySet()
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = category.name,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(start = 12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showBatchMoveCategoryDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Add Document Bottom Sheet
    if (showAddBottomSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddBottomSheet = false },
            sheetState = sheetState,
            containerColor = swiss.paper,
            contentColor = swiss.ink,
            shape = SwissArchival.SheetShape,
            modifier = Modifier.testTag("documents_add_bottom_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                Text(
                    text = "Add Document to Vault",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "OCR text recognition and AI metadata will run automatically",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (categories.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Category",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            FilterChip(
                                selected = selectedImportCategoryId == null,
                                onClick = { selectedImportCategoryId = null },
                                label = { Text("Auto / Default") }
                            )
                        }
                        items(categories) { cat ->
                            FilterChip(
                                selected = selectedImportCategoryId == cat.id,
                                onClick = {
                                    selectedImportCategoryId = if (selectedImportCategoryId == cat.id) null else cat.id
                                },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                ListItem(
                    headlineContent = { Text("Scan with Camera", fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Capture physical papers with instant OCR") },
                    leadingContent = {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            showAddBottomSheet = false
                            onNavigateToScanner()
                        }
                        .testTag("scan_camera_option_docs")
                )

                ListItem(
                    headlineContent = { Text("Import Documents (PDF, Word, PPT...)", fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Select one or multiple documents from storage") },
                    leadingContent = {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            showAddBottomSheet = false
                            docPickerLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    "application/msword",
                                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                                    "application/vnd.ms-powerpoint",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "application/vnd.ms-excel",
                                    "text/plain",
                                    "text/csv",
                                    "text/markdown",
                                    "text/html",
                                    "*/*"
                                )
                            )
                        }
                        .testTag("import_file_option_docs")
                )

                ListItem(
                    headlineContent = { Text("Import from Photos", fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Select one or multiple photos from gallery") },
                    leadingContent = {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.tertiaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            showAddBottomSheet = false
                            photoPickerLauncher.launch("image/*")
                        }
                        .testTag("import_photo_option_docs")
                )

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
