package org.openmw.performance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.openmw.R
import org.openmw.ui.theme.MwBone
import org.openmw.ui.theme.MwBoneBright
import org.openmw.ui.theme.MwBoneDim
import org.openmw.ui.theme.MwBronzeDark
import org.openmw.ui.theme.MwBronzeLight
import org.openmw.ui.theme.MwSlotBg
import org.openmw.ui.theme.MwSlotWorn

/** The button beside Play: always shows the mode the next start will use. */
@Composable
fun PerformanceModeButton(
    mode: PerformanceMode,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.onFocusChanged { focused = it.isFocused },
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MwSlotBg, disabledContainerColor = MwSlotBg),
        border = BorderStroke(if (focused) 3.dp else 1.dp, if (focused) MwBoneBright else MwBronzeDark),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.performance_mode_title),
                color = MwBoneDim, fontSize = 11.sp, maxLines = 1,
            )
            Text(
                mode.label,
                color = MwBronzeLight, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** All modes with what each one does. Opens on the current one, so A keeps it and B closes. */
@Composable
fun PerformanceModeDialog(
    current: PerformanceMode,
    onChoose: (PerformanceMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val currentFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // The rows exist one frame after the dialog window does.
        withFrameNanos { }
        runCatching { currentFocus.requestFocus() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.performance_mode_title), fontSize = 18.sp) },
        text = {
            Column(
                Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PerformanceMode.entries.forEach { mode ->
                    ModeRow(
                        mode = mode,
                        active = mode == current,
                        modifier = if (mode == current) Modifier.focusRequester(currentFocus) else Modifier,
                        onClick = { onChoose(mode) },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
private fun ModeRow(mode: PerformanceMode, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val edge = when {
        focused -> MwBoneBright
        active -> MwBronzeLight
        else -> MwBronzeDark
    }
    Row(
        modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (active) MwSlotWorn else MwSlotBg)
            .border(if (focused) 3.dp else 1.dp, edge, shape)
            .semantics { selected = active }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                mode.label,
                color = if (active) MwBronzeLight else MwBone, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            )
            Text(mode.summary, color = MwBoneDim, fontSize = 12.sp, lineHeight = 15.sp)
        }
        if (active) Box(Modifier.padding(start = 8.dp).size(9.dp).clip(CircleShape).background(MwBronzeLight))
    }
}
