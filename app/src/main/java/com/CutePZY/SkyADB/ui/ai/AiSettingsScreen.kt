package com.CutePZY.SkyADB.ui.ai

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.ai.AiConfig
import com.CutePZY.SkyADB.ai.AiViewModel
import com.CutePZY.SkyADB.ai.McpServerConfig
import com.CutePZY.SkyADB.ui.components.AppTopBar
import com.CutePZY.SkyADB.ui.theme.AppDimens
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Material3 版 AI 设置页，外层调用签名与旧版保持一致。 */
@Composable
fun AiSettingsScreen(viewModel: AiViewModel, onDismiss: () -> Unit, bottomPadding: Dp = 0.dp) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    fun close() {
        viewModel.clearModels()
        viewModel.clearMcpTest()
        onDismiss()
    }
    MaterialAiConfigPage(
        initial = state.config,
        models = state.models,
        loading = state.loadingModels,
        saving = state.savingConfig,
        bottomPadding = bottomPadding,
        onDismiss = ::close,
        onFetch = viewModel::loadModels,
        onClearModels = viewModel::clearModels,
        mcpTesting = state.mcpTesting,
        mcpNotice = state.mcpNotice,
        mcpNoticeId = state.mcpNoticeId,
        mcpToolNames = state.mcpToolNames,
        onMcpChanged = viewModel::clearMcpNotice,
        onCloseMcp = viewModel::clearMcpTest,
        onTestMcp = viewModel::testMcp,
        onSave = { viewModel.saveConfig(it) { close() } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MaterialAiConfigPage(
    initial: AiConfig,
    models: List<String>,
    loading: Boolean,
    saving: Boolean,
    bottomPadding: Dp,
    onDismiss: () -> Unit,
    onFetch: (AiConfig) -> Unit,
    onClearModels: () -> Unit,
    mcpTesting: Boolean,
    mcpNotice: String?,
    mcpNoticeId: String?,
    mcpToolNames: List<String>,
    onMcpChanged: () -> Unit,
    onCloseMcp: () -> Unit,
    onTestMcp: (McpServerConfig) -> Unit,
    onSave: (AiConfig) -> Unit,
) {
    val ai = rememberAiColors()
    val fieldColors = aiTextFieldColors()
    val textButtonColors = aiTextButtonColors(ai)
    val outlinedButtonColors = aiOutlinedButtonColors(ai)
    val primaryButtonColors = aiPrimaryButtonColors(ai)
    var config by remember(initial) { mutableStateOf(initial) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    var directoryError by remember { mutableStateOf(false) }
    var editingMcp by remember { mutableStateOf<McpServerConfig?>(null) }
    var modelMenu by remember { mutableStateOf(false) }
    var protocolMenu by remember { mutableStateOf(false) }
    var executionMenu by remember { mutableStateOf(false) }

    fun dismissKeyboard() {
        focusManager.clearFocus()
        keyboard?.hide()
    }

    fun releaseTemporaryDirectory() {
        if (config.documentTree.isNotEmpty() && config.documentTree != initial.documentTree) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(config.documentTree),
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
    }

    val directoryPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val result = runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            directoryError = result.isFailure
            if (result.isSuccess) {
                if (uri.toString() != config.documentTree) releaseTemporaryDirectory()
                config = config.copy(documentTree = uri.toString())
            }
        }
    }
    LaunchedEffect(models) {
        if (config.model.isBlank() && models.isNotEmpty()) config = config.copy(model = models.first())
    }
    val onBack = {
        if (!saving) {
            releaseTemporaryDirectory()
            onDismiss()
        }
    }
    BackHandler(enabled = !WindowInsets.isImeVisible, onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ai.screenBackground)
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets(bottom = bottomPadding))),
    ) {
        AppTopBar(
            title = { Text(stringResource(R.string.ai_config), style = MaterialTheme.typography.titleLarge) },
            navigationIcon = {
                IconButton(onClick = onBack, enabled = !saving) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
                }
            },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppDimens.ScreenPadding, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(AppDimens.CompactGap),
        ) {
            OutlinedTextField(
                value = config.baseUrl,
                onValueChange = { config = config.copy(baseUrl = it); onClearModels() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.ai_url)) },
                singleLine = true,
                enabled = !saving,
                colors = fieldColors,
            )
            OutlinedTextField(
                value = config.apiKey,
                onValueChange = { config = config.copy(apiKey = it); onClearModels() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.ai_key)) },
                singleLine = true,
                enabled = !saving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = PasswordVisualTransformation(),
                colors = fieldColors,
            )
            OutlinedTextField(
                value = config.model,
                onValueChange = { config = config.copy(model = it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.ai_model)) },
                singleLine = true,
                enabled = !saving,
                colors = fieldColors,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { dismissKeyboard(); onFetch(config) },
                    enabled = !loading && !saving,
                    colors = textButtonColors,
                ) {
                    Text(stringResource(if (loading) R.string.ai_running else R.string.ai_models))
                }
                Spacer(Modifier.weight(1f))
                Box {
                    OutlinedButton(
                        onClick = { dismissKeyboard(); modelMenu = true },
                        enabled = !loading && !saving && models.isNotEmpty(),
                        colors = outlinedButtonColors,
                    ) {
                        Text(stringResource(R.string.ai_model_list))
                    }
                    DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                        models.forEach { model ->
                            DropdownMenuItem(
                                text = { Text(model) },
                                onClick = { config = config.copy(model = model); modelMenu = false },
                            )
                        }
                    }
                }
            }
            if (models.isEmpty()) {
                Text(
                    stringResource(R.string.ai_empty_models),
                    style = MaterialTheme.typography.bodySmall,
                    color = ai.secondaryText,
                )
            }
            Box {
                OutlinedButton(
                    onClick = { dismissKeyboard(); protocolMenu = true },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                    colors = outlinedButtonColors,
                ) {
                    Text(
                        "${stringResource(R.string.ai_protocol)}: " + if (config.responses) "Responses" else "Chat Completions",
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(Icons.Outlined.ExpandMore, contentDescription = null)
                }
                DropdownMenu(expanded = protocolMenu, onDismissRequest = { protocolMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Chat Completions") },
                        onClick = { config = config.copy(responses = false); protocolMenu = false },
                    )
                    DropdownMenuItem(
                        text = { Text("Responses") },
                        onClick = { config = config.copy(responses = true); protocolMenu = false },
                    )
                }
            }
            Box {
                OutlinedButton(
                    onClick = { dismissKeyboard(); executionMenu = true },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                    colors = outlinedButtonColors,
                ) {
                    Text(
                        "${stringResource(R.string.ai_execution_mode)}: " + stringResource(
                            if (config.autoExecute) R.string.ai_execution_auto else R.string.ai_execution_confirm,
                        ),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(Icons.Outlined.ExpandMore, contentDescription = null)
                }
                DropdownMenu(expanded = executionMenu, onDismissRequest = { executionMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.ai_execution_confirm)) },
                        onClick = { config = config.copy(autoExecute = false); executionMenu = false },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.ai_execution_auto)) },
                        onClick = { config = config.copy(autoExecute = true); executionMenu = false },
                    )
                }
            }
            OutlinedButton(
                onClick = { dismissKeyboard(); directoryPicker.launch(null) },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
                colors = outlinedButtonColors,
            ) {
                Text(
                    stringResource(if (config.documentTree.isEmpty()) R.string.ai_directory_choose else R.string.ai_directory_change),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (config.documentTree.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        Uri.parse(config.documentTree).lastPathSegment.orEmpty(),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = ai.secondaryText,
                    )
                    IconButton(
                        onClick = { releaseTemporaryDirectory(); config = config.copy(documentTree = "") },
                        enabled = !saving,
                    ) {
                        Icon(Icons.Outlined.Delete, stringResource(R.string.ai_directory_remove))
                    }
                }
            }
            if (directoryError) {
                Text(
                    stringResource(R.string.ai_directory_failed),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.ai_mcp_title),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                TextButton(
                    onClick = { onMcpChanged(); dismissKeyboard(); editingMcp = McpServerConfig() },
                    enabled = !saving,
                    colors = textButtonColors,
                ) {
                    Text(stringResource(R.string.ai_mcp_add))
                }
            }
            config.mcpServers.forEach { server ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppDimens.ControlRadius))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .clickable(enabled = !saving) {
                            onMcpChanged()
                            dismissKeyboard()
                            editingMcp = server
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        server.name,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = ai.content,
                    )
                    Switch(
                        checked = server.enabled,
                        onCheckedChange = { enabled ->
                            onMcpChanged()
                            config = config.copy(
                                mcpServers = config.mcpServers.map {
                                    if (it.id == server.id) it.copy(enabled = enabled) else it
                                },
                            )
                        },
                        modifier = Modifier.semantics { contentDescription = server.name },
                        enabled = !saving,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onBack,
                    enabled = !saving,
                    modifier = Modifier.weight(1f),
                    colors = outlinedButtonColors,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = { onSave(config) },
                    enabled = !saving,
                    modifier = Modifier.weight(1f),
                    colors = primaryButtonColors,
                ) {
                    Text(stringResource(R.string.ai_save))
                }
            }
            Spacer(Modifier.height(bottomPadding))
        }
    }

    editingMcp?.let { server ->
        val exists = config.mcpServers.any { it.id == server.id }
        MaterialMcpServerEditor(
            initial = server,
            isNew = !exists,
            testing = mcpTesting,
            notice = mcpNotice.takeIf { mcpNoticeId == server.id },
            toolNames = if (mcpNoticeId == server.id) mcpToolNames else emptyList(),
            onChanged = onMcpChanged,
            onTest = onTestMcp,
            onDismiss = { onCloseMcp(); editingMcp = null },
            onSave = { updated ->
                config = config.copy(
                    mcpServers = if (exists) config.mcpServers.map { if (it.id == updated.id) updated else it }
                    else config.mcpServers + updated,
                )
                onCloseMcp()
                editingMcp = null
            },
            onDelete = {
                config = config.copy(mcpServers = config.mcpServers.filterNot { it.id == server.id })
                onCloseMcp()
                editingMcp = null
            },
        )
    }
}

