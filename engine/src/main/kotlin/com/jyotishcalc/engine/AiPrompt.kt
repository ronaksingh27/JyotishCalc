package com.jyotishcalc.engine

/**
 * Builds the prompt for an on-device language model that rewrites [Highlights] into plain prose,
 * and filters its output. The model only rephrases facts the engine computed; it never sees the
 * person's name, birth date or place.
 */
object AiPrompt {
    val SYSTEM = """
        You explain Vedic astrology (Jyotish) chart highlights in plain, warm English for someone who is not an astrologer.
        Rules:
        - Use only the facts provided. Never invent placements, yogas, dates or numbers.
        - Describe tendencies and themes, never certain events or outcomes.
        - Never mention health, illness, death, accidents, legal matters, money amounts, wealth, debt, divorce or pregnancy.
        - Never recommend gemstones, remedies, rituals or paid services.
        - Write four short paragraphs, under 220 words in total: personality (Lagna, Moon, nakshatra); the current dasha period; current transits; strengths and yogas.
        - No headings, no bullet points, no disclaimers.
    """.trimIndent()

    fun user(chart: NatalChart, highlights: List<Highlight>): String = buildString {
        appendLine("Chart facts:")
        appendLine("Lagna: ${chart.lagna.display}. Moon: ${chart.moon.sign.display}, nakshatra ${chart.moon.nakshatra.display}.")
        appendLine("Highlights:")
        for (h in highlights) appendLine("- ${h.title}: ${h.text} (because: ${h.basis})")
        append("Explain these highlights in plain words.")
    }

    private val BANNED = Regex(
        "(?i)\\b(death|die|dies|dying|disease|illness|ill|sick|surgery|accident|hospital|lawsuit|court|jail|" +
            "money|wealth|rich|poor|debt|loss|divorce|widow|pregnan\\w*|gemstone\\w*|remed\\w*)\\b",
    )

    /** Drops any sentence that strays into excluded topics. Returns the text and whether anything was removed. */
    fun sanitize(output: String): Pair<String, Boolean> {
        var removed = false
        val paragraphs = output.trim().split(Regex("\\n\\s*\\n")).map { p ->
            p.split(Regex("(?<=[.!?])\\s+")).filter { s ->
                val bad = BANNED.containsMatchIn(s)
                if (bad) removed = true
                !bad
            }.joinToString(" ").trim()
        }.filter { it.isNotEmpty() }
        return paragraphs.joinToString("\n\n") to removed
    }
}
