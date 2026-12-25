package com.alderrhythm.app.i18n

import android.content.Context
import android.content.res.Resources
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

internal enum class LanguageChoice { PHONE, ENGLISH, HINGLISH }

/** The language the app is shown in: English, or Hinglish (Hindi in English letters, with the usual English gym words). Kept outside the workout data so the first frame and notifications already use it. */
internal object AppLanguage {
    private const val PREFERENCES = "language"
    private const val KEY = "choice"
    private const val DICTIONARY = "i18n/hinglish.tsv"

    var choice by mutableStateOf(LanguageChoice.PHONE)
        private set
    private var translator by mutableStateOf<Translator?>(null)
    private var loaded: Translator? = null

    val isHinglish: Boolean get() = translator != null

    /** For dates and month names, which stay in English letters like the rest of the app. */
    val locale: Locale
        get() = Locale.getDefault().takeIf { it.language != "hi" } ?: Locale.ENGLISH

    fun load(context: Context) {
        val saved = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getString(KEY, null)
        apply(context, LanguageChoice.entries.firstOrNull { it.name == saved } ?: LanguageChoice.PHONE)
    }

    fun choose(context: Context, language: LanguageChoice) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().putString(KEY, language.name).apply()
        apply(context, language)
    }

    private fun apply(context: Context, language: LanguageChoice) {
        choice = language
        val hinglish = when (language) {
            LanguageChoice.PHONE -> Resources.getSystem().configuration.locales[0].language == "hi"
            LanguageChoice.ENGLISH -> false
            LanguageChoice.HINGLISH -> true
        }
        translator = if (!hinglish) null else loaded ?: Translator.parse(
            context.assets.open(DICTIONARY).bufferedReader(Charsets.UTF_8).use { it.readText() },
        ).also { loaded = it }
    }

    fun translate(text: String): String = translator?.translate(text) ?: text
}

/** [text] in the language the app is shown in. */
internal fun tr(text: String): String = AppLanguage.translate(text)
