package dev.akshobhya.screenlog.data

import java.text.Normalizer

private val articles = Regex("^(the|a|an) ")
private val marks = Regex("\\p{M}+")
private val junk = Regex("[^\\p{L}\\p{N}]+")

internal fun plain(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(marks, "").replace(junk, " ").trim().replace(articles, "")

/** Edits needed to turn [a] into [b]; swapped neighbours count as one. Gives up once past [max]. */
private fun edits(a: String, b: String, max: Int): Int {
    if (kotlin.math.abs(a.length - b.length) > max) return max + 1
    var before = IntArray(0)
    var last = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val row = IntArray(b.length + 1); row[0] = i
        var best = i
        for (j in 1..b.length) {
            val same = if (a[i - 1] == b[j - 1]) 0 else 1
            var v = minOf(row[j - 1] + 1, last[j] + 1, last[j - 1] + same)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = minOf(v, before[j - 2] + 1)
            row[j] = v; best = minOf(best, v)
        }
        if (best > max) return max + 1
        before = last; last = row
    }
    return last[b.length]
}

/** The title closest to what was typed, or null when nothing is close. Earlier titles win a tie. */
fun closestTitle(typed: String, titles: List<String>): String? {
    val q = plain(typed)
    if (q.isEmpty()) return null
    val max = when { q.length < 3 -> 0; q.length <= 4 -> 1; q.length <= 8 -> 2; else -> 3 }
    var best = max + 1
    var found: String? = null
    for (t in titles) {
        val d = edits(q, plain(t), max)
        if (d < best) { best = d; found = t; if (d == 0) break }
    }
    return found
}
