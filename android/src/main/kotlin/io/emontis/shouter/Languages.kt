package io.emontis.shouter

import android.content.Context
import android.content.res.Resources
import android.util.Log
import android.view.inputmethod.InputMethodManager
import android.view.textclassifier.TextClassificationManager
import android.view.textclassifier.TextLanguage
import java.util.Locale

/**
 * Which language a text is hyphenated in. AUTO tries, in this order:
 * 1. on-device language detection, when it is confident
 * 2. the keyboard's language when the text was last shown or saved
 * 3. the fallback of the settings, or the app's own language
 */
object Languages {
    /** Detection below this confidence is not trusted; short texts rarely reach it */
    private const val CONFIDENCE = 0.8f

    /** The concrete language for [item], GERMAN or ENGLISH. Detection is slow: call it off the main thread. */
    fun resolve(context: Context, item: Item, settings: Settings): Language {
        if (item.language != Language.AUTO) return item.language
        return detect(context, item.texts.joinToString("\n"))
            ?: of(item.keyboardLanguage)
            ?: fallback(context, settings)
    }

    fun fallback(context: Context, settings: Settings): Language =
        settings.fallbackLanguage
            ?: of(context.resources.configuration.locales[0].toLanguageTag())
            ?: Language.ENGLISH

    /** The keyboard's current language, captured when a text is shown or saved */
    fun keyboard(context: Context): String? =
        context.getSystemService(InputMethodManager::class.java)?.currentInputMethodSubtype?.languageTag?.ifEmpty { null }

    /**
     * The locale whose hyphenation patterns [language] uses: the phone's own variant when it lists one
     * (en-GB hyphenates differently from en-US, de-CH from de-DE), else de-DE and en-US.
     */
    fun locale(language: Language): Locale {
        val code = if (language == Language.GERMAN) "de" else "en"
        val system = Resources.getSystem().configuration.locales
        for (i in 0 until system.size()) {
            if (system[i].language == code && system[i].country.isNotEmpty()) return system[i]
        }
        return if (language == Language.GERMAN) Locale.GERMANY else Locale.US
    }

    private fun of(tag: String?): Language? = when (tag?.substringBefore('-')?.substringBefore('_')?.lowercase()) {
        "de" -> Language.GERMAN
        "en" -> Language.ENGLISH
        else -> null
    }

    private fun detect(context: Context, text: String): Language? {
        if (text.isBlank()) return null
        return try {
            val classifier = context.getSystemService(TextClassificationManager::class.java)?.textClassifier ?: return null
            val result = classifier.detectLanguage(TextLanguage.Request.Builder(text).build())
            var best: Language? = null
            var bestScore = CONFIDENCE
            for (i in 0 until result.localeHypothesisCount) {
                val locale = result.getLocale(i)
                val score = result.getConfidenceScore(locale)
                val language = of(locale.language)
                if (language != null && score >= bestScore) {
                    best = language
                    bestScore = score
                }
            }
            best
        } catch (e: Exception) {
            Log.w("Shouter", "Language detection failed", e)
            null
        }
    }
}
