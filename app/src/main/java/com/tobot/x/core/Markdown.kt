package com.tobot.x.core

enum class Mark { BOLD, ITALIC, CODE, CODE_BLOCK, HEADING }

data class Span(val start: Int, val end: Int, val mark: Mark)

data class Rendered(val text: String, val spans: List<Span>)

/** Küçük bir Markdown alt kümesi: **kalın**, *eğik*, `kod`, ``` blok, # başlık, - madde. Akış sırasında her parçada yeniden çağrılır. */
object Markdown {
    private val heading = Regex("^\\s{0,3}#{1,4}\\s+(.*)$")
    private val bullet = Regex("^(\\s*)[-*•]\\s+(.*)$")
    private val rule = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")

    fun render(source: String): Rendered {
        val out = StringBuilder()
        val spans = ArrayList<Span>()
        var inFence = false
        var emitted = false
        for (raw in source.split("\n")) {
            val line = raw.trimEnd('\r')
            if (line.trimStart().startsWith("```")) {
                inFence = !inFence
                continue
            }
            if (emitted) out.append('\n')
            emitted = true
            val start = out.length
            if (inFence) {
                out.append(line)
                if (out.length > start) spans.add(Span(start, out.length, Mark.CODE_BLOCK))
                continue
            }
            val h = heading.find(line)
            val b = bullet.find(line)
            when {
                h != null -> {
                    inline(h.groupValues[1], out, spans)
                    if (out.length > start) spans.add(Span(start, out.length, Mark.HEADING))
                }
                rule.matches(line) -> out.append("────────")
                b != null -> {
                    val indent = if (b.groupValues[1].length >= 2) "    " else ""
                    out.append(indent).append("• ")
                    inline(b.groupValues[2], out, spans)
                }
                else -> inline(line, out, spans)
            }
        }
        return Rendered(out.toString(), spans)
    }

    private fun inline(line: String, out: StringBuilder, spans: MutableList<Span>) {
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '`') {
                val end = line.indexOf('`', i + 1)
                if (end > i + 1) {
                    val start = out.length
                    out.append(line, i + 1, end)
                    spans.add(Span(start, out.length, Mark.CODE))
                    i = end + 1
                    continue
                }
            } else if (c == '*' && line.startsWith("**", i)) {
                val end = line.indexOf("**", i + 2)
                if (end > i + 2) {
                    val start = out.length
                    inline(line.substring(i + 2, end), out, spans)
                    spans.add(Span(start, out.length, Mark.BOLD))
                    i = end + 2
                    continue
                }
            } else if (c == '*' && i + 1 < line.length && line[i + 1] != ' ' && line[i + 1] != '*') {
                val end = line.indexOf('*', i + 1)
                if (end > i + 1 && line[end - 1] != ' ') {
                    val start = out.length
                    inline(line.substring(i + 1, end), out, spans)
                    spans.add(Span(start, out.length, Mark.ITALIC))
                    i = end + 1
                    continue
                }
            }
            out.append(c)
            i++
        }
    }
}