@Composable
private fun MaterialMcpServerEditor(
    initial: McpServerConfig,
    isNew: Boolean,
    testing: Boolean,
    notice: String?,
    toolNames: List<String>,
    onChanged: () -> Unit,
    onTest: (McpServerConfig) -> Unit,
    onDismiss: () -> Unit,
    onSave: (McpServerConfig) -> Unit,
    onDelete: () -> Unit,
) {
    val ai = rememberAiColors()
    val fieldColors = aiTextFieldColors()
    val textButtonColors = aiTextButtonColors(ai)
    var draft by remember(initial.id) { mutableStateOf(initial) }
    var invalid by remember(initial.id) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    fun update(value: McpServerConfig) {
        draft = value
        invalid = false
        onChanged()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ai.dialogBackground,
        titleContentColor = ai.dialogTitle,
        textContentColor = ai.dialogSummary,
        title = { Text(stringResource(if (isNew) R.string.ai_mcp_add else R.string.ai_mcp_server)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { update(draft.copy(name = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.ai_mcp_name)) },
                    singleLine = true,
                    enabled = !testing,
                    colors = fieldColors,
                )
                OutlinedTextField(
                    value = draft.url,
                    onValueChange = { update(draft.copy(url = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.ai_mcp_url)) },
                    singleLine = true,
                    enabled = !testing,
                    colors = fieldColors,
                )
                OutlinedTextField(
                    value = draft.token,
                    onValueChange = { update(draft.copy(token = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.ai_mcp_token)) },
                    singleLine = true,
                    enabled = !testing,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation(),
                    colors = fieldColors,
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { focusManager.clearFocus(); keyboard?.hide(); onTest(draft.copy(url = draft.url.trim())) },
                        enabled = !testing,
                        colors = textButtonColors,
                    ) {
                        Text(stringResource(if (testing) R.string.ai_running else R.string.ai_mcp_test))
                    }
                    Spacer(Modifier.weight(1f))
                    if (!isNew) {
                        TextButton(onClick = onDelete, enabled = !testing, colors = textButtonColors) {
                            Text(stringResource(R.string.action_delete))
                        }
                    }
                }
                if (invalid) {
                    Text(
                        stringResource(R.string.ai_mcp_invalid),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                notice?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = ai.secondaryText)
                }
                if (toolNames.isNotEmpty()) {
                    Text(
                        toolNames.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = ai.secondaryText,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val updated = draft.copy(name = draft.name.trim(), url = draft.url.trim())
                    if (updated.name.isBlank() || updated.url.toHttpUrlOrNull() == null) invalid = true else onSave(updated)
                },
                enabled = !testing,
                colors = textButtonColors,
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = textButtonColors) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
