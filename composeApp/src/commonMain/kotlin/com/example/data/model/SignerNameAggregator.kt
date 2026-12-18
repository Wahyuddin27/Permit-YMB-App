package com.example.data.model

import com.example.data.remote.ChartCategoryCount

data class AggregatedSignerCategory(
    val label: String,
    val count: Int,
    val percentage: Float,
    val mergedVariants: List<ChartCategoryCount>,
)

object SignerNameAggregator {
    const val UNKNOWN_LABEL = "Unknown"

    private val unknownTokens = setOf(
        "",
        "-",
        "--",
        ".",
        "unknown",
        "anonim",
        "anonymous",
        "n/a",
        "na",
        "null",
        "undefined",
        "kosong",
        "tidak ada",
    )

    private data class SignerVariant(
        val originalLabel: String,
        val count: Int,
        val compactKey: String,
        val phoneticKey: String,
        val sortedTokenKey: String,
        val tokenCount: Int,
        val firstTokenChar: Char?,
    )

    private class MutableCluster(
        val anchor: SignerVariant,
    ) {
        val variants: MutableList<ChartCategoryCount> = mutableListOf(
            ChartCategoryCount(label = anchor.originalLabel, count = anchor.count)
        )
        var totalCount: Int = anchor.count
        var bestDisplayLabel: String = anchor.originalLabel
        var bestScore: Int = scoreDisplayLabel(anchor.originalLabel, anchor.count)

        fun add(variant: SignerVariant) {
            variants.add(ChartCategoryCount(label = variant.originalLabel, count = variant.count))
            totalCount += variant.count
            val candidateScore = scoreDisplayLabel(variant.originalLabel, variant.count)
            if (candidateScore > bestScore) {
                bestScore = candidateScore
                bestDisplayLabel = variant.originalLabel
            }
        }
    }

    fun isUnknownName(rawName: String?): Boolean {
        val trimmed = rawName.orEmpty().trim()
        val normalized = trimmed.lowercase().replace(Regex("\\s+"), " ")
        return normalized in unknownTokens
    }

    fun aggregate(
        counts: List<ChartCategoryCount>,
        totalResponses: Int = counts.sumOf { it.count.coerceAtLeast(0) },
    ): List<AggregatedSignerCategory> {
        var unknownCount = 0
        val exactTrimmedCounts = linkedMapOf<String, Int>()

        counts.forEach { entry ->
            val safeCount = entry.count.coerceAtLeast(0)
            if (safeCount == 0) return@forEach
            val cleaned = entry.label.trim().replace(Regex("\\s+"), " ")
            if (isUnknownName(cleaned)) {
                unknownCount += safeCount
            } else {
                exactTrimmedCounts[cleaned] = (exactTrimmedCounts[cleaned] ?: 0) + safeCount
            }
        }

        val sortedVariants = exactTrimmedCounts.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenByDescending { it.key.length }
                    .thenBy { it.key.lowercase() }
            )
            .map { (label, count) -> buildVariant(label, count) }

        val clusters = mutableListOf<MutableCluster>()
        sortedVariants.forEach { variant ->
            val matchedCluster = clusters.firstOrNull { cluster ->
                areVariantsLikelySame(cluster.anchor, variant)
            }
            if (matchedCluster != null) {
                matchedCluster.add(variant)
            } else {
                clusters.add(MutableCluster(variant))
            }
        }

        val effectiveTotal = maxOf(
            totalResponses,
            clusters.sumOf { it.totalCount } + unknownCount,
        ).coerceAtLeast(1)

        val result = clusters.map { cluster ->
            val sortedVariantList = cluster.variants.sortedByDescending { it.count }
            AggregatedSignerCategory(
                label = cluster.bestDisplayLabel,
                count = cluster.totalCount,
                percentage = (cluster.totalCount.toFloat() / effectiveTotal.toFloat()) * 100f,
                mergedVariants = sortedVariantList,
            )
        }.toMutableList()

        if (unknownCount > 0) {
            result.add(
                AggregatedSignerCategory(
                    label = UNKNOWN_LABEL,
                    count = unknownCount,
                    percentage = (unknownCount.toFloat() / effectiveTotal.toFloat()) * 100f,
                    mergedVariants = listOf(ChartCategoryCount(UNKNOWN_LABEL, unknownCount)),
                )
            )
        } else if (result.isEmpty() && totalResponses > 0) {
            result.add(
                AggregatedSignerCategory(
                    label = UNKNOWN_LABEL,
                    count = totalResponses,
                    percentage = 100f,
                    mergedVariants = listOf(ChartCategoryCount(UNKNOWN_LABEL, totalResponses)),
                )
            )
        }

