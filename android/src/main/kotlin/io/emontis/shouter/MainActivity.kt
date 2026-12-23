package io.emontis.shouter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.emontis.shouter.ui.EditorState
import io.emontis.shouter.ui.HomeScreen
import io.emontis.shouter.ui.SettingsScreen
import io.emontis.shouter.ui.ShouterTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            ShouterTheme {
                val data by Store.data.collectAsStateWithLifecycle()
                // The editor starts from the saved draft and editing session, and saves every change back to them
                val editor = remember { Store.data.value.let { EditorState(it.draft, it.editing) } }
                LaunchedEffect(editor) {
                    snapshotFlow { editor.toDraft() to editor.editing }.collect { (draft, editing) -> Store.setDraft(draft, editing) }
                }
                var settings by rememberSaveable { mutableStateOf(false) }
                BackHandler(enabled = settings) { settings = false }
                // Keeps where the main window was scrolled to while the settings are open
                val states = rememberSaveableStateHolder()
                if (settings) {
                    SettingsScreen(data.settings, hasRecent = data.recent.isNotEmpty(), onBack = { settings = false })
                } else {
                    states.SaveableStateProvider("home") { HomeScreen(data, editor, onSettings = { settings = true }) }
                }
            }
        }
    }
}
