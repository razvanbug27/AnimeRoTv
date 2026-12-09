package ro.animero.tv

import java.text.Normalizer
import java.util.Locale

private fun normalizeSearch(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

private fun searchDistance(a: String, b: String): Int {
    if (kotlin.math.abs(a.length - b.length) > 2 || a.length > 80 || b.length > 80) return 99
    val d = Array(a.length + 1) { IntArray(b.length + 1) }
    for (i in 0..a.length) d[i][0] = i
    for (j in 0..b.length) d[0][j] = j
    for (i in 1..a.length) for (j in 1..b.length) {
        d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1,
            d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1])
            d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
    }
    return d[a.length][b.length]
}

internal fun smartSearch(items: List<NativeTitle>, query: String): List<NativeTitle> {
    val q = normalizeSearch(query.take(160))
    if (q.isBlank()) return items
    val tokens = q.split(' ').take(12)
    fun score(text: String): Int {
        val t = normalizeSearch(text)
        if (t.isBlank()) return 0
        if (t == q) return 100
        if (t.startsWith(q)) return 90
        if (t.contains(q)) return 80
        val words = t.split(' ')
        var total = 0
        for (word in tokens) {
            val best = words.maxOfOrNull { candidate ->
                when {
                    candidate == word -> 8
                    candidate.startsWith(word) -> 6
                    word.length >= 4 && searchDistance(word, candidate) <= (if (word.length >= 7) 2 else 1) -> 3
                    else -> 0
                }
            } ?: 0
            if (best == 0) return 0
            total += best
        }
        return 20 + total / tokens.size
    }
    return items.map { item ->
        val titleScore = (listOf(item.title) + item.aliases).maxOfOrNull(::score) ?: 0
        item to maxOf(titleScore, if (score(item.genres) > 0) 10 else 0)
    }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
}
