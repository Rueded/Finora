package com.example.aiexpensetracker.utils

import com.example.aiexpensetracker.network.NoteItemsResult
import com.example.aiexpensetracker.network.ReceiptItem

/**
 * Offline fallback for turning a free-text note into breakdown items
 * ("coffee 2x 9", "鸡饭 x2 13.50", "RM5 teh ais", "3 杯 奶茶 @ 4.5").
 *
 * No giant regex: the segment is scanned for numbers, each number is classified as quantity or price by
 * its neighbours (a multiplier sign or a unit word), dates / times / order numbers are ignored, and what
 * is left becomes the item name. The AI parser is the primary path; this only runs when AI is unavailable.
 */
object NoteItemParser {

    private val UNIT_WORDS = listOf("份", "杯", "个", "碗", "瓶", "包", "条", "片", "支", "盒", "pcs", "pc", "cups", "cup")
    private val CURRENCY_PREFIX = listOf("myr", "rm", "$", "¥")
    private val CURRENCY_SUFFIX = listOf("块钱", "元", "块", "myr", "rm")
    private val EACH_WORDS = listOf("@", "each", "/each", "每个", "每份", "每杯", "一个", "一份", "一杯", "/个", "/份", "/杯")

    private class Num(val start: Int, val end: Int, val value: Double)

    fun parse(note: String): NoteItemsResult? {
        val items = ArrayList<ReceiptItem>()
        val leftover = ArrayList<String>()
        splitSegments(note).forEach { seg ->
            val item = parseSegment(seg)
            if (item != null) items.add(item) else if (seg.isNotBlank()) leftover.add(seg.trim())
        }
        return if (items.isEmpty()) null else NoteItemsResult(items, leftover.joinToString(" "))
    }

    private fun splitSegments(note: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        note.forEach { c ->
            if (c == '\n' || c == ',' || c == '，' || c == ';' || c == '；' || c == '、') {
                out.add(cur.toString()); cur.setLength(0)
            } else cur.append(c)
        }
        out.add(cur.toString())
        return out.filter { it.isNotBlank() }
    }

    private fun toAscii(s: String): String = buildString {
        s.forEach { c ->
            append(
                when (c) {
                    in '０'..'９' -> '0' + (c - '０')
                    '．' -> '.'
                    '＠' -> '@'
                    '＊' -> '*'
                    '：' -> ':'
                    else -> c
                }
            )
        }
    }

    private fun isMult(str: String): Boolean {
        if (str.isEmpty()) return false
        val c = str[0]
        if (c == '×' || c == '*') return true
        if (c == 'x' || c == 'X') return str.length == 1 || !str[1].isLetter()
        return false
    }

    private fun endsWithMult(str: String): Boolean {
        if (str.isEmpty()) return false
        val c = str.last()
        if (c == '×' || c == '*') return true
        if (c == 'x' || c == 'X') return str.length == 1 || !str[str.length - 2].isLetter()
        return false
    }

    private fun findNumbers(s: String): List<Num> {
        val out = ArrayList<Num>()
        var i = 0
        while (i < s.length) {
            if (s[i].isDigit()) {
                var j = i
                var dot = false
                while (j < s.length && (s[j].isDigit() || (s[j] == '.' && !dot && j + 1 < s.length && s[j + 1].isDigit()))) {
                    if (s[j] == '.') dot = true
                    j++
                }
                val before = s.getOrNull(i - 1)
                val after = s.getOrNull(j)
                // dates, times, order numbers, version-like numbers are not amounts
                val ignored = before == '/' || before == ':' || before == '#' || after == '/' || after == ':' ||
                    (before == '-' && s.getOrNull(i - 2)?.isDigit() == true) ||
                    (after == '-' && s.getOrNull(j + 1)?.isDigit() == true)
                if (!ignored) s.substring(i, j).toDoubleOrNull()?.let { out.add(Num(i, j, it)) }
                i = j
            } else i++
        }
        return out
    }

