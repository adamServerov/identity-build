@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.sobran.ui

import app.sobran.data.L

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
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object Palette {
    val violet = Color(0xFF7C5CFF)
    val pink = Color(0xFFFF5CA8)
    val lime = Color(0xFFB8F34A)
    val green = Color(0xFF2FD682)
    val blue = Color(0xFF4F8BFF)
    val red = Color(0xFFFF5C6C)
    val orange = Color(0xFFFFA43A)
    val grey = Color(0xFF8A8F9C)
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) {
        darkColorScheme(
            primary = Palette.violet, onPrimary = Color.White,
            secondary = Palette.lime, onSecondary = Color(0xFF14161B),
            tertiary = Palette.pink,
            background = Color(0xFF0E0F13), onBackground = Color(0xFFECEDF2),
            surface = Color(0xFF14161B), onSurface = Color(0xFFECEDF2),
            surfaceVariant = Color(0xFF1E2129), onSurfaceVariant = Color(0xFFA3A8B5),
            surfaceContainer = Color(0xFF181A20), surfaceContainerHigh = Color(0xFF1E2129),
            surfaceContainerHighest = Color(0xFF252833), surfaceContainerLow = Color(0xFF15171C),
            secondaryContainer = Color(0xFF2E2560), onSecondaryContainer = Color(0xFFE5DEFF),
            primaryContainer = Color(0xFF2E2560), onPrimaryContainer = Color(0xFFE5DEFF),
            outline = Color(0xFF3A3E4A), outlineVariant = Color(0xFF2A2D36),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF5B3FE0), onPrimary = Color.White,
            secondary = Color(0xFF5E8F00), tertiary = Color(0xFFD6337E),
            background = Color(0xFFF6F5FB), surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFECEAF5), surfaceContainer = Color(0xFFF1EFF9),
            secondaryContainer = Color(0xFFE6E0FF), primaryContainer = Color(0xFFE6E0FF),
        )
    }
    val shapes = androidx.compose.material3.Shapes(
        small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(26.dp),
    )
    MaterialTheme(colorScheme = scheme, shapes = shapes, content = content)
}

private val shortFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.forLanguageTag("ru-RU"))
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
                IconButton(onClick = { open = true }) { Icon(Icons.Filled.ArrowDropDown, contentDescription = L("Выбрать", "Choose")) }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (allowEmpty) {
                DropdownMenuItem(text = { Text(L("(не выбрано)", "(none)")) }, onClick = { onChange(""); open = false })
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
                    IconButton(onClick = { onChange(null) }) { Icon(Icons.Filled.Clear, contentDescription = L("Очистить", "Clear")) }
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
