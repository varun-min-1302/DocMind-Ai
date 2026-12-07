package com.example.presentation.assistant

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.presentation.components.AiMessageBubble
import com.example.ui.theme.SwissArchival

private data class SuggestedPromptItem(
    val title: String,
    val icon: ImageVector,
    val isAccent: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AssistantScreen(
    viewModel: AssistantViewModel,
    onNavigateToDocument: (Long) -> Unit,
    onNavigateBack: () -> Unit = {},
    initialPrompt: String? = null,
    initialDocumentId: Long? = null,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    val isImeVisible = WindowInsets.isImeVisible
    val swiss = SwissArchival.palette

    var showHistorySheet by remember { mutableStateOf(false) }

    LaunchedEffect(initialDocumentId) {
        if (initialDocumentId != null) {
            viewModel.setContextDocument(initialDocumentId)
        }
    }

    LaunchedEffect(initialPrompt) {
        if (!initialPrompt.isNullOrBlank()) {
            if (uiState.messages.isEmpty()) {
                viewModel.sendMessage(initialPrompt)
            } else if (uiState.currentInput.isBlank()) {
                viewModel.onInputChange(initialPrompt)
            }
        }
    }

    LaunchedEffect(uiState.messages.size, uiState.isThinking, isImeVisible) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.size - 1)
        }
    }

    Scaffold(
        modifier = modifier.testTag("assistant_screen"),
        containerColor = swiss.canvas,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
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
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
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
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Navigate back",
                                    tint = swiss.ink,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Ask Vault",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = swiss.ink
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (uiState.isCloudEngine) "CLOUD HYBRID RAG" else "ON-DEVICE HYBRID RAG",
                                style = SwissArchival.monoLabel(
                                    color = swiss.inkMuted,
                                    fontSizeSp = 9.5f,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = SwissArchival.PillShape,
                            color = swiss.paper,
                            border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
                        ) {
                            Text(
                                text = if (uiState.selectedContextDocName != null) "1 FILE" else "ALL FILES",
                                style = SwissArchival.monoLabel(
                                    color = if (uiState.selectedContextDocName != null) swiss.accent else swiss.ink,
                                    fontSizeSp = 9.5f,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }

                        Surface(
                            onClick = { showHistorySheet = true },
                            shape = CircleShape,
                            color = swiss.paper,
                            border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline),
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("assistant_history_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = "Chat history",
                                    tint = swiss.ink,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (uiState.messages.isNotEmpty()) {
                            Surface(
                                onClick = { viewModel.clearHistory() },
                                shape = CircleShape,
                                color = swiss.paper,
                                border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline),
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("assistant_clear_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Clear current conversation",
                                        tint = swiss.ink,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(thickness = 0.75.dp, color = swiss.hairline)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(swiss.canvas)
                .padding(innerPadding)
                .imePadding()
        ) {
            // Main Content: Editorial Prompts or Message List
            if (uiState.messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(modifier = Modifier.height(6.dp))

                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(swiss.paper)
                                .border(SwissArchival.HairlineWidth, swiss.hairline, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = swiss.accent,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Your vault, answered.",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                color = swiss.ink
                            ),
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "Ask questions, extract dates, compare files, and cite verified passages.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = swiss.inkSecondary,
                            textAlign = TextAlign.Center,
                            lineHeight = 19.sp
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        val suggestedPrompts = listOf(
                            SuggestedPromptItem("Summarize this document", Icons.Default.AutoAwesome, isAccent = true),
                            SuggestedPromptItem("Compare multiple documents", Icons.Default.ContentCopy),
                            SuggestedPromptItem("Extract key points", Icons.AutoMirrored.Filled.FormatListBulleted),
                            SuggestedPromptItem("Create study notes", Icons.AutoMirrored.Filled.MenuBook),
                            SuggestedPromptItem("Find action items", Icons.Default.CheckCircleOutline),
                            SuggestedPromptItem("Translate to simple language", Icons.Default.Translate)
                        )

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = SwissArchival.CardShape,
                            color = swiss.paper,
                            border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                suggestedPrompts.forEachIndexed { idx, item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.sendMessage(item.title) }
                                            .padding(horizontal = 16.dp, vertical = 13.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (item.isAccent) swiss.accentSubtle else swiss.paperSubtle)
                                                .border(
                                                    0.75.dp,
                                                    if (item.isAccent) swiss.accentBorder else swiss.hairline,
                                                    RoundedCornerShape(8.dp)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = item.icon,
                                                contentDescription = null,
                                                tint = if (item.isAccent) swiss.accent else swiss.ink,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }

                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Medium,
                                                color = swiss.ink
                                            ),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (idx < suggestedPrompts.lastIndex) {
                                        HorizontalDivider(
                                            thickness = 0.75.dp,
                                            color = swiss.hairlineSubtle,
                                            modifier = Modifier.padding(horizontal = 14.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    items(uiState.messages) { message ->
                        AiMessageBubble(
                            role = message.role,
                            content = message.content,
                            sources = message.sources,
                            citations = message.citations,
                            onSourceClick = onNavigateToDocument
                        )
                    }

                    if (uiState.isThinking) {
                        item {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 8.dp),
                                shape = SwissArchival.CardShape,
                                color = swiss.paper,
                                border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = swiss.accent
                                    )
                                    Text(
                                        text = if (uiState.selectedContextDocName != null) {
                                            "Analyzing '${uiState.selectedContextDocName}'..."
                                        } else {
                                            "Searching document vault & synthesizing answer..."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = swiss.inkSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Error Banner with Fallback Option
            AnimatedVisibility(visible = uiState.errorMessage != null) {
                Surface(
                    color = swiss.dangerSubtle,
                    border = BorderStroke(0.75.dp, swiss.danger.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = uiState.errorMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = swiss.danger,
                            modifier = Modifier.weight(1f)
                        )
                        if (uiState.showSwitchToCloudAction) {
                            TextButton(
                                onClick = { viewModel.switchToCloudProvider() },
                                modifier = Modifier.testTag("switch_to_cloud_button")
                            ) {
                                Text(
                                    text = "Switch to Cloud",
                                    color = swiss.accent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Compact Single-Row Swiss Archival Composer Pill (expands smoothly up to 4 lines when typing)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = 6.dp,
                        bottom = if (isImeVisible) 8.dp else 84.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (uiState.selectedContextDocName != null) {
                    Surface(
                        shape = SwissArchival.PillShape,
                        color = swiss.accentSubtle,
                        border = BorderStroke(0.75.dp, swiss.accentBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = swiss.accent
                            )
                            Text(
                                text = uiState.selectedContextDocName ?: "",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = swiss.accent
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 220.dp)
                            )
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear context",
                                modifier = Modifier
                                    .size(13.dp)
                                    .clickable { viewModel.setContextDocument(null) },
                                tint = swiss.accent
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = swiss.paper,
                    border = BorderStroke(SwissArchival.HairlineWidth, swiss.hairline),
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 7.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = {
                                if (uiState.selectedContextDocName != null) {
                                    viewModel.setContextDocument(null)
                                } else {
                                    viewModel.clearHistory()
                                }
                            },
                            modifier = Modifier.size(34.dp),
                            shape = CircleShape,
                            color = swiss.paperRecessed,
                            border = BorderStroke(0.75.dp, swiss.hairline)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "New question",
                                    tint = swiss.ink,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (uiState.currentInput.isEmpty()) {
                                Text(
                                    text = "Ask across your documents...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = swiss.inkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = uiState.currentInput,
                                onValueChange = { viewModel.onInputChange(it) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("assistant_input_field"),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = swiss.ink
                                ),
                                cursorBrush = SolidColor(swiss.accent),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Sentences,
                                    imeAction = ImeAction.Send
                                ),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        if (uiState.currentInput.isNotBlank() && !uiState.isThinking) {
                                            viewModel.sendMessage(uiState.currentInput)
                                        }
                                    }
                                ),
                                maxLines = 4
                            )
                        }

                        val canSend = uiState.currentInput.isNotBlank() && !uiState.isThinking
                        Surface(
                            onClick = {
                                if (canSend) {
                                    viewModel.sendMessage(uiState.currentInput)
                                }
                            },
                            enabled = canSend,
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("send_message_button"),
                            shape = CircleShape,
                            color = if (canSend) swiss.accent else swiss.paperRecessed
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send question",
                                    tint = if (canSend) swiss.onAccent else swiss.inkMuted,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Chat History Bottom Sheet
    if (showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            sheetState = rememberModalBottomSheetState(),
            containerColor = swiss.paper,
            contentColor = swiss.ink,
            shape = SwissArchival.SheetShape
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Chat History",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = swiss.ink
                    )
                    TextButton(
                        onClick = {
                            viewModel.createNewSession()
                            showHistorySheet = false
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = swiss.accent)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New Chat", fontWeight = FontWeight.Bold, color = swiss.accent)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (uiState.chatSessions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No saved conversations yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = swiss.inkSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(uiState.chatSessions) { session ->
                            val isSelected = session.id == uiState.activeSessionId
                            Surface(
                                onClick = {
                                    viewModel.switchSession(session.id)
                                    showHistorySheet = false
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                shape = SwissArchival.SmallCardShape,
                                color = if (isSelected) swiss.accentSubtle else swiss.paperSubtle,
                                border = BorderStroke(
                                    0.75.dp,
                                    if (isSelected) swiss.accentBorder else swiss.hairline
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = null,
                                        tint = if (isSelected) swiss.accent else swiss.inkSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = session.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = swiss.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
