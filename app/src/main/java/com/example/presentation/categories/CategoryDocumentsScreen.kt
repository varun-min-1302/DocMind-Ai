package com.example.presentation.categories

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.example.domain.model.DocumentItem
import com.example.presentation.components.CategoryIcon
import com.example.presentation.components.DocumentThumbnailView
import com.example.presentation.components.DocumentActionBottomSheet
import com.example.presentation.components.FileInfoBottomSheet
import com.example.presentation.components.EmptyState
import com.example.presentation.components.EmptyStateIllustration
import com.example.presentation.components.FilesDateHeader
import com.example.presentation.components.FilesDocumentGridTile
import com.example.presentation.components.FilesDocumentRow
import com.example.presentation.documents.DocumentGroupingUtils
import com.example.presentation.documents.DocumentSortOrder
import com.example.presentation.home.HomeViewModel
import com.example.presentation.viewer.shareDocumentFile
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.TopAppBarDefaults
import com.example.presentation.viewer.shareMultipleDocumentFiles
import com.example.ui.theme.SwissArchival
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryDocumentsScreen(
    categoryId: Long,
    homeViewModel: HomeViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToDocument: (Long) -> Unit,
    onNavigateToScanner: (Long) -> Unit,
    onNavigateToSearch: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val categories by homeViewModel.categories.collectAsState()
    val category = remember(categories, categoryId) {
        categories.find { it.id == categoryId }
    }

    val categoryDocs by homeViewModel.getDocumentsByCategory(categoryId).collectAsState(initial = emptyList())
    val docPrefs by homeViewModel.documentPreferences.collectAsState()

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

    var isSearchActive by remember { mutableStateOf(false) }
    var inScreenQuery by remember { mutableStateOf("") }
    var showAddBottomSheet by remember { mutableStateOf(false) }
    var contextualDoc by remember { mutableStateOf<DocumentItem?>(null) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var showMoveCategoryDialog by remember { mutableStateOf(false) }
    var showBatchMoveCategoryDialog by remember { mutableStateOf(false) }
    var showDeleteCategoryDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInputText by remember { mutableStateOf("") }
    var showFileInfoSheet by remember { mutableStateOf(false) }
    var docForFileInfo by remember { mutableStateOf<DocumentItem?>(null) }
    var showTopOverflowMenu by remember { mutableStateOf(false) }
    val duplicatePrompt by homeViewModel.duplicatePromptState.collectAsState()

    var selectedDocIds by remember { mutableStateOf(setOf<Long>()) }
    val isSelectionMode = selectedDocIds.isNotEmpty()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState()
    val actionSheetState = rememberModalBottomSheetState()

    BackHandler(enabled = isSelectionMode || isSearchActive) {
        if (isSelectionMode) {
            selectedDocIds = emptySet()
        } else if (isSearchActive) {
            isSearchActive = false
            inScreenQuery = ""
        }
    }

    // Document Picker launcher pre-bound to categoryId
    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val sources = uris.map { uri ->
                val fileName = DocumentFileUtils.queryDisplayName(context, uri)
                val mimeType = DocumentFileUtils.resolveMimeType(context, uri, fileName)
                DocumentSource.PickedFile(uri = uri, fileName = fileName, mimeType = mimeType)
            }
            homeViewModel.processMultipleDocuments(sources = sources, targetCategoryId = categoryId) { createdIds ->
                if (createdIds.size == 1) {
                    onNavigateToDocument(createdIds.first())
                }
            }
        }
    }

    // Photo Picker launcher pre-bound to categoryId
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val sources = uris.mapIndexed { index, uri ->
                val fileName = "Photo_${System.currentTimeMillis()}_${index + 1}.jpg"
                DocumentSource.GalleryImage(uri = uri, fileName = fileName, mimeType = "image/jpeg")
            }
            homeViewModel.processMultipleDocuments(sources = sources, targetCategoryId = categoryId) { createdIds ->
                if (createdIds.size == 1) {
                    onNavigateToDocument(createdIds.first())
                }
            }
        }
    }

    // Filter & Sort
    val filteredDocs = remember(categoryDocs, inScreenQuery, sortOrder) {
        val base = if (inScreenQuery.isBlank()) {
            categoryDocs
        } else {
            categoryDocs.filter { doc ->
                doc.name.contains(inScreenQuery, ignoreCase = true) ||
                        doc.summary.contains(inScreenQuery, ignoreCase = true) ||
                        doc.tags.any { it.contains(inScreenQuery, ignoreCase = true) }
            }
        }
        when (sortOrder) {
            DocumentSortOrder.DATE_DESC -> base.sortedByDescending { it.createdAt }
            DocumentSortOrder.DATE_ASC -> base.sortedBy { it.createdAt }
            DocumentSortOrder.NAME_ASC -> base.sortedBy { it.name.lowercase(Locale.ROOT) }
            DocumentSortOrder.NAME_DESC -> base.sortedByDescending { it.name.lowercase(Locale.ROOT) }
            DocumentSortOrder.SIZE_DESC -> base.sortedByDescending { it.size }
            DocumentSortOrder.SIZE_ASC -> base.sortedBy { it.size }
        }
    }

    val dateGroups = remember(filteredDocs, sortOrder) {
        DocumentGroupingUtils.groupDocuments(filteredDocs, sortOrder)
    }

    val swiss = SwissArchival.palette
    Scaffold(
        modifier = modifier.testTag("category_documents_screen"),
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
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = { selectedDocIds = emptySet() }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear selection")
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = {
                                    selectedDocIds = if (selectedDocIds.size == filteredDocs.size) {
                                        emptySet()
                                    } else {
                                        filteredDocs.map { it.id }.toSet()
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (selectedDocIds.size == filteredDocs.size) Icons.Default.Deselect else Icons.Default.SelectAll,
                                    contentDescription = "Select all"
                                )
                            }

                            IconButton(
                                onClick = {
                                    val docsToShare = categoryDocs.filter { it.id in selectedDocIds }
                                    shareMultipleDocumentFiles(context, docsToShare)
                                }
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Share selected")
                            }

                            IconButton(onClick = { showBatchMoveCategoryDialog = true }) {
                                Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "Move to category")
                            }

                            IconButton(
                                onClick = { showBatchDeleteDialog = true },
                                modifier = Modifier.testTag("batch_delete_button")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    )
                }
            } else {
                Surface(
                    color = swiss.canvas
                ) {
                    Column {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = swiss.canvas,
                                titleContentColor = swiss.ink,
                                navigationIconContentColor = swiss.ink,
                                actionIconContentColor = swiss.ink
                            ),
                            title = {
                                Column {
                                    Text(
                                        text = category?.name ?: "Category",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${filteredDocs.size} document${if (filteredDocs.size != 1) "s" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            navigationIcon = {
                                IconButton(
                                    onClick = onNavigateBack,
                                    modifier = Modifier.testTag("category_back_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { isSearchActive = !isSearchActive },
                                    modifier = Modifier.testTag("category_search_toggle")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = "Search in category"
                                    )
                                }

                                IconButton(
                                    onClick = { isGridView = !isGridView },
                                    modifier = Modifier.testTag("category_view_toggle")
                                ) {
                                    Icon(
                                        imageVector = if (isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                                        contentDescription = if (isGridView) "Switch to list view" else "Switch to grid view"
                                    )
                                }

                                Box {
                                    IconButton(
                                        onClick = { showTopOverflowMenu = true },
                                        modifier = Modifier.testTag("category_more_menu_button")
                                    ) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "More options")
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
                                                }
                                            )
                                            HorizontalDivider()
                                        }

                                        DropdownMenuItem(
                                            text = { Text("Date (Newest first)") },
                                            trailingIcon = if (sortOrder == DocumentSortOrder.DATE_DESC) {
                                                { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                            } else null,
                                            onClick = {
                                                sortOrder = DocumentSortOrder.DATE_DESC
                                                showTopOverflowMenu = false
                                            }
                                        )

                                        DropdownMenuItem(
                                            text = { Text("Date (Oldest first)") },
                                            trailingIcon = if (sortOrder == DocumentSortOrder.DATE_ASC) {
                                                { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                            } else null,
                                            onClick = {
                                                sortOrder = DocumentSortOrder.DATE_ASC
                                                showTopOverflowMenu = false
                                            }
                                        )

                                        DropdownMenuItem(
                                            text = { Text("Name (A to Z)") },
                                            trailingIcon = if (sortOrder == DocumentSortOrder.NAME_ASC) {
                                                { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                            } else null,
                                            onClick = {
                                                sortOrder = DocumentSortOrder.NAME_ASC
                                                showTopOverflowMenu = false
                                            }
                                        )

                                        DropdownMenuItem(
                                            text = { Text("Name (Z to A)") },
                                            trailingIcon = if (sortOrder == DocumentSortOrder.NAME_DESC) {
                                                { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                            } else null,
                                            onClick = {
                                                sortOrder = DocumentSortOrder.NAME_DESC
                                                showTopOverflowMenu = false
                                            }
                                        )

                                        DropdownMenuItem(
                                            text = { Text("Size (Largest first)") },
                                            trailingIcon = if (sortOrder == DocumentSortOrder.SIZE_DESC) {
                                                { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                            } else null,
                                            onClick = {
                                                sortOrder = DocumentSortOrder.SIZE_DESC
                                                showTopOverflowMenu = false
                                            }
                                        )

                                        DropdownMenuItem(
                                            text = { Text("Size (Smallest first)") },
                                            trailingIcon = if (sortOrder == DocumentSortOrder.SIZE_ASC) {
                                                { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                            } else null,
                                            onClick = {
                                                sortOrder = DocumentSortOrder.SIZE_ASC
                                                showTopOverflowMenu = false
                                            }
                                        )

                                        if (category != null && category.name != "General" && category.name != "Documents") {
                                            HorizontalDivider()
                                            DropdownMenuItem(
                                                text = { Text("Delete category", color = MaterialTheme.colorScheme.error) },
                                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                                onClick = {
                                                    showTopOverflowMenu = false
                                                    showDeleteCategoryDialog = true
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        )

                        // In-screen Search Bar
                        AnimatedVisibility(visible = isSearchActive) {
                            OutlinedTextField(
                                value = inScreenQuery,
                                onValueChange = { inScreenQuery = it },
                                placeholder = { Text("Search in ${category?.name ?: "category"}...") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (inScreenQuery.isNotEmpty()) {
                                        IconButton(onClick = { inScreenQuery = "" }) {
                                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .testTag("category_search_field")
                            )
                        }
                    }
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
                        .sizeIn(minWidth = 56.dp, minHeight = 56.dp)
                        .testTag("add_document_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Document")
                }
            }
        }
    ) { innerPadding ->
        if (categoryDocs.isEmpty()) {
            // Empty state for newly created or empty categories
            EmptyState(
                title = "No documents yet",
                message = "Add your first document to ${category?.name ?: "this category"}",
                actionButtonText = "+ Add Documents",
                onActionClick = { showAddBottomSheet = true },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .testTag("category_empty_state")
            )
        } else if (filteredDocs.isEmpty() && inScreenQuery.isNotBlank()) {
            EmptyState(
                title = "No matching documents",
                message = "No documents in ${category?.name ?: "this category"} match '$inScreenQuery'",
                actionButtonText = "Clear Search",
                onActionClick = { inScreenQuery = "" },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        } else if (!isGridView) {
            // List View
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .testTag("category_document_list"),
                contentPadding = PaddingValues(bottom = 96.dp)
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
            // Grid View
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .testTag("category_document_grid"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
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

    // Modal BottomSheet for Document Ingestion bound to this category
    if (showAddBottomSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddBottomSheet = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            modifier = Modifier.testTag("add_document_bottom_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                Text(
                    text = "Add to ${category?.name ?: "Category"}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Document will be placed in ${category?.name ?: "this category"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(20.dp))

                ListItem(
                    headlineContent = { Text("Scan with Camera", fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Capture physical documents with OCR") },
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
                            onNavigateToScanner(categoryId)
                        }
                        .testTag("scan_camera_option_category")
                )

                ListItem(
                    headlineContent = { Text("Import Documents (PDF, Word, PPT...)", fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Select files to import directly into this category") },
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
                        .testTag("import_file_option_category")
                )

                ListItem(
                    headlineContent = { Text("Import from Photos", fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Select images from gallery") },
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
                        .testTag("import_photo_option_category")
                )

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // Contextual Single Document BottomSheet
    contextualDoc?.let { doc ->
        DocumentActionBottomSheet(
            document = doc,
            onDismiss = { contextualDoc = null },
            sheetState = actionSheetState,
            onOpen = { target ->
                contextualDoc = null
                onNavigateToDocument(target.id)
            },
            onOpenWith = { target ->
                contextualDoc = null
                DocumentFileUtils.openWithDocumentFile(context, target.fileUri, target.mimeType, target.name)
            },
            onShare = { target ->
                contextualDoc = null
                DocumentFileUtils.shareDocumentFile(context, target.fileUri, target.mimeType, target.name)
            },
            onRename = { target ->
                renameInputText = target.name
                showRenameDialog = true
            },
            onMove = { target ->
                showMoveCategoryDialog = true
            },
            onCopy = { target ->
                contextualDoc = null
                homeViewModel.copyDocument(target.id)
            },
            onToggleFavorite = { target ->
                contextualDoc = null
                homeViewModel.toggleFavorite(target.id, target.isFavorite)
            },
            onArchiveToggle = { target ->
                contextualDoc = null
                if (target.isArchived) {
                    homeViewModel.restoreDocument(target.id)
                } else {
                    homeViewModel.archiveDocument(target.id)
                }
            },
            onShowFileInfo = { target ->
                docForFileInfo = target
                showFileInfoSheet = true
            },
            onDelete = { target ->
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

    // Delete Single Document Confirmation
    if (showDeleteConfirmDialog && contextualDoc != null) {
        val docToDelete = contextualDoc!!
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text("Delete Document?") },
            text = { Text("Are you sure you want to delete '${docToDelete.name}' from your vault?") },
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
            text = { Text("Are you sure you want to delete $count selected documents from this category?") },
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
            }
        )
    }

    // Move Single Document to Category Dialog
    if (showMoveCategoryDialog && contextualDoc != null) {
        val currentDoc = contextualDoc!!
        AlertDialog(
            onDismissRequest = { showMoveCategoryDialog = false },
            title = { Text("Move to Category") },
            text = {
                Column {
                    Text(
                        text = "Choose a destination category:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    categories.filter { it.id != categoryId }.forEach { cat ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    homeViewModel.updateDocumentCategory(currentDoc.id, cat.id)
                                    showMoveCategoryDialog = false
                                    contextualDoc = null
                                }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryIcon(iconName = cat.iconName, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(cat.name, style = MaterialTheme.typography.bodyLarge)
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

    // Batch Move to Category Dialog
    if (showBatchMoveCategoryDialog && selectedDocIds.isNotEmpty()) {
        val count = selectedDocIds.size
        AlertDialog(
            onDismissRequest = { showBatchMoveCategoryDialog = false },
            title = { Text("Move $count documents") },
            text = {
                Column {
                    Text(
                        text = "Select a target category:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    categories.filter { it.id != categoryId }.forEach { cat ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    homeViewModel.updateDocumentsCategory(selectedDocIds, cat.id)
                                    showBatchMoveCategoryDialog = false
                                    selectedDocIds = emptySet()
                                }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryIcon(iconName = cat.iconName, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(cat.name, style = MaterialTheme.typography.bodyLarge)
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

    // Delete Category Confirmation Dialog
    if (showDeleteCategoryDialog && category != null) {
        AlertDialog(
            onDismissRequest = { showDeleteCategoryDialog = false },
            title = { Text("Delete '${category.name}'?") },
            text = {
                Text("Documents in this category will not be deleted; they will be safely reassigned to the default category.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            homeViewModel.deleteCategory(categoryId)
                            showDeleteCategoryDialog = false
                            onNavigateBack()
                        }
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteCategoryDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
