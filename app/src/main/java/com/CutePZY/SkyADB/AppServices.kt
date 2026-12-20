package com.CutePZY.SkyADB

import android.content.Context
import com.CutePZY.SkyADB.adb.AdbHostCommandRunner
import com.CutePZY.SkyADB.adb.KadbManager
import com.CutePZY.SkyADB.adb.FastbootOtgManager
import com.CutePZY.SkyADB.ai.AgentSessions
import com.CutePZY.SkyADB.data.AppSettingsStore
import com.CutePZY.SkyADB.data.RecentDeviceStore
import com.CutePZY.SkyADB.discovery.AndroidAdbMdnsDiscovery
import com.CutePZY.SkyADB.discovery.AdbMdnsDiscovery
import com.CutePZY.SkyADB.discovery.LanAdbScanner
import com.CutePZY.SkyADB.discovery.NetworkInfoProvider
import com.CutePZY.SkyADB.download.NetworkDownloadManager
import com.CutePZY.SkyADB.files.LocalFileManager
import com.CutePZY.SkyADB.localapps.LocalAppExporter
import com.CutePZY.SkyADB.repository.DefaultAdbRepository
import com.CutePZY.SkyADB.scrcpy.CameraRepository
import com.CutePZY.SkyADB.scrcpy.ScrcpyRepository
import com.CutePZY.SkyADB.status.SystemStatusCollector
import com.CutePZY.SkyADB.usb.UsbOtgHost
import com.CutePZY.SkyADB.usb.UsbOtgActions

object AppServices {
    private var appContext: Context? = null

    val context: Context
        get() = requireNotNull(appContext) { "AppServices 尚未初始化 Context" }

    val kadbManager: KadbManager by lazy { KadbManager() }
    /** AI 工具使用的附加 ADB 会话池，主会话仍由 kadbManager 持有。 */
    val agentSessions: AgentSessions by lazy { AgentSessions(kadbManager) }
    val fastbootOtgManager: FastbootOtgManager by lazy { FastbootOtgManager() }
    val usbOtgHost: UsbOtgHost by lazy {
        UsbOtgHost(requireNotNull(appContext) { "AppServices 尚未初始化 Context" })
    }
    val usbOtgActions: UsbOtgActions by lazy {
        UsbOtgActions(usbOtgHost)
    }
    val downloadManager: NetworkDownloadManager by lazy { NetworkDownloadManager(appContext) }
    val localFileManager: LocalFileManager by lazy {
        LocalFileManager(requireNotNull(appContext) { "AppServices 尚未初始化 Context" })
    }
    val localAppExporter: LocalAppExporter by lazy {
        LocalAppExporter(requireNotNull(appContext) { "AppServices 尚未初始化 Context" })
    }
    val settingsStore: AppSettingsStore by lazy {
        AppSettingsStore(requireNotNull(appContext) { "AppServices 尚未初始化 Context" })
    }
    val recentDeviceStore: RecentDeviceStore by lazy {
        RecentDeviceStore(requireNotNull(appContext) { "AppServices 尚未初始化 Context" })
    }
    val networkInfoProvider: NetworkInfoProvider by lazy {
        NetworkInfoProvider(requireNotNull(appContext) { "AppServices 尚未初始化 Context" })
    }
    val lanAdbScanner: LanAdbScanner by lazy { LanAdbScanner() }
    val adbMdnsDiscovery: AdbMdnsDiscovery by lazy {
        AndroidAdbMdnsDiscovery(requireNotNull(appContext) { "AppServices 尚未初始化 Context" })
    }
    val adbRepository: DefaultAdbRepository by lazy {
        DefaultAdbRepository(kadbManager, fastbootOtgManager, usbOtgHost, recentDeviceStore, settingsStore)
    }
    val adbHostCommandRunner: AdbHostCommandRunner by lazy {
        AdbHostCommandRunner(adbRepository, kadbManager)
    }
    val scrcpyRepository: ScrcpyRepository by lazy {
        ScrcpyRepository(requireNotNull(appContext) { "AppServices 尚未初始化 Context" }, kadbManager)
    }
    val cameraRepository: CameraRepository by lazy {
        CameraRepository(requireNotNull(appContext) { "AppServices 尚未初始化 Context" }, kadbManager)
    }
    val systemStatusCollector: SystemStatusCollector by lazy {
        SystemStatusCollector(kadbManager)
    }

    fun initialize(context: Context) {
        appContext = context.applicationContext
    }
}
