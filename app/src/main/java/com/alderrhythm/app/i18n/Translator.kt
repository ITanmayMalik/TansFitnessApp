package com.alderrhythm.app.i18n

import java.util.concurrent.ConcurrentHashMap

/**
 * Turns the app's English sentences into another language when they are shown, so saved data, search keys and the plan
 * engine keep one stable language. Text without an entry stays in English, which is how exercise and workout names
 * and short labels are meant to appear.
 *
 * Each line of the dictionary is `English<tab>translation`. `{}` stands for a changing part. The translation repeats
 * it as `{}` in the same order, or as `{1}`, `{2}` to reorder.
 */
internal class Translator(private val entries: Map<String, String>) {
    private class Template(val pattern: Regex, val output: String, val literalLetters: Int)

    private val templates = entries.filterKeys { "{}" in it }.map { (key, value) ->
        val parts = key.split("{}")
        Template(
            Regex(parts.joinToString("(.+?)") { Regex.escape(it) }, RegexOption.DOT_MATCHES_ALL),
            value,
            parts.sumOf { part -> part.count(Char::isLetter) },
        )
    }.sortedByDescending(Template::literalLetters)
    private val cache = ConcurrentHashMap<String, String>()

    fun translate(text: String): String {
        if (text.none(Char::isLetter)) return text
        cache[text]?.let { return it }
        val result = find(text)
        if (cache.size >= CACHE_LIMIT) cache.clear()
        cache[text] = result
        return result
    }

    private fun find(text: String): String {
        entries[text]?.let { return it }
        if (SEPARATOR in text) return text.split(SEPARATOR).joinToString(SEPARATOR, transform = ::translate)
        mark.matchEntire(text)?.let { match -> return match.groupValues[1] + translate(match.groupValues[2]) }
        for (template in templates) {
            val values = template.pattern.matchEntire(text)?.groupValues?.drop(1) ?: continue
            var next = 0
            return placeholder.replace(template.output) { found ->
                translate(values[found.groupValues[1].toIntOrNull()?.minus(1) ?: next++])
            }
        }
        return text
    }

    companion object {
        private const val SEPARATOR = " · "
        private const val CACHE_LIMIT = 4_000
        private val placeholder = Regex("""\{(\d?)\}""")
        private val mark = Regex("""(• |\d+\. )(.+)""", RegexOption.DOT_MATCHES_ALL)

        fun parse(dictionary: String): Translator = Translator(
            dictionary.lineSequence().filter(String::isNotBlank).associate { line ->
                val (english, translated) = line.split('\t')
                english.replace("\\n", "\n") to translated.replace("\\n", "\n")
            },
        )
    }
}
