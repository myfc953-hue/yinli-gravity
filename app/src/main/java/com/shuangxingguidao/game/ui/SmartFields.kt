package com.shuangxingguidao.game.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

private fun formatNumber(v: Double): String {
    if (!v.isFinite()) return ""
    if (abs(v - v.roundToLong()) < 1e-9) return v.roundToLong().toString()
    return String.format(Locale.US, "%.6f", v).trimEnd('0').trimEnd('.')
}

/** Live numeric field that keeps a local text buffer, supports focus-based undo grouping, and syncs when idle. */
@Composable
fun OrbitNumberField(
    label: String,
    value: Double,
    onValueChange: (Double) -> Unit,
    modifier: Modifier = Modifier,
    onFocusStarted: () -> Unit = {},
    integer: Boolean = false,
    enabled: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(formatNumber(value)) }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(value) {
        if (!focused) text = formatNumber(value)
    }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw
            val t = raw.trim()
            if (t.isNotEmpty()) {
                if (integer) {
                    t.toIntOrNull()?.let { onValueChange(it.toDouble()) }
                } else {
                    t.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { onValueChange(it) }
                }
            }
        },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        singleLine = true,
        enabled = enabled,
        textStyle = MaterialTheme.typography.bodySmall,
        keyboardOptions = KeyboardOptions(keyboardType = if (integer) KeyboardType.Number else KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .onFocusChanged {
                if (it.isFocused && !focused) onFocusStarted()
                if (!it.isFocused && focused) {
                    text = formatNumber(value)
                }
                focused = it.isFocused
            },
    )
}

@Composable
fun OrbitTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onFocusStarted: () -> Unit = {},
    enabled: Boolean = true,
    singleLine: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        singleLine = singleLine,
        enabled = enabled,
        textStyle = MaterialTheme.typography.bodySmall,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .onFocusChanged {
                if (it.isFocused && !focused) onFocusStarted()
                focused = it.isFocused
            },
    )
}

fun prettyNumber(v: Double): String = formatNumber(v)
