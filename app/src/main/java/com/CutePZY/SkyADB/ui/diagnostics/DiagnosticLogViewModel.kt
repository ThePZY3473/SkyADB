package com.CutePZY.SkyADB.ui.diagnostics

import androidx.lifecycle.ViewModel
import com.CutePZY.SkyADB.diagnostics.DiagnosticFormatter
import com.CutePZY.SkyADB.diagnostics.DiagnosticLog
import com.CutePZY.SkyADB.diagnostics.DiagnosticLogger
import kotlinx.coroutines.flow.StateFlow

class DiagnosticLogViewModel : ViewModel() {
    val logs: StateFlow<List<DiagnosticLog>> = DiagnosticLogger.logs

    fun clear() {
        DiagnosticLogger.clear()
    }

    fun copyText(logs: List<DiagnosticLog>): String {
        return DiagnosticFormatter.format(logs)
    }
}
