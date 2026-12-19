package com.CutePZY.SkyADB.adb

import android.content.Context
import android.util.Log
import com.flyfishxu.kadb.cert.KadbCert
import com.flyfishxu.kadb.cert.KadbCertPolicy
import com.flyfishxu.kadb.cert.OkioFilePrivateKeyStore
import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.diagnostics.DiagnosticLogger
import com.CutePZY.SkyADB.diagnostics.DiagnosticModule
import com.CutePZY.SkyADB.i18n.appString
import java.io.File
import okio.Path.Companion.toPath

/** Kadb 主机身份持久化配置。 */
object AdbIdentityManager {
    private const val Tag = "SkyadbIdentity"

    fun initialize(context: Context) {
        val keyFile = File(context.filesDir, "adb_identity/adbkey.pem")
        KadbCert.configure(
            store = OkioFilePrivateKeyStore(keyFile.absolutePath.toPath()),
            policy = KadbCertPolicy(autoHealInvalidPrivateKey = true),
        )
        runCatching {
            KadbCert.ensureReady()
        }.onFailure { error ->
            Log.w(Tag, "ADB identity initialization failed", error)
            DiagnosticLogger.record(
                module = DiagnosticModule.App,
                operation = appString(R.string.diag_op_init_adb_identity),
                message = appString(R.string.diag_msg_adb_identity_failed),
                suggestion = appString(R.string.diag_suggestion_adb_identity_failed),
                cause = error,
            )
        }
    }
}
