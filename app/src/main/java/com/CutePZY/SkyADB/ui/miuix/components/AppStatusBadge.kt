package com.CutePZY.SkyADB.ui.miuix.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.CutePZY.SkyADB.model.ConnectionState
import com.CutePZY.SkyADB.ui.theme.Success
import com.CutePZY.SkyADB.ui.theme.Warning
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun AppStatusBadge(
    state: ConnectionState,
    modifier: Modifier = Modifier,
) {
    val color = when (state) {
        ConnectionState.Connected -> Success
        ConnectionState.Connecting -> MiuixTheme.colorScheme.primary
        ConnectionState.Failed -> MiuixTheme.colorScheme.error
        ConnectionState.Offline -> Warning
        ConnectionState.Disconnected -> MiuixTheme.colorScheme.onSurfaceVariantSummary
    }

    Box(
        modifier = modifier
            .background(color = color.copy(alpha = 0.12f), shape = RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = stringResource(state.labelRes),
            color = color,
            style = MiuixTheme.textStyles.footnote1,
        )
    }
}
