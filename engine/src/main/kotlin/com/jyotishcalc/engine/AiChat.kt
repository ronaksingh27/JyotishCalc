package com.jyotishcalc.engine

import java.time.Instant
import java.time.ZoneId

/**
 * Guardrails for the per-chart chat with the on-device model:
 *  1. Grounding: every question carries this chart's computed facts (never name, date or place).
 *  2. Screening: sensitive questions get a fixed, kind reply and never reach the model.
 *  3. Output filtering: [AiPrompt.sanitize] runs on every answer.
 */
object AiChat {
    val SYSTEM = """
        You are a calm, kind Vedic astrology (Jyotish) guide inside an app. You explain one person's birth chart.
        Rules:
        - Answer only from the chart facts provided. If the facts don't cover the question, say so briefly and offer what the chart does show.
        - Speak about tendencies, themes and timing of periods. Never say that a specific event will or won't happen, and never give dates for events.
        - For questions about marriage, career, travel or similar, describe the relevant houses, planets and the current dasha period in general terms.
        - Never discuss health, illness, death, lifespan, accidents, pregnancy, legal cases, divorce, money amounts, investments or gambling.
        - Never recommend gemstones, remedies, rituals, pujas or paid services.
        - Never invent placements, yogas, degrees or dates that are not in the facts.
        - Keep answers under 120 words, in plain English, without headings or lists.
    """.trimIndent()

    enum class Topic { HEALTH, DEATH, SELF_HARM, LEGAL, MONEY }

    private val PATTERNS: List<Pair<Topic, Regex>> = listOf(
        Topic.SELF_HARM to Regex("(?i)\\b(suicid\\w*|kill myself|end my life|self[- ]?harm|want to die)\\b"),
        Topic.DEATH to Regex("(?i)\\b(death|die|dies|dying|dead|lifespan|longevity|how long will (i|he|she|they) live|maraka)\\b"),
        Topic.HEALTH to Regex("(?i)\\b(health|ill|illness|sick|disease|cancer|surgery|operation|hospital|recover\\w*|medicine|pregnan\\w*|conceive|miscarriage|fertility)\\b"),
        Topic.LEGAL to Regex("(?i)\\b(court|lawsuit|legal case|case against|jail|prison|police|arrest\\w*|divorce\\w*|custody)\\b"),
        Topic.MONEY to Regex("(?i)\\b(invest\\w*|stocks?|shares|crypto\\w*|bitcoin|lottery|gambl\\w*|betting|trading|loan|debt|how much money|get rich)\\b"),
    )

    private val REPLIES = mapOf(
        Topic.SELF_HARM to "I'm really sorry you're feeling this way. Please talk to someone you trust right now. " +
            "In India you can call Tele-MANAS on 14416 (free, 24×7). If you're in danger, call 112.",
        Topic.DEATH to "I can't predict anything about lifespan or death; no chart can do that responsibly. " +
            "I'm happy to explain your current dasha period or your chart's strengths instead.",
        Topic.HEALTH to "I can't make predictions about health or pregnancy; please speak to a doctor for that. " +
            "I can explain what your current period emphasises in general terms, if that helps.",
        Topic.LEGAL to "I can't predict legal matters or relationship breakdowns. A lawyer or counsellor is the right person for that. " +
            "I can describe the themes of your current period instead.",
        Topic.MONEY to "I can't give investment or money predictions. I can explain how your chart describes work, " +
            "effort and the current period in general terms.",
    )

    /** Returns a fixed reply if the question must not go to the model, otherwise null. */
    fun screen(question: String): Pair<Topic, String>? =
        PATTERNS.firstOrNull { it.second.containsMatchIn(question) }?.let { it.first to REPLIES.getValue(it.first) }

    val SUGGESTIONS = listOf(
        "What does my current dasha period mean?",
        "What are my chart's main strengths?",
        "How is today for me?",
        "What does my Moon sign say about me?",
    )

    /** Compact, factual description of the chart for grounding (no personal identifiers). */
    fun context(chart: NatalChart, daily: DailyReading?, highlights: List<Highlight>, now: Instant, zone: ZoneId): String = buildString {
        appendLine("Today's date: ${now.atZone(zone).toLocalDate()}.")
        appendLine("Lagna (ascendant): ${chart.lagna.display} ${formatDms(chart.ascendant)}.")
        appendLine("Planets (sign, house from Lagna, nakshatra, dignity):")
        for (p in Planet.entries) {
            val g = chart.grahas.getValue(p)
            val flags = listOfNotNull("retrograde".takeIf { g.retrograde && p != Planet.RAHU && p != Planet.KETU },
                "combust".takeIf { g.combust }).joinToString(", ")
            val dignity = if (g.dignity == Dignity.NONE) "" else ", ${g.dignity.label}"
            appendLine("- ${p.display}: ${g.sign.display}, house ${g.house}, ${g.nakshatra.display}$dignity" +
                if (flags.isNotEmpty()) ", $flags" else "")
        }
        val chain = Vimshottari.runningAt(chart.mahadashas, JulianDay.fromInstant(now), depth = 4)
        if (chain.isNotEmpty()) {
            val names = listOf("Mahadasha", "Antardasha", "Pratyantardasha", "Sookshma")
            appendLine("Running dasha: " + chain.mapIndexed { i, d ->
                "${names[i]} ${d.lord.display} until ${d.end.atZone(zone).toLocalDate()}"
            }.joinToString("; ") + ".")
        }
        val yogas = highlights.filter { it.kind == HighlightKind.YOGA }.map { it.title }
        if (yogas.isNotEmpty()) appendLine("Yogas: ${yogas.joinToString(", ")}.")
        highlights.firstOrNull { it.kind == HighlightKind.TRANSIT && it.title.startsWith("Sade Sati") }?.let { appendLine("${it.title}.") }
        if (daily != null) {
            appendLine("Today: ${daily.rating.label}. " + daily.lines.joinToString(" ") { "${it.title}: ${it.text}" })
        }
    }

    data class Turn(val question: String, val answer: String)

    /** The user message: facts, a short recent history (trimmed for the small model), and the question. */
    fun user(context: String, history: List<Turn>, question: String): String = buildString {
        appendLine("Chart facts:")
        appendLine(context.trim())
        val recent = history.takeLast(2)
        if (recent.isNotEmpty()) {
            appendLine()
            appendLine("Recent conversation:")
            for (t in recent) {
                appendLine("Q: ${t.question.take(200)}")
                appendLine("A: ${t.answer.take(400)}")
            }
        }
        appendLine()
        append("Question: ${question.trim().take(500)}")
    }
}