        return result.sortedWith(
            compareByDescending<AggregatedSignerCategory> { it.count }
                .thenBy { it.label == UNKNOWN_LABEL }
                .thenBy { it.label.lowercase() }
        )
    }

    internal fun areNamesLikelySame(first: String, second: String): Boolean {
        if (isUnknownName(first) && isUnknownName(second)) return true
        if (isUnknownName(first) || isUnknownName(second)) return false
        return areVariantsLikelySame(buildVariant(first, 1), buildVariant(second, 1))
    }

    private fun buildVariant(label: String, count: Int): SignerVariant {
        val cleaned = cleanPunctuation(label)
        val tokens = cleaned.split(' ').filter { it.isNotBlank() }
        val compact = tokens.joinToString("")
        val phonetic = toPhoneticKey(compact)
        val sortedTokenKey = if (tokens.size >= 2) {
            tokens.map { toPhoneticKey(it) }.sorted().joinToString("")
        } else {
            ""
        }
        return SignerVariant(
            originalLabel = label,
            count = count,
            compactKey = compact,
            phoneticKey = phonetic,
            sortedTokenKey = sortedTokenKey,
            tokenCount = tokens.size,
            firstTokenChar = tokens.firstOrNull()?.firstOrNull(),
        )
    }

    private fun areVariantsLikelySame(a: SignerVariant, b: SignerVariant): Boolean {
        if (a.compactKey.isEmpty() || b.compactKey.isEmpty()) return false
        if (a.compactKey == b.compactKey) return true
        if (a.phoneticKey == b.phoneticKey) return true
        if (a.tokenCount >= 2 && b.tokenCount >= 2 &&
            a.sortedTokenKey.isNotEmpty() && a.sortedTokenKey == b.sortedTokenKey
        ) {
            return true
        }

        val minLen = minOf(a.phoneticKey.length, b.phoneticKey.length)
        if (minLen < 9) return false
        val digitsA = a.compactKey.filter { it.isDigit() }
        val digitsB = b.compactKey.filter { it.isDigit() }
        if (digitsA != digitsB) return false
        if (a.firstTokenChar != null && b.firstTokenChar != null && a.firstTokenChar != b.firstTokenChar) {
            return false
        }

        val maxDist = if (minLen >= 13) 2 else 1
        if (kotlin.math.abs(a.phoneticKey.length - b.phoneticKey.length) > maxDist) {
            return false
        }

        return levenshtein(a.phoneticKey, b.phoneticKey) <= maxDist
    }

    private fun cleanPunctuation(input: String): String {
        val sb = StringBuilder(input.length)
        input.trim().lowercase().forEach { ch ->
            when {
                ch.isLetterOrDigit() -> sb.append(ch)
                ch.isWhitespace() || ch in charArrayOf('.', ',', '_', '-', '/', '\'', '"', '(', ')', '[', ']') ->
                    sb.append(' ')
            }
        }
        return sb.toString().trim().replace(Regex("\\s+"), " ")
    }

    private fun toPhoneticKey(compact: String): String {
        if (compact.isEmpty()) return ""
        val normalized = compact
            .replace("oe", "u")
            .replace("dj", "j")
            .replace("tj", "c")
            .replace("chm", "hm")
            .replace("kh", "h")
            .replace(Regex("ch$"), "h")
        val squeezed = StringBuilder(normalized.length)
        var prev: Char? = null
        normalized.forEach { ch ->
            if (ch != prev) {
                squeezed.append(ch)
                prev = ch
            }
        }
        return squeezed.toString()
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in a.indices) {
            curr[0] = i + 1
            for (j in b.indices) {
                val cost = if (a[i] == b[j]) 0 else 1
                curr[j + 1] = minOf(
                    curr[j] + 1,
                    prev[j + 1] + 1,
                    prev[j] + cost,
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }

    private fun scoreDisplayLabel(label: String, count: Int): Int {
        val hasSpaces = if (label.contains(' ')) 100 else 0
        val hasUpper = label.any { it.isUpperCase() }
        val hasLower = label.any { it.isLowerCase() }
        val isMixedCase = if (hasUpper && hasLower) 50 else 0
        return count * 1_000 + hasSpaces + isMixedCase
    }
}
