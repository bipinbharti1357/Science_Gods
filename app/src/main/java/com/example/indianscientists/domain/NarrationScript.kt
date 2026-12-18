package com.example.indianscientists.domain

import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.Scientist

/** Builds the text that is read aloud when a scientist has no recorded audio. */
object NarrationScript {
    /** Android's limit for a single text-to-speech request. */
    const val MAX_LENGTH = 4000

    fun build(scientist: Scientist, language: AppLanguage): String {
        val stop = if (language == AppLanguage.HINDI) "।" else "."
        val parts = buildList {
            add(scientist.name[language])
            add(scientist.summary[language])
            add(scientist.biography[language])
            scientist.facts.forEach { add(it[language]) }
        }.map { it.trim().let { text -> if (text.last() in ".।!?") text else text + stop } }

        // Drop whole closing parts rather than cutting a sentence in half.
        var script = ""
        for (part in parts) {
            val longer = if (script.isEmpty()) part else "$script\n$part"
            if (longer.length > MAX_LENGTH) break
            script = longer
        }
        return script.ifEmpty { parts.first().take(MAX_LENGTH) }
    }
}
