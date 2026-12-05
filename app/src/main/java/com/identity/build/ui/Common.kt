@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.identity.build.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.identity.build.logic.Colour
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) {
        darkColorScheme(primary = Color(0xFF9DB4E8))
    } else {
        lightColorScheme(primary = Color(0xFF1F3864), secondary = Color(0xFF3A5A9A))
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

fun colourOf(c: Colour): Color = when (c) {
    Colour.GREEN, Colour.GREEN_RULE1 -> Color(0xFF2E7D32)
    Colour.BLUE -> Color(0xFF1565C0)
    Colour.RED -> Color(0xFFC62828)
    Colour.NEUTRAL -> Color(0xFF757575)
    Colour.NOT_LOGGED -> Color(0xFFEF6C00)
    Colour.OPEN -> Color(0xFF9E9E9E)
}

fun stateColour(s: String): Color = when (s) {
    "Expired", "Lost" -> Color(0xFFC62828)
    "Soon", "In progress" -> Color(0xFFEF6C00)
    "OK", "Won" -> Color(0xFF2E7D32)
    else -> Color(0xFF757575)
}

private val dayFmt = DateTimeFormatter.ofPattern("EEE dd.MM.yyyy", Locale.ENGLISH)
private val shortFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ENGLISH)
fun fmtDay(d: LocalDate): String = d.format(dayFmt)
fun fmtDate(iso: String?): String =
    if (iso.isNullOrBlank()) "" else try { LocalDate.parse(iso).format(shortFmt) } catch (e: Exception) { iso }

@Composable
fun Badge(text: String, color: Color) {
    Text(
        text,
        color = Color.White,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier
            .background(color, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

@Composable
fun StatCard(label: String, value: String, modifier: Modifier = Modifier, sub: String = "") {
    Card(modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** A row of chips where at most one is selected; tapping the selected one clears it. */
@Composable
fun ChipChoice(options: List<String>, selected: Int, onSelect: (Int) -> Unit, allowNone: Boolean = true) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, label ->
            FilterChip(
                selected = i == selected,
                onClick = { onSelect(if (i == selected && allowNone) -1 else i) },
                label = { Text(label) },
            )
        }
    }
}

@Composable
fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) },
    ) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label)
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun TextIn(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, singleLine: Boolean = true) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = singleLine,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun IntIn(label: String, value: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    var text by remember(value) { mutableStateOf(if (value == 0) "" else value.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { t ->
            val f = t.filter { it.isDigit() }.take(5)
            text = f
            onChange(f.toIntOrNull() ?: 0)
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

/** Free text with a dropdown of suggestions. */
@Composable
fun ChoiceIn(label: String, value: String, options: List<String>, onChange: (String) -> Unit, allowEmpty: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(label) },
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = { open = true }) { Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choose") }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (allowEmpty) {
                DropdownMenuItem(text = { Text("(none)") }, onClick = { onChange(""); open = false })
            }
            options.forEach { o ->
                DropdownMenuItem(text = { Text(o) }, onClick = { onChange(o); open = false })
            }
        }
    }
}

/** A date field that opens the phone's date picker. Value is ISO (yyyy-MM-dd) or null. */
@Composable
fun DateIn(label: String, value: String?, onChange: (String?) -> Unit, clearable: Boolean = true) {
    val ctx = LocalContext.current
    Box(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = fmtDate(value),
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            singleLine = true,
            trailingIcon = {
                if (clearable && !value.isNullOrBlank()) {
                    IconButton(onClick = { onChange(null) }) { Icon(Icons.Filled.Clear, contentDescription = "Clear") }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Box(
            Modifier
                .matchParentSize()
                .padding(end = if (clearable && !value.isNullOrBlank()) 48.dp else 0.dp)
                .clickable {
                    val init = value?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
                    DatePickerDialog(
                        ctx,
                        { _, y, m, d -> onChange(LocalDate.of(y, m + 1, d).toString()) },
                        init.year, init.monthValue - 1, init.dayOfMonth,
                    ).show()
                },
        )
    }
}