    private fun parseSegment(raw: String): ReceiptItem? {
        val s = toAscii(raw.trim())
        if (s.isBlank()) return null
        val lower = s.lowercase()
        val nums = findNumbers(s)
        if (nums.isEmpty()) return null

        val removed = ArrayList<IntRange>()
        var qty = 1
        var qtyIdx = -1

        // 1) number followed by a multiplier sign or a unit word: "3x coffee", "3 杯 奶茶"
        for ((i, n) in nums.withIndex()) {
            if (n.value % 1.0 != 0.0 || n.value < 1 || n.value > 99) continue
            var p = n.end
            while (p < s.length && s[p] == ' ') p++
            val rest = s.substring(p)
            val restLower = lower.substring(p)
            val unit = UNIT_WORDS.firstOrNull { restLower.startsWith(it) && (it.length == 1 || restLower.length == it.length || !restLower[it.length].isLetter()) }
            if (isMult(rest)) {
                qty = n.value.toInt(); qtyIdx = i
                removed.add(n.start until (p + 1))
                break
            } else if (unit != null && nums.size > 1) {
                qty = n.value.toInt(); qtyIdx = i
                removed.add(n.start until (p + unit.length))
                break
            }
        }
        // 2) number preceded by a multiplier sign: "coffee x3"
        if (qtyIdx == -1) {
            for (i in nums.indices.reversed()) {
                val n = nums[i]
                if (n.value % 1.0 != 0.0 || n.value < 1 || n.value > 99) continue
                var p = n.start
                while (p > 0 && s[p - 1] == ' ') p--
                if (nums.size > 1 && endsWithMult(s.substring(0, p))) {
                    qty = n.value.toInt(); qtyIdx = i
                    removed.add((p - 1) until n.end)
                    break
                }
            }
        }

        // 3) a bare whole number at the very start with another number after it: "2 teh tarik 5"
        if (qtyIdx == -1 && nums.size > 1) {
            val first = nums[0]
            if (s.substring(0, first.start).isBlank() && first.value % 1.0 == 0.0 && first.value in 1.0..99.0) {
                qty = first.value.toInt(); qtyIdx = 0
                removed.add(first.start until first.end)
            }
        }

        val priceIdx = nums.indices.filter { it != qtyIdx }.lastOrNull() ?: return null
        val priceNum = nums[priceIdx]
        var price = priceNum.value
        if (price <= 0.0 || price > 1_000_000.0) return null

        // "@ 4.5" / "each" / "teh 2.50 x2": the price is per unit. "3x coffee 9": the price is the line total.
        val perUnit = EACH_WORDS.any { lower.contains(it) } || (qtyIdx != -1 && priceIdx < qtyIdx)
        if (perUnit && qty > 1) price *= qty
        price = Math.round(price * 100.0) / 100.0

        // price range incl. currency written around it
        var ps = priceNum.start
        var pe = priceNum.end
        while (ps > 0 && s[ps - 1] == ' ') ps--
        CURRENCY_PREFIX.firstOrNull { lower.substring(0, ps).endsWith(it) }?.let { ps -= it.length } ?: run { ps = priceNum.start }
        var q = pe
        while (q < s.length && s[q] == ' ') q++
        CURRENCY_SUFFIX.firstOrNull { lower.substring(q).startsWith(it) }?.let { pe = q + it.length }
        removed.add(ps until pe)

        val chars = StringBuilder(s)
        removed.forEach { r -> for (k in r) if (k in chars.indices) chars.setCharAt(k, ' ') }
        val name = chars.toString()
            .replace("=", " ").replace(":", " ").replace("@", " ")
            .split(' ', '\t')
            .map { it.trim('-', '.', '/') }
            .filter { it.isNotEmpty() && !it.equals("each", true) && !it.equals("x", true) && it != "×" && it != "*" }
            .joinToString(" ")
            .trim()

        if (name.isEmpty() || name.none { it.isLetter() }) return null
        return ReceiptItem(name = name, price = price, qty = qty, category = "")
    }
}
