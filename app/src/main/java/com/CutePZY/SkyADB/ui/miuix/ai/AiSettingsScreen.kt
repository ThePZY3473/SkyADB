package com.CutePZY.SkyADB.ui.miuix.ai

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.ai.AiConfig
import com.CutePZY.SkyADB.ai.AiViewModel
import com.CutePZY.SkyADB.ai.McpServerConfig
import com.CutePZY.SkyADB.ui.miuix.components.Button
import com.CutePZY.SkyADB.ui.miuix.components.FlatButton
import com.CutePZY.SkyADB.ui.miuix.components.PopupAnchor
import com.CutePZY.SkyADB.ui.miuix.components.TextField
import com.CutePZY.SkyADB.ui.theme.AppDimens
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

/** Miuix 版 AI 设置页，外层调用签名与旧版保持一致。 */
@Composable
fun AiSettingsScreen(viewModel: AiViewModel, onDismiss: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    fun close() {
        viewModel.clearModels()
        viewModel.clearMcpTest()
        onDismiss()
    }
    AiConfigPage(
        initial = state.config,
        models = state.models,
        loading = state.loadingModels,
        saving = state.savingConfig,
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
        onSave = { viewModel.saveConfig(it, ::close) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiConfigPage(
    initial: AiConfig,
    models: List<String>,
    loading: Boolean,
    saving: Boolean,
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
    val ai = rememberMiuixAiColors()
    val fieldColors = miuixAiTextFieldColors(ai)
    val actionColors = miuixAiButtonColors(ai)
    val primaryActionColors = miuixAiButtonColors(ai, primary = true)
    var config by remember(initial) { mutableStateOf(initial) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    var directoryError by remember { mutableStateOf(false) }
    var editingMcp by remember { mutableStateOf<McpServerConfig?>(null) }

    fun dismissKeyboard() {
        focusManager.clearFocus()
        keyboard?.hide()
    }

    fun releaseTemporaryDirectory() {
        if (config.documentTree.isNotEmpty() && config.documentTree != initial.documentTree) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    android.net.Uri.parse(config.documentTree),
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
    val modelListLabel = stringResource(R.string.ai_model_list)
    val modelListWidth = with(LocalDensity.current) {
        rememberTextMeasurer().measure(
            AnnotatedString(modelListLabel),
            style = MiuixTheme.textStyles.main,
        ).size.width.toDp() + 40.dp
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

    Column(Modifier.fillMaxSize().background(ai.screenBackground)) {
        SmallTopAppBar(
            title = stringResource(R.string.ai_config),
            color = ai.screenBackground,
            navigationIcon = {
                IconButton(onClick = onBack, enabled = !saving) {
                    Icon(MiuixIcons.Back, stringResource(R.string.action_back))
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
            TextField(
                value = config.baseUrl,
                onValueChange = { config = config.copy(baseUrl = it); onClearModels() },
                modifier = Modifier.fillMaxWidth(),
                label = stringResource(R.string.ai_url),
                singleLine = true,
                enabled = !saving,
                colors = fieldColors,
            )
            TextField(
                value = config.apiKey,
                onValueChange = { config = config.copy(apiKey = it); onClearModels() },
                modifier = Modifier.fillMaxWidth(),
                label = stringResource(R.string.ai_key),
                singleLine = true,
                enabled = !saving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = PasswordVisualTransformation(),
                colors = fieldColors,
            )
            TextField(
                value = config.model,
                onValueChange = { config = config.copy(model = it) },
                modifier = Modifier.fillMaxWidth(),
                label = stringResource(R.string.ai_model),
                singleLine = true,
                enabled = !saving,
                colors = fieldColors,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FlatButton(
                    onClick = { dismissKeyboard(); onFetch(config) },
                    enabled = !loading && !saving,
                    contentColor = ai.textButtonContent,
                ) {
                    Text(stringResource(if (loading) R.string.ai_running else R.string.ai_models))
                }
                Spacer(Modifier.weight(1f))
                PopupAnchor {
                    OverlayDropdownPreference(
                        title = modelListLabel,
                        items = models,
                        selectedIndex = models.indexOf(config.model),
                        onSelectedIndexChange = { config = config.copy(model = models[it]) },
                        modifier = Modifier.width(modelListWidth),
                        insideMargin = PaddingValues(start = 12.dp),
                        maxHeight = 320.dp,
                        enabled = !loading && !saving && models.isNotEmpty(),
                        showValue = false,
                        onExpandedChange = { if (it) dismissKeyboard() },
                    )
                }
            }
            if (models.isEmpty()) {
                Text(
                    stringResource(R.string.ai_empty_models),
                    style = MiuixTheme.textStyles.footnote1,
                    color = ai.secondaryText,
                )
            }
            PopupAnchor {
                OverlayDropdownPreference(
                    title = stringResource(R.string.ai_protocol),
                    items = listOf("Chat Completions", "Responses"),
                    selectedIndex = if (config.responses) 1 else 0,
                    onSelectedIndexChange = { config = config.copy(responses = it == 1) },
                    insideMargin = PaddingValues(0.dp),
                    enabled = !saving,
                    onExpandedChange = { if (it) dismissKeyboard() },
                )
            }
            PopupAnchor {
                OverlayDropdownPreference(
                    title = stringResource(R.string.ai_execution_mode),
                    items = listOf(
                        stringResource(R.string.ai_execution_confirm),
                        stringResource(R.string.ai_execution_auto),
                    ),
                    selectedIndex = if (config.autoExecute) 1 else 0,
                    onSelectedIndexChange = { config = config.copy(autoExecute = it == 1) },
                    insideMargin = PaddingValues(0.dp),
                    enabled = !saving,
                    onExpandedChange = { if (it) dismissKeyboard() },
                )
            }
            ArrowPreference(
                title = stringResource(if (config.documentTree.isEmpty()) R.string.ai_directory_choose else R.string.ai_directory_change),
                insideMargin = PaddingValues(0.dp),
                enabled = !saving,
                onClick = { dismissKeyboard(); directoryPicker.launch(null) },
            )
            if (config.documentTree.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        android.net.Uri.parse(config.documentTree).lastPathSegment.orEmpty(),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MiuixTheme.textStyles.footnote1,
                        color = ai.secondaryText,
                    )
                    IconButton(
                        onClick = { releaseTemporaryDirectory(); config = config.copy(documentTree = "") },
                        enabled = !saving,
                    ) {
                        Icon(MiuixIcons.Delete, stringResource(R.string.ai_directory_remove))
                    }
                }
            }
            if (directoryError) {
                Text(
                    stringResource(R.string.ai_directory_failed),
                    color = MiuixTheme.colorScheme.error,
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
            ArrowPreference(
                title = stringResource(R.string.ai_mcp_title),
                insideMargin = PaddingValues(0.dp),
                enabled = !saving,
                endActions = {
                    Text(
                        stringResource(R.string.ai_mcp_add),
                        color = ai.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                onClick = { onMcpChanged(); dismissKeyboard(); editingMcp = McpServerConfig() },
            )
            config.mcpServers.forEach { server ->
                ArrowPreference(
                    title = server.name,
                    insideMargin = PaddingValues(0.dp),
                    enabled = !saving,
                    onClick = { onMcpChanged(); dismissKeyboard(); editingMcp = server },
                    endActions = {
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
                    },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onBack,
                    enabled = !saving,
                    modifier = Modifier.weight(1f),
                    colors = actionColors,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = { onSave(config) },
                    enabled = !saving,
                    modifier = Modifier.weight(1f),
                    colors = primaryActionColors,
                ) {
                    Text(stringResource(R.string.ai_save))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    editingMcp?.let { server ->
        val exists = config.mcpServers.any { it.id == server.id }
        MiuixMcpServerEditor(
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
private fun MiuixMcpServerEditor(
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
    val ai = rememberMiuixAiColors()
    val fieldColors = miuixAiTextFieldColors(ai)
    val actionColors = miuixAiButtonColors(ai)
    val primaryActionColors = miuixAiButtonColors(ai, primary = true)
    var draft by remember(initial.id) { mutableStateOf(initial) }
    var invalid by remember(initial.id) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    fun update(value: McpServerConfig) {
        draft = value
        invalid = false
        onChanged()
    }

    WindowDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = stringResource(if (isNew) R.string.ai_mcp_add else R.string.ai_mcp_server),
        backgroundColor = ai.dialogBackground,
        titleColor = ai.dialogTitle,
        summaryColor = ai.dialogSummary,
    ) {
        Column(
            Modifier
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextField(
                value = draft.name,
                onValueChange = { update(draft.copy(name = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = stringResource(R.string.ai_mcp_name),
                singleLine = true,
                enabled = !testing,
                colors = fieldColors,
            )
            TextField(
                value = draft.url,
                onValueChange = { update(draft.copy(url = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = stringResource(R.string.ai_mcp_url),
                singleLine = true,
                enabled = !testing,
                colors = fieldColors,
            )
            TextField(
                value = draft.token,
                onValueChange = { update(draft.copy(token = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = stringResource(R.string.ai_mcp_token),
                singleLine = true,
                enabled = !testing,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = PasswordVisualTransformation(),
                colors = fieldColors,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FlatButton(
                    onClick = { focusManager.clearFocus(); keyboard?.hide(); onTest(draft.copy(url = draft.url.trim())) },
                    enabled = !testing,
                    contentColor = ai.textButtonContent,
                ) {
                    Text(stringResource(if (testing) R.string.ai_running else R.string.ai_mcp_test))
                }
                Spacer(Modifier.weight(1f))
                if (!isNew) {
                    FlatButton(
                        onClick = onDelete,
                        enabled = !testing,
                        contentColor = ai.textButtonContent,
                    ) {
                        Text(stringResource(R.string.action_delete))
                    }
                }
            }
            if (invalid) {
                Text(
                    stringResource(R.string.ai_mcp_invalid),
                    color = MiuixTheme.colorScheme.error,
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
            notice?.let {
                Text(it, style = MiuixTheme.textStyles.footnote1, color = ai.secondaryText)
            }
            if (toolNames.isNotEmpty()) {
                Text(
                    toolNames.joinToString(" · "),
                    style = MiuixTheme.textStyles.footnote1,
                    color = ai.secondaryText,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    colors = actionColors,
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = {
                        val updated = draft.copy(name = draft.name.trim(), url = draft.url.trim())
                        if (updated.name.isBlank() || updated.url.toHttpUrlOrNull() == null) invalid = true else onSave(updated)
                    },
                    enabled = !testing,
                    modifier = Modifier.weight(1f),
                    colors = primaryActionColors,
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            }
        }
    }
}
