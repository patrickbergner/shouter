package io.emontis.shouter.ui

import android.app.LocaleManager
import android.os.LocaleList
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.emontis.shouter.Appearance
import io.emontis.shouter.BuildConfig
import io.emontis.shouter.Language
import io.emontis.shouter.R
import io.emontis.shouter.Settings
import io.emontis.shouter.Store
import io.emontis.shouter.applyAppearance

/** The settings: the app's own first, without a heading, then the full screen's and the recent texts' */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(settings: Settings, hasRecent: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val localeManager = remember { context.getSystemService(LocaleManager::class.java) }
    var appLanguage by remember { mutableStateOf(localeManager.applicationLocales.toLanguageTags()) }
    var confirmClear by remember { mutableStateOf(false) }
    val german = stringResource(R.string.language_german)
    val english = stringResource(R.string.language_english)

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Back, stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
        ) {
            // Applying it recreates the activity in the new mode
            Choice(
                title = stringResource(R.string.settings_appearance),
                summary = null,
                options = listOf(
                    Appearance.AUTO to stringResource(R.string.system_default),
                    Appearance.LIGHT to stringResource(R.string.appearance_light),
                    Appearance.DARK to stringResource(R.string.appearance_dark),
                ),
                selected = settings.appearance,
            ) { appearance ->
                Store.setSettings { it.copy(appearance = appearance) }
                applyAppearance(context, appearance)
            }
            // Changing it recreates the activity in the new language
            Choice(
                title = stringResource(R.string.settings_app_language),
                summary = null,
                options = listOf("" to stringResource(R.string.system_default), "de" to german, "en" to english),
                selected = when {
                    appLanguage.isEmpty() -> ""
                    appLanguage.startsWith("de") -> "de"
                    appLanguage.startsWith("en") -> "en"
                    else -> null
                },
            ) { tags ->
                appLanguage = tags
                localeManager.applicationLocales = LocaleList.forLanguageTags(tags)
            }

            SectionDivider()
            Section(stringResource(R.string.settings_full_screen))
            Toggle(stringResource(R.string.settings_brightness), null, settings.fullBrightness) { on ->
                Store.setSettings { it.copy(fullBrightness = on) }
            }
            Toggle(stringResource(R.string.settings_hyphenation), stringResource(R.string.settings_hyphenation_summary), settings.hyphenation) { on ->
                Store.setSettings { it.copy(hyphenation = on) }
            }
            // The language only chooses hyphenation patterns, so it is moot while hyphenation is off
            Choice(
                title = stringResource(R.string.settings_fallback_language),
                summary = stringResource(R.string.settings_fallback_language_summary),
                options = listOf(null to stringResource(R.string.follow_app_language), Language.GERMAN to german, Language.ENGLISH to english),
                selected = settings.fallbackLanguage,
                enabled = settings.hyphenation,
            ) { language ->
                Store.setSettings { it.copy(fallbackLanguage = language) }
            }

            SectionDivider()
            Section(stringResource(R.string.settings_recent))
            val clearColor = if (hasRecent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_ALPHA)
            ListItem(
                leadingContent = { Icon(Icons.Delete, null) },
                colors = ListItemDefaults.colors(headlineColor = clearColor, leadingIconColor = clearColor),
                modifier = Modifier.clickable(enabled = hasRecent, role = Role.Button) { confirmClear = true },
            ) {
                Text(stringResource(R.string.clear_recent))
            }

            Text(
                stringResource(R.string.version, BuildConfig.VERSION_NAME),
                Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.clear_recent)) },
            text = { Text(stringResource(R.string.clear_recent_confirm)) },
            confirmButton = { TextButton(onClick = { Store.clearRecent(); confirmClear = false }) { Text(stringResource(R.string.clear)) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Material's opacity for disabled content */
private const val DISABLED_ALPHA = 0.38f

/** The line between two sections, 24 dp from the last setting's text above and from the next section's heading below */
@Composable
private fun SectionDivider() {
    HorizontalDivider(Modifier.padding(top = 12.dp, bottom = 8.dp))
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

/**
 * A setting that is on or off, styled like a list item, with the switch centered beside the text however many lines
 * it takes, as in Android's Settings app (a list item would move it to the top once the summary wraps)
 */
@Composable
private fun Toggle(title: String, summary: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (summary != null) {
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** A setting with a few values, all on one row; each button is as wide as its label needs */
@Composable
private fun <T> Choice(
    title: String,
    summary: String?,
    options: List<Pair<T, String>>,
    selected: T?,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
) {
    val alpha = if (enabled) 1f else DISABLED_ALPHA
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha))
        if (summary != null) {
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha))
        }
        Spacer(Modifier.height(12.dp))
        ConnectedChoice(options, selected, enabled = enabled, fitLabels = true, onSelect = onSelect)
    }
}
