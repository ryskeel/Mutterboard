package it.palsoftware.pastiera.mutterboard

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.palsoftware.pastiera.R
import it.palsoftware.pastiera.SettingsManager

/**
 * Settings > Auto-correction > Failing keys. Picks the letters TypoModel treats
 * as likely to go missing (its wornKeys), by hand or through FailingKeyTest.
 *
 * The test reads raw key events on a focused box, not a text field. A field
 * would bring this keyboard up, and its autocorrect would quietly put back the
 * very letters the test is counting.
 */
@Composable
fun FailingKeysScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var keys by remember { mutableStateOf(SettingsManager.getFailingKeys(context)) }
    fun save(newKeys: String) {
        SettingsManager.setFailingKeys(context, newKeys)
        keys = SettingsManager.getFailingKeys(context)
    }

    var mode by remember { mutableStateOf<Mode>(Mode.Pick) }

    Scaffold(
        topBar = {
            Surface(
                modifier = Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars),
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.settings_back_content_description)
                        )
                    }
                    Text(
                        text = stringResource(R.string.failing_keys_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (val m = mode) {
                Mode.Pick -> PickKeys(
                    keys = keys,
                    onToggle = { c -> save(if (c in keys) keys.replace(c.toString(), "") else keys + c) },
                    onClear = { save("") },
                    onTest = { mode = Mode.Testing(emptyList()) }
                )
                is Mode.Testing -> KeyTest(
                    done = m.done,
                    onLine = { line ->
                        val done = m.done + line
                        mode = if (done.size == FailingKeyTest.LINES.size) {
                            Mode.Results(FailingKeyTest.count(done))
                        } else {
                            Mode.Testing(done)
                        }
                    },
                    onCancel = { mode = Mode.Pick }
                )
                is Mode.Results -> Results(
                    counts = m.counts,
                    onUse = { found -> save(found); mode = Mode.Pick },
                    onAgain = { mode = Mode.Testing(emptyList()) },
                    onBack = { mode = Mode.Pick }
                )
            }
        }
    }
}

private sealed class Mode {
    object Pick : Mode()
    data class Testing(val done: List<Pair<String, String>>) : Mode()
    data class Results(val counts: List<FailingKeyTest.LetterCount>) : Mode()
}

private val ROWS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

@Composable
private fun PickKeys(keys: String, onToggle: (Char) -> Unit, onClear: () -> Unit, onTest: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.failing_keys_description),
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = stringResource(R.string.failing_keys_pick),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ROWS.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { c -> KeyCap(c, selected = c in keys) { onToggle(c) } }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onTest) { Text(stringResource(R.string.failing_keys_find)) }
            if (keys.isNotEmpty()) {
                OutlinedButton(onClick = onClear) { Text(stringResource(R.string.failing_keys_clear)) }
            }
        }
    }
}

@Composable
private fun KeyCap(letter: Char, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.size(width = 30.dp, height = 40.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(6.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(letter.uppercase(), fontWeight = FontWeight.Medium, fontSize = 16.sp)
        }
    }
}

@Composable
private fun KeyTest(
    done: List<Pair<String, String>>,
    onLine: (Pair<String, String>) -> Unit,
    onCancel: () -> Unit
) {
    val target = FailingKeyTest.LINES[done.size]
    var typed by remember(done.size) { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || event.nativeKeyEvent.repeatCount > 0) {
                    return@onPreviewKeyEvent false
                }
                when (val code = event.nativeKeyEvent.keyCode) {
                    in AndroidKeyEvent.KEYCODE_A..AndroidKeyEvent.KEYCODE_Z -> {
                        typed += 'a' + (code - AndroidKeyEvent.KEYCODE_A); true
                    }
                    AndroidKeyEvent.KEYCODE_SPACE -> { typed += ' '; true }
                    AndroidKeyEvent.KEYCODE_ENTER -> {
                        if (typed.isNotBlank()) onLine(target to typed)
                        true
                    }
                    // Swallowed on purpose: fixing a dropped letter hides it.
                    AndroidKeyEvent.KEYCODE_DEL -> true
                    else -> false
                }
            }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.failing_keys_test_instructions),
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = stringResource(R.string.failing_keys_test_progress, done.size + 1, FailingKeyTest.LINES.size),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Text(text = target, style = MaterialTheme.typography.headlineSmall)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Text(
                text = typed.ifEmpty { stringResource(R.string.failing_keys_test_typed_hint) },
                style = MaterialTheme.typography.titleMedium,
                fontFamily = FontFamily.Monospace,
                color = if (typed.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(12.dp)
            )
        }
        TextButton(onClick = onCancel) { Text(stringResource(R.string.failing_keys_test_cancel)) }
    }
}

@Composable
private fun Results(
    counts: List<FailingKeyTest.LetterCount>,
    onUse: (String) -> Unit,
    onAgain: () -> Unit,
    onBack: () -> Unit
) {
    val found = FailingKeyTest.failing(counts)
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (found.isEmpty()) {
            Text(stringResource(R.string.failing_keys_result_none), style = MaterialTheme.typography.bodyMedium)
        } else {
            Text(stringResource(R.string.failing_keys_result_found), style = MaterialTheme.typography.bodyMedium)
            counts.filter { it.letter in found }.sortedByDescending { it.missed * 1.0 / it.asked }.forEach {
                Text(
                    text = stringResource(R.string.failing_keys_result_letter, it.letter.uppercase(), it.missed, it.asked),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (found.isNotEmpty()) Button(onClick = { onUse(found) }) { Text(stringResource(R.string.failing_keys_result_use)) }
            OutlinedButton(onClick = onAgain) { Text(stringResource(R.string.failing_keys_result_again)) }
            TextButton(onClick = onBack) { Text(stringResource(R.string.failing_keys_test_cancel)) }
        }
    }
}
