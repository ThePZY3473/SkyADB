package com.CutePZY.SkyADB.ui.apps

import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.CutePZY.SkyADB.AppServices
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.apps.DeviceAppsProbe
import com.CutePZY.SkyADB.files.LocalFileManager
import com.CutePZY.SkyADB.i18n.appString
import com.CutePZY.SkyADB.model.AdbOperationResult
import com.CutePZY.SkyADB.model.AppInfo
import com.CutePZY.SkyADB.model.OperationStatus
import com.CutePZY.SkyADB.repository.AdbRepository
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AppsUiState(
    val query: String = "",
    val filter: AppFilter = AppFilter.All,
    val apps: List<AppInfo> = emptyList(),
    val iconRevision: Long = 0,
    val pendingAction: AppPendingAction? = null,
    val pendingExportPackage: String? = null,
    val operationStatus: OperationStatus = OperationStatus.Idle,
    val loading: Boolean = false,
    val selectionMode: Boolean = false,
    val selectedPackages: Set<String> = emptySet(),
) {
    val filteredApps: List<AppInfo>
        get() {
            val typedApps = when (filter) {
                AppFilter.All -> apps
                AppFilter.User -> apps.filterNot { it.isSystem }
                AppFilter.System -> apps.filter { it.isSystem }
            }
            return if (query.isBlank()) {
                typedApps
            } else {
                typedApps.filter {
                    it.packageName.contains(query, ignoreCase = true) ||
                        it.label.contains(query, ignoreCase = true)
                }
            }
        }
}

enum class AppFilter(@param:StringRes val labelRes: Int) {
    All(R.string.apps_filter_all),
    User(R.string.apps_filter_user),
    System(R.string.apps_filter_system),
}

sealed interface AppPendingAction {
    val packageName: String

    data class Uninstall(override val packageName: String) : AppPendingAction
    data class SetEnabled(
        override val packageName: String,
        val enabled: Boolean,
        val isSystem: Boolean,
    ) : AppPendingAction
}

