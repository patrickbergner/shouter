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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.emontis.shouter.ui.Editing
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
                // The editor starts from the saved draft and saves every change back to it; an editing
                // session survives a recreation but not a cold start
                val editing = rememberSaveable(stateSaver = Editing.Saver) { mutableStateOf<Editing?>(null) }
                val editor = remember { EditorState(Store.data.value.draft, editing) }
                LaunchedEffect(editor) {
                    snapshotFlow { editor.toDraft() }.collect { Store.setDraft(it) }
                }
                var settings by rememberSaveable { mutableStateOf(false) }
                BackHandler(enabled = settings) { settings = false }
                if (settings) {
                    SettingsScreen(data.settings, hasRecent = data.recent.isNotEmpty(), onBack = { settings = false })
                } else {
                    HomeScreen(data, editor, onSettings = { settings = true })
                }
            }
        }
    }
}
