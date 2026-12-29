package io.github.rya112.jeeves.core

import java.time.YearMonth

/** From which share of the limit on, in percent, it is close. */
private const val NEAR_PERCENT = 80

/** The most to spend a month in a category, from a month on until there is a later one for it. */
data class Limit(
    val category: String,
    /** `null` from the month in which the limit was removed. */
    val cents: Long?,
    val from: YearMonth,
) {
    init {
        require(cents == null || cents in 1..MAX_CENTS) { "limit out of range" }
    }
}

/** The limit that is valid in that month; `null` if there is none. */
fun Finances.limitOf(
    category: String,
    month: YearMonth,
): Long? = limits.filter { it.category == category && it.from <= month }.maxByOrNull { it.from }?.cents

/** Sets the limit from that month on, or removes it with `null`. The months before stay as they were. */
fun Finances.withLimit(
    category: String,
    cents: Long?,
    month: YearMonth,
): Finances {
    val others = copy(limits = limits.filterNot { it.category == category && it.from == month })
    if (others.limitOf(category, month) == cents) return others
    return others.copy(limits = others.limits + Limit(category, cents, month))
}

/** "Até R$ 800,00 por mês em Mercado." */
fun limitSentence(
    cents: Long,
    category: String,
): List<SentencePart> =
    listOf(SentencePart("Até "), SentencePart(formatCents(cents), chosen = true), SentencePart(" por mês em $category."))

enum class LimitState {
    WITHIN,
    NEAR,
    REACHED,
    OVER,
}

/** How much of a category's limit was used in a month. */
data class LimitUse(
    val label: String,
    val limit: Long,
    val used: Long,
) {
    val state: LimitState
        get() =
            when {
                used > limit -> LimitState.OVER
                used == limit -> LimitState.REACHED
                used * 100 >= limit * NEAR_PERCENT -> LimitState.NEAR
                else -> LimitState.WITHIN
            }

    /** "Perto do limite: resta R$ 20,00"; without the amount when they are hidden. */
    fun text(hidden: Boolean): String {
        val left = formatCents(limit - used)
        return when (state) {
            LimitState.WITHIN -> if (hidden) "Dentro do limite" else "Resta $left"
            LimitState.NEAR -> if (hidden) "Perto do limite" else "Perto do limite: resta $left"
            LimitState.REACHED -> "Chegou ao limite"
            LimitState.OVER -> if (hidden) "Passou do limite" else "Passou ${formatCents(used - limit)} do limite"
        }
    }
}

/** The limits valid in that month, the most used first. */
fun limitsOfMonth(
    finances: Finances,
    month: YearMonth,
): List<LimitUse> {
    val entries = entriesOfMonth(finances.entries, month).entries
    return finances.limits
        .map { it.category }
        .distinct()
        .mapNotNull { category ->
            finances.limitOf(category, month)?.let { limit ->
                LimitUse(labelOf(category, EntryKind.EXPENSE), limit, entries.filter { it.category == category }.spent())
            }
        }.sortedByDescending { it.used.toDouble() / it.limit }
}
