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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.palsoftware.pastiera.R
import it.palsoftware.pastiera.SettingsManager

/**
 * Settings > Auto-correction > Failing keys: the letters TypoModel treats as
 * likely to go missing (its wornKeys). Pressing a key on the hardware keyboard
 * marks it, because that is what Ry reached for first; tapping the grid does
 * the same.
 *
 * There was a key test (type five pangrams, blame the keys whose letters went
 * missing). It found nothing on Ry's phone twice, though A and T fail on it:
 * a key that fails a few percent of the time drops less than once in five
 * lines, and someone taking a test presses the weak keys harder. What found
 * his keys was counting which letters autocorrect put back over days of real
 * typing; that is the way to bring detection back, if it comes back.
 */
@Composable
fun FailingKeysScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var keys by remember { mutableStateOf(SettingsManager.getFailingKeys(context)) }
    fun save(newKeys: String) {
        SettingsManager.setFailingKeys(context, newKeys)
        keys = SettingsManager.getFailingKeys(context)
    }
    fun toggle(c: Char) = save(if (c in keys) keys.replace(c.toString(), "") else keys + c)

    // Not a text field: one would bring the keyboard up and type the letter.
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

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
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .focusRequester(focus)
                .focusable()
                .onPreviewKeyEvent { event ->
                    val code = event.nativeKeyEvent.keyCode
                    if (code !in AndroidKeyEvent.KEYCODE_A..AndroidKeyEvent.KEYCODE_Z) return@onPreviewKeyEvent false
                    if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
                        toggle('a' + (code - AndroidKeyEvent.KEYCODE_A))
                    }
                    true
                }
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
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
                        row.forEach { c -> KeyCap(c, selected = c in keys) { toggle(c) } }
                    }
                }
            }
            if (keys.isNotEmpty()) {
                OutlinedButton(onClick = { save("") }) { Text(stringResource(R.string.failing_keys_clear)) }
            }
        }
    }
}

private val ROWS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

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
