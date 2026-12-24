package com.example.add1.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.add1.R

private val Sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/** The frame of every screen: a teal header, and a light sheet with rounded corners below it. */
@Composable
fun Screen(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxSize()) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "Back") }
                }
                Column(Modifier.weight(1f).padding(start = if (onBack == null) 12.dp else 4.dp)) {
                    Text(
                        title, style = MaterialTheme.typography.headlineSmall, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() },
                    )
                    if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium)
                }
                actions()
            }
            Surface(color = MaterialTheme.colorScheme.background, shape = Sheet, modifier = Modifier.fillMaxSize()) {
                Column(content = content)
            }
        }
    }
}

/** The usual scrolling body of a [Screen]. [bar] stays at the bottom, for the main button of the screen. */
@Composable
fun ScreenList(
    state: LazyListState = rememberLazyListState(),
    bar: (@Composable ColumnScope.() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    Column {
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
        if (bar != null) {
            Surface(shadowElevation = 12.dp) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp), content = bar,
                )
            }
        }
    }
}

/** Shows [content] once [value] is there. Until then: a spinner, or what went wrong and a way to retry. */
@Composable
fun <T : Any> Loaded(value: T?, error: String?, onRetry: () -> Unit, content: @Composable (T) -> Unit) {
    when {
        value != null -> content(value)
        error != null -> Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(error, textAlign = TextAlign.Center)
            Button(onClick = onRetry) { Text("Try again") }
        }
        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.semantics { contentDescription = "Loading" })
        }
    }
}

/** [picture] goes on the left. A card that opens something gets an arrow on the right. */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    picture: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val shape = MaterialTheme.shapes.large
    val body: @Composable () -> Unit = {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            picture?.invoke()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
            if (onClick != null) {
                Icon(painterResource(R.drawable.ic_open), contentDescription = null, tint = MaterialTheme.colorScheme.outline)
            }
        }
    }
    if (onClick != null) {
        Surface(onClick, modifier.fillMaxWidth(), shape = shape, border = border, content = body)
    } else {
        Surface(modifier.fillMaxWidth(), shape = shape, border = border, content = body)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = modifier.padding(top = 8.dp).semantics { heading() })
}

/** Less important text. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) {
    Text(text, modifier, textAlign = align, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

enum class Tone { GOOD, ATTENTION, QUIET }

@Composable
fun StatusTag(text: String, tone: Tone) {
    val colors = MaterialTheme.colorScheme
    val (background, foreground) = when (tone) {
        Tone.GOOD -> colors.primaryContainer to colors.onPrimaryContainer
        Tone.ATTENTION -> colors.tertiaryContainer to colors.onTertiaryContainer
        Tone.QUIET -> colors.surfaceVariant to colors.onSurfaceVariant
    }
    Surface(color = background, contentColor = foreground, shape = RoundedCornerShape(8.dp)) {
        Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

@Composable
fun Warning(text: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), color = colors.tertiaryContainer, contentColor = colors.onTertiaryContainer, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Filled.Warning, contentDescription = "Warning", Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun MainButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    @DrawableRes icon: Int? = null,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth().heightIn(min = 54.dp),
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(22.dp).semantics { contentDescription = "Please wait" }, strokeWidth = 2.dp)
        } else {
            if (icon != null) {
                Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp))
                Gap()
            }
            Text(text, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun SecondButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.heightIn(min = 48.dp),
    ) { Text(text, textAlign = TextAlign.Center) }
}

/** One of several options, for example a day, a time or a category. */
@Composable
fun Choice(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = if (selected) colors.primary else colors.surface,
        contentColor = if (selected) colors.onPrimary else colors.onSurface,
        border = if (selected) null else BorderStroke(1.dp, colors.outlineVariant),
        modifier = modifier,
    ) {
        Box(Modifier.heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
    }
}

/** Minus, number, plus. [what] is read out by screen readers, for example "Fewer packs of Dolo". */
@Composable
fun Stepper(value: Int, range: IntRange, what: String, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        StepButton("−", "Fewer $what", value > range.first) { onChange(value - 1) }
        Text(
            "$value", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 32.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        StepButton("+", "More $what", value < range.last) { onChange(value + 1) }
    }
}

@Composable
private fun StepButton(sign: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick, enabled = enabled, modifier = Modifier.semantics { contentDescription = description }) {
        val colors = MaterialTheme.colorScheme
        Surface(
            color = if (enabled) colors.primaryContainer else colors.surfaceVariant,
            contentColor = if (enabled) colors.onPrimaryContainer else colors.outline,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.size(36.dp),
        ) {
            Box(contentAlignment = Alignment.Center) { Text(sign, style = MaterialTheme.typography.titleLarge) }
        }
    }
}

@Composable
fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    secret: Boolean = false,
    lines: Int = 1,
    hint: String? = null,
    @DrawableRes icon: Int? = null,
    imeAction: ImeAction = if (lines > 1) ImeAction.Default else ImeAction.Next,
    onDone: () -> Unit = {},
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        leadingIcon = icon?.let { { Icon(painterResource(it), contentDescription = null) } },
        supportingText = hint?.let { { Text(it) } },
        singleLine = lines == 1,
        minLines = lines,
        shape = MaterialTheme.shapes.medium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface, unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        ),
        visualTransformation = if (secret && !visible) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else keyboard, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        trailingIcon = if (!secret) null else {
            { TextButton(onClick = { visible = !visible }) { Text(if (visible) "Hide" else "Show") } }
        },
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, dismiss: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onConfirm() }) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss) } },
    )
}

/** A label on the left and a value on the right. */
@Composable
fun Line(label: String, value: String, strong: Boolean = false, quiet: Boolean = false) {
    val style = when {
        strong -> MaterialTheme.typography.titleMedium
        quiet -> MaterialTheme.typography.bodyMedium
        else -> MaterialTheme.typography.bodyLarge
    }
    val color = if (quiet) MaterialTheme.colorScheme.onSurfaceVariant else LocalContentColor.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, Modifier.weight(1f), style = style, color = color)
        Text(value, style = style, color = color)
    }
}

@Composable
fun Gap(size: Int = 8) = Spacer(Modifier.size(size.dp))