class AppsViewModel(
    private val fileManager: LocalFileManager = AppServices.localFileManager,
    private val adbRepository: AdbRepository = AppServices.adbRepository,
) : ViewModel() {
    private val state = MutableStateFlow(AppsUiState())
    val uiState: StateFlow<AppsUiState> = state.asStateFlow()
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loadJob: Job? = null
    @Volatile
    private var probe: DeviceAppsProbe? = null

    fun onQueryChanged(value: String) {
        state.value = state.value.copy(query = value)
    }

    fun onFilterChanged(filter: AppFilter) {
        state.value = state.value.copy(filter = filter)
    }

    fun loadApps(force: Boolean = false) {
        if (!force && state.value.apps.isNotEmpty()) return
        loadAppsInternal(silent = false)
    }

    private fun loadAppsInternal(silent: Boolean) {
        val previous = loadJob
        previous?.cancel()
        loadJob = viewModelScope.launch {
            previous?.join()
            if (!silent) {
                state.update { snapshot ->
                    snapshot.copy(
                        loading = true,
                        operationStatus = OperationStatus.Running(appString(R.string.apps_loading_list)),
                    )
                }
            }
            try {
                val apps = withContext(Dispatchers.IO + NonCancellable) {
                    runCatching { probe?.close() }
                    probe = null
                    val opened = DeviceAppsProbe.open(AppServices.context, AppServices.kadbManager)
                    probe = opened
                    opened.list()
                }
                state.update { snapshot ->
                    snapshot.copy(
                        apps = apps,
                        iconRevision = snapshot.iconRevision + 1,
                        loading = false,
                        operationStatus = if (silent) {
                            snapshot.operationStatus
                        } else {
                            OperationStatus.Success(appString(R.string.apps_loaded_count, apps.size))
                        },
                    )
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                withContext(Dispatchers.IO + NonCancellable) {
                    runCatching { probe?.close() }
                    probe = null
                }
                val fallback = adbRepository.listPackages()
                state.update { snapshot ->
                    val fallbackApps = (fallback as? AdbOperationResult.Success)?.data
                    snapshot.copy(
                        apps = fallbackApps ?: if (silent) snapshot.apps else emptyList(),
                        iconRevision = snapshot.iconRevision + 1,
                        loading = false,
                        operationStatus = if (silent) {
                            snapshot.operationStatus
                        } else {
                            when (fallback) {
                                is AdbOperationResult.Success -> OperationStatus.Failed(
                                    text = appString(R.string.apps_probe_unavailable),
                                    suggestion = appString(R.string.apps_probe_unavailable_hint),
                                )
                                is AdbOperationResult.Failure -> OperationStatus.Failed(fallback.message, fallback.suggestion)
                            }
                        },
                    )
                }
            }
        }
    }

    suspend fun loadIcon(packageName: String): Bitmap? =
        try {
            probe?.icon(packageName)
        } catch (_: java.io.IOException) {
            null
        } catch (_: IllegalStateException) {
            null
        }

    override fun onCleared() {
        val loading = loadJob
        cleanupScope.launch {
            loading?.join()
            runCatching { probe?.close() }
            probe = null
        }
        super.onCleared()
    }

    fun launchApp(packageName: String) {
        runAppAction(appString(R.string.apps_launching, packageName)) { adbRepository.launchApp(packageName) }
    }

    fun forceStopApp(packageName: String) {
        runAppAction(appString(R.string.apps_stopping, packageName)) { adbRepository.forceStopApp(packageName) }
    }

    fun uninstallApp(packageName: String) {
        state.value = state.value.copy(pendingAction = AppPendingAction.Uninstall(packageName))
    }

    fun setAppEnabled(app: AppInfo, enabled: Boolean) {
        state.value = state.value.copy(
            pendingAction = AppPendingAction.SetEnabled(
                packageName = app.packageName,
                enabled = enabled,
                isSystem = app.isSystem,
            ),
        )
    }

    fun requestExport(packageName: String) {
        state.value = state.value.copy(pendingExportPackage = packageName)
    }

    fun exportPendingApp(uri: Uri?) {
        val packageName = state.value.pendingExportPackage ?: return
        state.value = state.value.copy(pendingExportPackage = null)
        if (uri == null) return

        state.value = state.value.copy(operationStatus = OperationStatus.Running(appString(R.string.common_exporting_arg, packageName)))
        viewModelScope.launch(Dispatchers.IO) {
            val target = fileManager.createExportApkFile(packageName)
            try {
                when (val result = adbRepository.exportAppApk(packageName, target)) {
                    is AdbOperationResult.Success -> saveExportedApk(result.data, uri)
                    is AdbOperationResult.Failure -> {
                        state.value = state.value.copy(
                            operationStatus = OperationStatus.Failed(result.message, result.suggestion),
                        )
                    }
                }
            } finally {
                runCatching { target.delete() }
            }
        }
    }

    fun cancelPendingAction() {
        state.value = state.value.copy(pendingAction = null)
    }

    fun confirmPendingAction() {
        val action = state.value.pendingAction ?: return
        state.value = state.value.copy(pendingAction = null)
        when (action) {
            is AppPendingAction.Uninstall -> runAppAction(
                runningText = appString(R.string.apps_uninstalling, action.packageName),
                refreshAfterSuccess = true,
            ) {
                adbRepository.uninstall(action.packageName)
            }
            is AppPendingAction.SetEnabled -> runAppAction(
                runningText = if (action.enabled) {
                    appString(R.string.apps_enabling, action.packageName)
                } else {
                    appString(R.string.apps_disabling, action.packageName)
                },
                refreshAfterSuccess = true,
            ) {
                adbRepository.setAppEnabled(action.packageName, action.enabled)
            }
        }
    }

    fun toggleSelectionMode() {
        state.value = if (state.value.selectionMode) {
            state.value.copy(selectionMode = false, selectedPackages = emptySet())
        } else {
            state.value.copy(selectionMode = true)
        }
    }

    fun toggleSelect(packageName: String) {
        val current = state.value.selectedPackages
        state.value = state.value.copy(
            selectedPackages = if (packageName in current) current - packageName else current + packageName,
        )
    }

    fun selectAll() {
        state.value = state.value.copy(
            selectedPackages = state.value.filteredApps.map { it.packageName }.toSet(),
        )
    }

    fun clearSelection() {
        state.value = state.value.copy(selectedPackages = emptySet())
    }

    fun batchUninstallSelected() {
        val packages = state.value.selectedPackages.toList()
        if (packages.isEmpty()) return
        viewModelScope.launch {
            var succeeded = 0
            var failed = 0
            packages.forEachIndexed { index, packageName ->
                state.value = state.value.copy(
                    operationStatus = OperationStatus.Running(appString(R.string.apps_batch_processing, index + 1, packages.size)),
                )
                when (adbRepository.uninstall(packageName)) {
                    is AdbOperationResult.Success -> succeeded++
                    is AdbOperationResult.Failure -> failed++
                }
            }
            finishBatchOperation(succeeded, failed)
            refreshAppsSilently()
        }
    }

    fun batchExportSelected() {
        val packages = state.value.selectedPackages.toList()
        if (packages.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            var succeeded = 0
            var failed = 0
            packages.forEachIndexed { index, packageName ->
                state.value = state.value.copy(
                    operationStatus = OperationStatus.Running(appString(R.string.apps_batch_processing, index + 1, packages.size)),
                )
                val target = fileManager.createExportApkFile(packageName)
                try {
                    when (adbRepository.exportAppApk(packageName, target)) {
                        is AdbOperationResult.Success -> {
                            if (saveApkToDownloads(target, packageName)) succeeded++ else failed++
                        }
                        is AdbOperationResult.Failure -> failed++
                    }
                } finally {
                    runCatching { target.delete() }
                }
            }
            finishBatchOperation(succeeded, failed)
        }
    }

    private fun finishBatchOperation(succeeded: Int, failed: Int) {
        state.value = state.value.copy(
            selectionMode = false,
            selectedPackages = emptySet(),
            operationStatus = OperationStatus.Success(appString(R.string.apps_batch_complete, succeeded, failed)),
        )
    }

    private fun refreshAppsSilently() {
        loadAppsInternal(silent = true)
    }

    private fun saveApkToDownloads(file: File, packageName: String): Boolean = runCatching {
        val safeName = packageName.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "app" }
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!downloadsDir.exists()) downloadsDir.mkdirs()
        var target = File(downloadsDir, "$safeName.apk")
        var counter = 1
        while (target.exists()) {
            target = File(downloadsDir, "${safeName}_$counter.apk")
            counter++
        }
        file.inputStream().use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
    }.isSuccess

    private fun runAppAction(
        runningText: String,
        refreshAfterSuccess: Boolean = false,
        action: suspend () -> AdbOperationResult<Unit>,
    ) {
        state.value = state.value.copy(operationStatus = OperationStatus.Running(runningText))
        viewModelScope.launch {
            when (val result = action()) {
                is AdbOperationResult.Success -> {
                    state.value = state.value.copy(operationStatus = OperationStatus.Success(appString(R.string.apps_operation_complete)))
                    if (refreshAfterSuccess) {
                        loadApps(force = true)
                    }
                }
                is AdbOperationResult.Failure -> {
                    state.value = state.value.copy(
                        operationStatus = OperationStatus.Failed(result.message, result.suggestion),
                    )
                }
            }
        }
    }

    private fun saveExportedApk(file: File, uri: Uri) {
        runCatching {
            fileManager.copyToUri(file, uri)
        }.fold(
            onSuccess = {
                state.value = state.value.copy(operationStatus = OperationStatus.Success(appString(R.string.apps_export_complete)))
            },
            onFailure = { error ->
                state.value = state.value.copy(
                    operationStatus = OperationStatus.Failed(
                        text = appString(R.string.apps_save_apk_failed),
                        suggestion = error.message ?: appString(R.string.apps_save_apk_hint),
                    ),
                )
            },
        )
    }

}
