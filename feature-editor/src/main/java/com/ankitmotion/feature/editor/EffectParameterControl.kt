package com.ankitmotion.feature.editor

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ankitmotion.core.model.ParameterSchema
import com.ankitmotion.core.model.ParameterType
import java.util.Locale

private val effectColorPalette = listOf(
    "#FFFFFF", "#111827", "#38DDF5", "#2865D8", "#8B5CF6", "#EC4899",
    "#F45D48", "#FFB547", "#F4E06D", "#64D98B", "#A7B6C9", "#7B4A36"
)

private fun fmt(value: Float): String = String.format(Locale.US, "%.2f", value)

@Composable
internal fun EffectParameterControl(
    parameter: ParameterSchema,
    value: String,
    onValueChange: (String) -> Unit
) {
    when (parameter.type) {
        ParameterType.FLOAT -> {
            val minValue = parameter.minValue ?: 0f
            val maxValue = (parameter.maxValue ?: 3f).let { if (it <= minValue) minValue + 0.001f else it }
            val shown = (value.toFloatOrNull() ?: parameter.defaultValue.toFloatOrNull() ?: minValue)
                .coerceIn(minValue, maxValue)
            val range = "${fmt(minValue)}–${fmt(maxValue)}"
            Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${parameter.name} ($range)", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Text(fmt(shown), style = MaterialTheme.typography.labelSmall)
                }
                Slider(value = shown, valueRange = minValue..maxValue, onValueChange = { onValueChange(it.toString()) })
            }
        }
        ParameterType.COLOR -> {
            val selected = value.ifBlank { parameter.defaultValue }
            val choices = remember(selected) { (effectColorPalette + selected).distinct() }
            Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text("${parameter.name} · $selected", style = MaterialTheme.typography.bodySmall)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    choices.forEach { swatch ->
                        val color = runCatching { Color(AndroidColor.parseColor(swatch)) }.getOrDefault(Color.White)
                        Spacer(
                            Modifier.size(28.dp).clip(CircleShape).background(color).border(
                                width = if (swatch.equals(selected, ignoreCase = true)) 3.dp else 1.dp,
                                color = if (swatch.equals(selected, ignoreCase = true)) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            ).clickable { onValueChange(swatch) }
                        )
                    }
                }
            }
        }
        ParameterType.BOOLEAN -> {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(parameter.name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                Switch(
                    checked = value.toBooleanStrictOrNull() ?: parameter.defaultValue.toBooleanStrictOrNull() ?: false,
                    onCheckedChange = { onValueChange(it.toString()) }
                )
            }
        }
        ParameterType.VECTOR2 -> {
            val components = value.split(',').mapNotNull { it.trim().toFloatOrNull() }
            val minValue = parameter.minValue ?: -1f
            val maxValue = (parameter.maxValue ?: 1f).let { if (it <= minValue) minValue + 0.001f else it }
            listOf("X", "Y").forEachIndexed { index, axis ->
                val component = (components.getOrNull(index) ?: 0f).coerceIn(minValue, maxValue)
                Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${parameter.name} $axis", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text(fmt(component), style = MaterialTheme.typography.labelSmall)
                    }
                    Slider(value = component, valueRange = minValue..maxValue, onValueChange = { changed ->
                        val next = components.toMutableList().apply {
                            while (size < 2) add(0f)
                            this[index] = changed
                        }
                        onValueChange("${next[0]},${next[1]}")
                    })
                }
            }
        }
        ParameterType.URI -> OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(parameter.name) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
        )
    }
}
