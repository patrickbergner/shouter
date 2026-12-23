package io.emontis.shouter

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.emontis.shouter.fit.Geometry
import io.emontis.shouter.fit.Typeset
import io.emontis.shouter.fit.Typesetter
import io.emontis.shouter.ui.Icons
import io.emontis.shouter.ui.SketchView
import io.emontis.shouter.ui.TypesetText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The item, full screen in landscape: its text, or the steps of a sequence. Only the X in the corner
 * or Back closes it: a tap that lands on the screen while the phone is held out to someone must not.
 */
class ShowActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_ENTRY = "entry"

        /** Shows [entry]. The intent names it only: a sequence of sketches can be too large for one. */
        fun intent(context: Context, entry: Entry): Intent = Intent(context, ShowActivity::class.java)
            .putExtra(EXTRA_ENTRY, entry.id)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val data = Store.data.value
        val item = intent.getStringExtra(EXTRA_ENTRY)?.let { data.entry(it) }?.item
            ?.takeIf { it.steps.isNotEmpty() }
            ?: run { finish(); return }
        setUpFullScreen(data.background, data.settings.fullBrightness)
        setContent {
            // A tap on the right half is the next step whatever the system's language is, so the dots and the edges are not
            // mirrored for one written from right to left either
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                ShowScreen(item, data.foreground, data.background, data.settings, onClose = ::finish)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
    }
}

/** The window as the full screen: the chosen background to the very edges, no bars, kept on, at full brightness if asked */
fun ComponentActivity.setUpFullScreen(background: Int, fullBrightness: Boolean) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.setBackgroundDrawable(background.toDrawable())
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    window.attributes = window.attributes.apply {
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        if (fullBrightness) screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
    }
    hideSystemBars()
}

/** Hides the bars; a swipe from the edge shows them for a moment. Called again on resume, since they come back after a dialog. */
fun ComponentActivity.hideSystemBars() {
    WindowCompat.getInsetsController(window, window.decorView).apply {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsetsCompat.Type.systemBars())
    }
}

/** Above this many steps the position shows as a number instead of dots */
private const val MAX_DOTS = 12

@Composable
private fun ShowScreen(item: Item, foreground: Int, background: Int, settings: Settings, onClose: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val count = item.steps.size
    var screen by remember { mutableStateOf(IntSize.Zero) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    val typesets = remember(screen) { mutableStateMapOf<Int, Typeset>() }
    val cutout = remember(screen) { Geometry.cutout(context) }
    val fg = Color(foreground)

    // Every text at its own best size: the one on screen first, then the others for quick tapping
    LaunchedEffect(screen) {
        if (screen == IntSize.Zero || item.texts.isEmpty()) return@LaunchedEffect
        val box = Geometry.box(screen.width, screen.height, cutout)
        val first = index
        withContext(Dispatchers.Default) {
            val locale = Languages.locale(Languages.resolve(context, item, settings))
            for (i in listOf(first) + item.steps.indices.filter { it != first }) {
                val step = item.steps[i] as? Step.Text ?: continue
                val typeset = Typesetter.typeset(step.text, box, locale, settings.hyphenation, Geometry.MIN_SIZE_DP * density)
                withContext(Dispatchers.Main) { typesets[i] = typeset }
            }
        }
    }

    // At either end a tap flashes that edge instead of wrapping around
    val flash = remember { Animatable(0f) }
    var flashEnd by remember { mutableStateOf(false) }
    fun go(by: Int) {
        val to = index + by
        if (to in 0 until count) {
            index = to
        } else {
            flashEnd = by > 0
            scope.launch {
                flash.snapTo(0.35f)
                flash.animateTo(0f, tween(450))
            }
        }
    }

    val previous = stringResource(R.string.previous)
    val next = stringResource(R.string.next)
    val close = stringResource(R.string.close)
    val sketch = stringResource(R.string.sketch)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(background))
            .onSizeChanged { screen = it }
            .pointerInput(count) {
                if (count > 1) detectTapGestures { if (it.x < size.width / 2f) go(-1) else go(1) }
            }
            .semantics {
                contentDescription = when (val step = item.steps[index]) {
                    is Step.Text -> step.text.plain()
                    is Step.Sketch -> sketch
                }
                if (count > 1) customActions = listOf(
                    CustomAccessibilityAction(previous) { go(-1); true },
                    CustomAccessibilityAction(next) { go(1); true },
                )
            },
    ) {
        when (val step = item.steps[index]) {
            is Step.Text -> TypesetText(typesets[index], foreground, Modifier.fillMaxSize())
            is Step.Sketch -> SketchView(step, foreground, Modifier.fillMaxSize())
        }

        if (flash.value > 0f) {
            val glow = fg.copy(alpha = flash.value)
            Box(
                Modifier
                    .align(if (flashEnd) Alignment.CenterEnd else Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(32.dp)
                    .background(Brush.horizontalGradient(if (flashEnd) listOf(Color.Transparent, glow) else listOf(glow, Color.Transparent))),
            )
        }

        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)) {
            if (count > 1) {
                Position(index, count, fg, Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp))
            }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(48.dp)
                    .clickable(onClick = onClose)
                    .semantics { contentDescription = close },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Close, null, tint = fg.copy(alpha = 0.35f))
            }
        }
    }
}

/** Where in the sequence the screen is, faint enough not to compete with the text */
@Composable
private fun Position(index: Int, count: Int, color: Color, modifier: Modifier) {
    if (count > MAX_DOTS) {
        Text("${index + 1} / $count", modifier, color = color.copy(alpha = 0.45f), fontSize = 14.sp)
    } else {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in 0 until count) {
                Box(
                    Modifier
                        .size(8.dp)
                        .background(color.copy(alpha = if (i == index) 0.6f else 0.2f), CircleShape),
                )
            }
        }
    }
}
