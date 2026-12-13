package com.visionnative.glasses.ui

import android.content.Context
import android.graphics.*
import android.text.Layout
import android.text.SpannableString
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.LeadingMarginSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.view.View
import com.visionnative.glasses.ai.CsContract
import com.visionnative.glasses.ai.CsContract.Block
import com.visionnative.glasses.ai.CsContract.End
import com.visionnative.glasses.ai.CsContract.Kind
import com.visionnative.glasses.ai.CsContract.Node
import com.visionnative.glasses.ai.CsContract.Shape
import kotlin.math.max
import kotlin.math.min

/**
 * Draws one computer-science block at the full content width of the 480 px display. Everything is laid out
 * vertically (never wider than the screen): tables wrap inside cells or become cards, flowcharts run top to
 * bottom with loop/skip lines on side rails, DFDs and ERDs are drawn as one connection per row with the
 * proper symbols, so every element and every arrow can be read and copied.
 */
class CsBlockView(context: Context, private val block: Block, private val scale: Float, private val ink: Int) : View(context) {
    private val d = resources.displayMetrics.density
    private val sd = resources.displayMetrics.scaledDensity
    private fun dp(v: Float) = v * d
    private fun sp(v: Float) = v * sd * scale

    private val sans = Typeface.create("sans-serif", Typeface.NORMAL)
    private val sansBold = Typeface.create("sans-serif", Typeface.BOLD)
    private val mono = Typeface.MONOSPACE
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; style = Paint.Style.STROKE; strokeWidth = dp(1.6f); strokeJoin = Paint.Join.ROUND }
    private val thin = Paint(stroke).apply { strokeWidth = dp(1f) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; style = Paint.Style.FILL }
    private val black = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.FILL }

    private var builtWidth = -1
    private var builtHeight = 0
    private var ops: List<(Canvas) -> Unit> = emptyList()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        if (w != builtWidth && w > 0) build(w)
        setMeasuredDimension(w, builtHeight)
    }
    override fun onDraw(canvas: Canvas) {
        if (width != builtWidth && width > 0) build(width)
        ops.forEach { it(canvas) }
    }

    // ---------- text helpers ----------
    private fun paint(size: Float, bold: Boolean = false, monospace: Boolean = false, color: Int = ink) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(size); this.color = color; typeface = if (monospace) mono else if (bold) sansBold else sans
    }
    private fun lay(text: CharSequence, p: TextPaint, width: Int, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL, spacing: Float = 1.05f): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, p, max(1, width)).setAlignment(align).setLineSpacing(dp(1f), spacing).setIncludePad(false).build()
    private fun MutableList<(Canvas) -> Unit>.text(l: StaticLayout, x: Float, y: Float) = add { c -> c.save(); c.translate(x, y); l.draw(c); c.restore() }

    private fun build(w: Int) {
        builtWidth = w
        val list = mutableListOf<(Canvas) -> Unit>()
        builtHeight = try {
            when (block.kind) {
                Kind.TABLE -> table(list, w)
                Kind.SQL, Kind.PSEUDOCODE -> code(list, w)
                Kind.FLOWCHART -> flowchart(list, w)
                Kind.DFD -> dfd(list, w)
                Kind.ERD -> erd(list, w)
                Kind.FORM -> form(list, w)
                Kind.TEXT -> { val l = lay(block.text, paint(16f), w - dp(8f).toInt(), spacing = 1.15f); list.text(l, dp(4f), 0f); l.height }
            }.toInt() + dp(4f).toInt()
        } catch (e: Exception) {
            // A drawing defect must never hide a paid answer: the same block as plain text.
            com.visionnative.glasses.util.Diagnostics.failure("CS_BLOCK_DRAW_FAILED", block.kind.name, e)
            list.clear()
            val plain = CsContract.readable(CsContract.Document(listOf(CsContract.Question("", "", listOf(block), "")), emptyList())).removePrefix("Q. ").trim()
            val l = lay(plain, paint(14f, monospace = true), w - dp(8f).toInt()); list.text(l, dp(4f), 0f); l.height + dp(4f).toInt()
        }
        ops = list
    }

    // ---------- table ----------
    private fun table(o: MutableList<(Canvas) -> Unit>, w: Int): Float {
        val cols = max(block.columns.size, block.rows.maxOfOrNull { it.size } ?: 0)
        if (cols == 0) return 0f
        // Four or more columns use a slightly smaller font so a real grid still fits the 480 px width.
        val size = if (cols >= 4) 12f else 13f
        val head = paint(size, bold = true, color = Color.BLACK)
        val cell = paint(size)
        val pad = dp(if (cols >= 4) 3f else 4f)
        val minCol = dp(52f)
        if (cols * minCol > w) return cards(o, w)
        // A column is never narrower than its longest word (no "norm/al" breaks); spare width goes to the
        // columns whose text is longest. If even the words do not fit, rows become cards.
        val texts = (0 until cols).map { c -> listOfNotNull(block.columns.getOrNull(c)) + block.rows.mapNotNull { it.getOrNull(c) } }
        val need = texts.map { t -> (t.flatMap { it.split(' ', '\n') }.maxOfOrNull { max(head.measureText(it), cell.measureText(it)) } ?: 0f) + 2 * pad + dp(2f) }
        val want = texts.mapIndexed { c, t -> max(need[c], min((t.maxOfOrNull { cell.measureText(it) } ?: 0f) + 2 * pad, w * 0.6f)) }
        if (need.sum() > w) return cards(o, w)
        val spare = w - need.sum()
        val extra = want.mapIndexed { c, x -> x - need[c] }
        val widths = if (extra.sum() <= 0f) need.map { it + spare / cols } else need.mapIndexed { c, n -> n + spare * extra[c] / extra.sum() }
        val xs = widths.runningFold(0f) { a, b -> a + b }
        var y = 0f
        val all = (if (block.columns.isNotEmpty()) listOf(block.columns) else emptyList()) + block.rows
        all.forEachIndexed { r, row ->
            val isHead = r == 0 && block.columns.isNotEmpty()
            val layouts = (0 until cols).map { c -> lay(row.getOrNull(c) ?: "", if (isHead) head else cell, (widths[c] - 2 * pad).toInt()) }
            val h = (layouts.maxOf { it.height } + 2 * pad)
            val top = y
            if (isHead) o.add { c -> c.drawRect(0f, top, w.toFloat(), top + h, fill) }
            layouts.forEachIndexed { c, l -> o.text(l, xs[c] + pad, top + pad) }
            o.add { c -> c.drawLine(0f, top + h, w.toFloat(), top + h, thin); (1 until cols).forEach { i -> c.drawLine(xs[i], top, xs[i], top + h, thin) } }
            y += h
        }
        val bottom = y
        o.add { c -> c.drawRect(stroke.strokeWidth / 2, stroke.strokeWidth / 2, w - stroke.strokeWidth / 2, bottom, stroke) }
        return y + dp(2f)
    }
    /** Too many columns for the width: one card per row, "Column: value" lines. */
    private fun cards(o: MutableList<(Canvas) -> Unit>, w: Int): Float {
        var y = 0f
        val pad = dp(6f)
        block.rows.forEachIndexed { r, row ->
            val text = SpannableString(row.mapIndexed { c, v -> "${block.columns.getOrNull(c) ?: "#${c + 1}"}: $v" }.joinToString("\n"))
            var at = 0
            row.forEachIndexed { c, v -> val name = block.columns.getOrNull(c) ?: "#${c + 1}"; text.setSpan(StyleSpan(Typeface.BOLD), at, at + name.length + 1, 0); at += name.length + 2 + v.length + 1 }
            val l = lay(text, paint(13f), (w - 2 * pad).toInt())
            val top = y
            o.text(l, pad, top + pad)
            val h = l.height + 2 * pad
            o.add { c -> c.drawRoundRect(1f, top + 1, w - 1f, top + h, dp(4f), dp(4f), thin) }
            y += h + dp(6f)
        }
        return y
    }

    // ---------- SQL / pseudocode ----------
    private fun code(o: MutableList<(Canvas) -> Unit>, w: Int): Float {
        val p = paint(14f, monospace = true)
        val charW = p.measureText("M")
        val text = SpannableString(block.text)
        var start = 0
        block.text.split('\n').forEach { line ->
            val lead = line.takeWhile { it == ' ' }.length
            // Wrapped continuation lines are indented under the statement, so a long WHERE stays readable.
            text.setSpan(LeadingMarginSpan.Standard(0, ((lead + 2) * charW).toInt()), start, min(text.length, start + line.length + 1), android.text.Spanned.SPAN_PARAGRAPH)
            start += line.length + 1
        }
        if (block.kind == Kind.SQL) CsContract.keywordRanges(block.text).forEach { r -> text.setSpan(StyleSpan(Typeface.BOLD), r.first, r.last + 1, 0) }
        val bar = dp(4f); val pad = dp(8f)
        val l = lay(text, p, (w - bar - 2 * pad).toInt(), spacing = 1.1f)
        o.text(l, bar + pad, pad)
        val h = l.height + 2 * pad
        o.add { c -> c.drawRect(0f, 0f, bar, h, fill); c.drawRect(bar, stroke.strokeWidth / 2, w - stroke.strokeWidth / 2, h, thin) }
        return h + dp(2f)
    }

    // ---------- shapes ----------
    private fun shapePath(shape: Shape, r: RectF): Path = Path().apply {
        when (shape) {
            Shape.START_END -> addRoundRect(r, r.height() / 2, r.height() / 2, Path.Direction.CW)
            Shape.DECISION -> { moveTo(r.centerX(), r.top); lineTo(r.right, r.centerY()); lineTo(r.centerX(), r.bottom); lineTo(r.left, r.centerY()); close() }
            Shape.INPUT_OUTPUT -> { val k = min(dp(14f), r.width() / 6); moveTo(r.left + k, r.top); lineTo(r.right, r.top); lineTo(r.right - k, r.bottom); lineTo(r.left, r.bottom); close() }
            Shape.CONNECTOR -> addOval(r, Path.Direction.CW)
            Shape.DFD_PROCESS, Shape.ENTITY -> addRoundRect(r, dp(8f), dp(8f), Path.Direction.CW)
            else -> addRect(r, Path.Direction.CW)
        }
    }

    // ---------- flowchart ----------
    private data class Lane(val from: Int, val to: Int, val label: String, val right: Boolean, var index: Int = 0)

    private fun flowchart(o: MutableList<(Canvas) -> Unit>, w: Int): Float {
        val nodes = block.nodes
        val pos = nodes.withIndex().associate { it.value.id to it.index }
        val sequential = mutableMapOf<Int, String>()
        val lanes = mutableListOf<Lane>()
        block.edges.forEach { e ->
            val a = pos[e.from] ?: return@forEach; val b = pos[e.to] ?: return@forEach
            if (b == a + 1 && a !in sequential) sequential[a] = e.label else lanes += Lane(a, b, e.label, right = b <= a)
        }
        // Each side gets non-overlapping rails; more than 3 on a side fall back to a "→ step n" note.
        val maxRails = 3
        listOf(true, false).forEach { side ->
            val used = mutableListOf<MutableList<IntRange>>()
            lanes.filter { it.right == side }.sortedBy { min(it.from, it.to) }.forEach { lane ->
                val span = min(lane.from, lane.to)..max(lane.from, lane.to)
                val slot = used.indexOfFirst { rail -> rail.none { it.first <= span.last && span.first <= it.last } }
                if (slot >= 0) { used[slot] += span; lane.index = slot } else { used += mutableListOf(span); lane.index = used.lastIndex }
            }
        }
        val railGap = dp(11f)
        val leftRails = lanes.filter { !it.right && it.index < maxRails }.maxOfOrNull { it.index + 1 } ?: 0
        val rightRails = lanes.filter { it.right && it.index < maxRails }.maxOfOrNull { it.index + 1 } ?: 0
        val marginL = dp(4f) + leftRails * railGap
        val marginR = dp(4f) + rightRails * railGap
        val area = w - marginL - marginR
        val cx = marginL + area / 2
        val label = paint(14f)
        val small = paint(11f, bold = true)
        val gap = dp(30f)
        val rects = mutableListOf<RectF>()
        var y = dp(2f)
        val notes = mutableMapOf<Int, MutableList<String>>()
        lanes.filter { it.index >= maxRails }.forEach { notes.getOrPut(it.from) { mutableListOf() } += "${it.label.ifBlank { "" }} → ${it.to + 1}".trim() }
        // A decision whose branch leaves sideways keeps room beside its point for the "Yes"/"No" label.
        val sideLabel = lanes.filter { it.index < maxRails && it.label.isNotBlank() }.groupBy { it.from }.mapValues { (_, l) -> l.maxOf { small.measureText(it.label) } }
        nodes.forEachIndexed { i, n ->
            val diamond = n.shape == Shape.DECISION
            val room = sideLabel[i]?.let { area - 2 * (it + dp(8f)) } ?: Float.MAX_VALUE
            val boxW = if (n.shape == Shape.CONNECTOR) dp(34f) else min(area * (if (diamond) 0.96f else 0.84f), max(room, area * 0.6f))
            val textW = (if (diamond) boxW * 0.58f else boxW - dp(20f)).toInt()
            val l = lay(n.label, label, max(textW, dp(20f).toInt()), Layout.Alignment.ALIGN_CENTER)
            val h = if (diamond) max(l.height * 2f + dp(10f), dp(54f)) else if (n.shape == Shape.CONNECTOR) dp(34f) else max(l.height + dp(16f), dp(36f))
            val r = RectF(cx - boxW / 2, y, cx + boxW / 2, y + h)
            rects += r
            val path = shapePath(n.shape, r)
            o.add { c -> c.drawPath(path, black); c.drawPath(path, stroke) }
            if (n.shape == Shape.SUBROUTINE) o.add { c -> c.drawLine(r.left + dp(7f), r.top, r.left + dp(7f), r.bottom, stroke); c.drawLine(r.right - dp(7f), r.top, r.right - dp(7f), r.bottom, stroke) }
            o.text(l, cx - l.width / 2f, r.centerY() - l.height / 2f)
            // Step number for "→ n" references and for copying.
            val num = lay("${i + 1}", small, dp(24f).toInt())
            val numW = small.measureText("${i + 1}")
            val outside = r.left - numW - dp(4f) >= marginL - dp(2f)
            if (diamond || !outside) o.text(num, r.left + (if (diamond) boxW * 0.1f else dp(4f)), r.centerY() - num.height / 2f)
            else o.text(num, r.left - numW - dp(4f), r.top)
            y += h
            notes[i]?.let { list ->
                val nl = lay(list.joinToString("   "), small, (area * 0.45f).toInt())
                o.text(nl, r.right - nl.width, y + dp(2f))
            }
            if (i < nodes.lastIndex) y += gap
        }
        // Straight arrows to the next step.
        sequential.forEach { (i, text) ->
            val a = rects[i]; val b = rects.getOrNull(i + 1) ?: return@forEach
            o.add { c -> c.drawLine(cx, a.bottom, cx, b.top - dp(1f), stroke); arrowHead(c, cx, b.top, 0f, 1f) }
            if (text.isNotBlank()) { val tl = lay(text, small, dp(60f).toInt()); o.text(tl, cx + dp(5f), a.bottom + dp(3f)) }
        }
        // Rails: decisions leave from the side, loops go up the right, skips go down the left.
        lanes.filter { it.index < maxRails }.forEach { lane ->
            val a = rects[lane.from]; val b = rects[lane.to]
            val railX = if (lane.right) w - dp(4f) - lane.index * railGap else dp(4f) + lane.index * railGap
            val exitX = if (lane.right) sideX(nodes[lane.from].shape, a, true) else sideX(nodes[lane.from].shape, a, false)
            val exitY = a.centerY()
            val inX = sideX(nodes[lane.to].shape, b, lane.right)
            val inY = b.centerY() - (if (lane.right) dp(0f) else dp(0f))
            o.add { c ->
                val p = Path().apply { moveTo(exitX, exitY); lineTo(railX, exitY); lineTo(railX, inY); lineTo(inX, inY) }
                c.drawPath(p, stroke); arrowHead(c, inX, inY, if (lane.right) -1f else 1f, 0f)
            }
            if (lane.label.isNotBlank()) {
                val tl = lay(lane.label, small, dp(48f).toInt())
                val tw = min(small.measureText(lane.label), tl.width.toFloat())
                val x = if (lane.right) min(exitX + dp(3f), railX - tw - dp(2f)) else max(exitX - tw - dp(3f), railX + dp(2f))
                o.text(tl, x, exitY - tl.height - dp(1f))
            }
        }
        return y + dp(4f)
    }
    private fun sideX(shape: Shape, r: RectF, right: Boolean): Float {
        val inset = if (shape == Shape.INPUT_OUTPUT) min(dp(14f), r.width() / 6) / 2 else 0f
        return if (right) r.right - inset else r.left + inset
    }
    private fun arrowHead(c: Canvas, x: Float, y: Float, dx: Float, dy: Float) {
        val s = dp(7f)
        val p = Path().apply {
            moveTo(x, y)
            lineTo(x - dx * s - dy * s * 0.55f, y - dy * s - dx * s * 0.55f)
            lineTo(x - dx * s + dy * s * 0.55f, y - dy * s + dx * s * 0.55f)
            close()
        }
        c.drawPath(p, fill)
    }

    // ---------- DFD ----------
    /** DFD symbol (Gane–Sarson): entity = box with shadow edge, process = rounded box with number band, store = open box with D-number. */
    private fun dfdNode(o: MutableList<(Canvas) -> Unit>, n: Node, x: Float, y: Float, bw: Float): Float {
        val p = paint(12.5f, bold = n.shape == Shape.EXTERNAL_ENTITY)
        val tag = paint(11f, bold = true)
        return when (n.shape) {
            Shape.DFD_PROCESS -> {
                val band = dp(16f)
                val l = lay(n.label, p, (bw - dp(10f)).toInt(), Layout.Alignment.ALIGN_CENTER)
                val h = max(band + l.height + dp(10f), dp(44f))
                val r = RectF(x, y, x + bw, y + h)
                val t = lay(n.id, tag, (bw - dp(8f)).toInt(), Layout.Alignment.ALIGN_CENTER)
                o.add { c -> c.drawRoundRect(r, dp(9f), dp(9f), black); c.drawRoundRect(r, dp(9f), dp(9f), stroke); c.drawLine(x, y + band, x + bw, y + band, thin) }
                o.text(t, x + dp(4f), y + (band - t.height) / 2); o.text(l, x + dp(5f), y + band + (h - band - l.height) / 2); h
            }
            Shape.DATA_STORE -> {
                val idW = max(tag.measureText(n.id) + dp(10f), dp(26f))
                val l = lay(n.label, p, (bw - idW - dp(8f)).toInt())
                val h = max(l.height + dp(12f), dp(30f))
                val t = lay(n.id, tag, idW.toInt(), Layout.Alignment.ALIGN_CENTER)
                o.add { c ->
                    c.drawRect(x, y, x + bw, y + h, black)
                    c.drawLine(x, y, x + bw, y, stroke); c.drawLine(x, y + h, x + bw, y + h, stroke)
                    c.drawLine(x, y, x, y + h, stroke); c.drawLine(x + idW, y, x + idW, y + h, thin)
                }
                o.text(t, x, y + (h - t.height) / 2); o.text(l, x + idW + dp(5f), y + (h - l.height) / 2); h
            }
            else -> {
                val l = lay(n.label, p, (bw - dp(12f)).toInt(), Layout.Alignment.ALIGN_CENTER)
                val h = max(l.height + dp(14f), dp(34f))
                val sh = dp(4f)
                o.add { c ->
                    c.drawRect(x + sh, y + sh, x + bw, y + h, fill)
                    c.drawRect(x, y, x + bw - sh, y + h - sh, black)
                    c.drawRect(x, y, x + bw - sh, y + h - sh, stroke)
                }
                o.text(l, x + dp(5f) - sh / 2, y + (h - sh - l.height) / 2); h
            }
        }
    }
    private fun dfd(o: MutableList<(Canvas) -> Unit>, w: Int): Float {
        val byId = block.nodes.associateBy { it.id }
        var y = dp(2f)
        // Legend: every element once, with its symbol, in reading order: entities, processes, stores.
        val order = listOf(Shape.EXTERNAL_ENTITY, Shape.DFD_PROCESS, Shape.DATA_STORE)
        val legend = block.nodes.sortedBy { order.indexOf(it.shape).let { i -> if (i < 0) 9 else i } }
        val colW = (w - dp(8f)) / 2
        legend.chunked(2).forEach { pair ->
            val heights = pair.mapIndexed { i, n -> dfdNode(o, n, i * (colW + dp(8f)), y, colW) }
            y += heights.max() + dp(6f)
        }
        val line = y + dp(2f)
        o.add { c -> c.drawLine(0f, line, w.toFloat(), line, thin) }
        val head = lay("DATA FLOWS", paint(11f, bold = true), w)
        o.text(head, 0f, line + dp(4f)); y = line + dp(4f) + head.height + dp(6f)
        // One flow per row: source symbol → (data) → destination symbol.
        val side = w * 0.36f
        val mid = w - 2 * side
        val lp = paint(11.5f)
        block.edges.forEach { e ->
            val a = byId[e.from] ?: return@forEach; val b = byId[e.to] ?: return@forEach
            val top = y
            val scratch = mutableListOf<(Canvas) -> Unit>()
            val ha = dfdNode(scratch, a, 0f, 0f, side)
            val hb = dfdNode(scratch, b, 0f, 0f, side)
            val l = lay(e.label, lp, (mid - dp(6f)).toInt(), Layout.Alignment.ALIGN_CENTER)
            // The arrow runs through the middle of the row; the label sits on it, so the row grows for long labels.
            val hs = max(ha, hb)
            val extraTop = max(0f, l.height + dp(6f) - hs / 2)
            val h = hs + extraTop
            val ay = top + extraTop + hs / 2
            dfdNode(o, a, 0f, ay - ha / 2, side)
            dfdNode(o, b, side + mid, ay - hb / 2, side)
            o.text(l, side + dp(3f), ay - l.height - dp(4f))
            o.add { c -> c.drawLine(side + dp(2f), ay, side + mid - dp(3f), ay, stroke); arrowHead(c, side + mid - dp(1f), ay, 1f, 0f) }
            y += h + dp(10f)
        }
        return y
    }

    // ---------- ERD ----------
    private fun entityBox(o: MutableList<(Canvas) -> Unit>, n: Node, x: Float, y: Float, bw: Float): Float {
        val head = lay(n.label, paint(13.5f, bold = true, color = Color.BLACK), (bw - dp(8f)).toInt(), Layout.Alignment.ALIGN_CENTER)
        val hh = head.height + dp(8f)
        val text = SpannableString(n.attributes.joinToString("\n"))
        var at = 0
        n.attributes.forEach { a ->
            val words = a.split(' ')
            val keys = words.takeWhile { it == "PK" || it == "FK" }
            if (keys.isNotEmpty()) {
                val k = keys.joinToString(" ").length
                text.setSpan(StyleSpan(Typeface.BOLD), at, at + k, 0)
                // Primary-key attribute name underlined, as on paper.
                if ("PK" in keys) { val nameEnd = a.indexOf(':').let { if (it < 0) a.length else it }; if (nameEnd > k + 1) text.setSpan(UnderlineSpan(), at + k + 1, at + nameEnd, 0) }
            }
            at += a.length + 1
        }
        val body = lay(text, paint(12.5f), (bw - dp(12f)).toInt())
        val h = hh + (if (n.attributes.isEmpty()) 0f else body.height + dp(10f))
        o.add { c ->
            c.drawRect(x, y, x + bw, y + h, black); c.drawRect(x, y, x + bw, y + hh, fill); c.drawRect(x, y, x + bw, y + h, stroke)
        }
        o.text(head, x + dp(4f), y + dp(4f))
        if (n.attributes.isNotEmpty()) o.text(body, x + dp(6f), y + hh + dp(5f))
        return h
    }
    /** Crow's-foot end drawn at (x, y); dir = +1 when the entity is to the right of the point, -1 to the left. */
    private fun crow(c: Canvas, end: End, x: Float, y: Float, dir: Float) {
        val s = dp(9f)
        fun bar(at: Float) = c.drawLine(x - dir * at, y - s * 0.7f, x - dir * at, y + s * 0.7f, stroke)
        fun foot() { c.drawLine(x - dir * s, y, x, y - s * 0.8f, stroke); c.drawLine(x - dir * s, y, x, y + s * 0.8f, stroke) }
        fun ring(at: Float) { c.drawCircle(x - dir * at, y, s * 0.42f, black); c.drawCircle(x - dir * at, y, s * 0.42f, stroke) }
        when (end) {
            End.ONE -> bar(s * 0.6f)
            End.ONE_AND_ONLY_ONE -> { bar(s * 0.6f); bar(s * 1.1f) }
            End.ZERO_OR_ONE -> { bar(s * 0.6f); ring(s * 1.5f) }
            End.MANY -> foot()
            End.ONE_OR_MANY -> { foot(); bar(s * 1.3f) }
            End.ZERO_OR_MANY -> { foot(); ring(s * 1.6f) }
            End.NONE -> Unit
        }
    }
    private fun erd(o: MutableList<(Canvas) -> Unit>, w: Int): Float {
        var y = dp(2f)
        val gap = dp(8f)
        val colW = (w - gap) / 2
        // Entities two per row with all attributes; a single entity uses the full width.
        block.nodes.chunked(2).forEach { pair ->
            val bw = if (pair.size == 1 && block.nodes.size == 1) w.toFloat() else colW
            val hs = pair.mapIndexed { i, n -> entityBox(o, n, i * (colW + gap), y, bw) }
            y += hs.max() + gap
        }
        if (block.edges.isEmpty()) return y
        val line = y
        o.add { c -> c.drawLine(0f, line, w.toFloat(), line, thin) }
        val head = lay("RELATIONSHIPS", paint(11f, bold = true), w)
        o.text(head, 0f, line + dp(4f)); y = line + dp(4f) + head.height + dp(6f)
        val byId = block.nodes.associateBy { it.id }
        val side = w * 0.3f
        val mid = w - 2 * side
        val namePaint = paint(12.5f, bold = true)
        val lp = paint(11.5f)
        block.edges.forEach { e ->
            val a = byId[e.from] ?: return@forEach; val b = byId[e.to] ?: return@forEach
            val la = lay(a.label, namePaint, (side - dp(8f)).toInt(), Layout.Alignment.ALIGN_CENTER)
            val lb = lay(b.label, namePaint, (side - dp(8f)).toInt(), Layout.Alignment.ALIGN_CENTER)
            val lbl = lay(e.label, lp, (mid - dp(30f)).toInt(), Layout.Alignment.ALIGN_CENTER)
            val ratio = lay(CsContract.ratio(e), paint(11f, bold = true), (mid - dp(30f)).toInt(), Layout.Alignment.ALIGN_CENTER)
            val boxH = max(max(la.height, lb.height) + dp(12f), dp(30f))
            val h = max(boxH, lbl.height + ratio.height + dp(14f))
            val top = y
            val cy = top + h / 2
            val ra = RectF(0f, cy - boxH / 2, side, cy + boxH / 2)
            val rb = RectF(side + mid, cy - boxH / 2, w.toFloat(), cy + boxH / 2)
            o.add { c ->
                c.drawRect(ra, stroke); c.drawRect(rb, stroke)
                c.drawLine(ra.right, cy, rb.left, cy, stroke)
                crow(c, e.fromEnd, ra.right, cy, -1f)
                crow(c, e.toEnd, rb.left, cy, 1f)
            }
            o.text(la, dp(4f), cy - la.height / 2f); o.text(lb, side + mid + dp(4f), cy - lb.height / 2f)
            o.text(lbl, side + dp(15f), cy - lbl.height - dp(3f))
            o.text(ratio, side + dp(15f), cy + dp(3f))
            y += h + dp(10f)
        }
        return y
    }

    // ---------- form prototype ----------
    /** An input/output form drawn as a screen: title bar, captions above input boxes, real controls, a button row. */
    private fun form(o: MutableList<(Canvas) -> Unit>, w: Int): Float {
        val pad = dp(8f)
        val inner = w - 2 * pad
        val caption = paint(12.5f, bold = true)
        val value = paint(13f)
        val hint = paint(11.5f)
        val title = lay(block.title.ifBlank { "FORM" }, paint(14f, bold = true, color = Color.BLACK), (w - 2 * pad).toInt(), Layout.Alignment.ALIGN_CENTER)
        val barH = title.height + dp(10f)
        o.add { c -> c.drawRect(0f, 0f, w.toFloat(), barH, fill) }
        o.text(title, pad, dp(5f))
        var y = barH + dp(8f)
        fun box(top: Float, h: Float, x: Float = pad, right: Float = pad + inner) = RectF(x, top, right, top + h)
        var i = 0
        val nodes = block.nodes
        while (i < nodes.size) {
            val n = nodes[i]
            when (n.shape) {
                Shape.BUTTON -> {
                    // Consecutive buttons share one row, equal widths.
                    val row = nodes.drop(i).takeWhile { it.shape == Shape.BUTTON }.take(3)
                    val gap = dp(6f)
                    val bw = (inner - gap * (row.size - 1)) / row.size
                    val ls = row.map { lay(it.label, paint(13f, bold = true), (bw - dp(8f)).toInt(), Layout.Alignment.ALIGN_CENTER) }
                    val h = max(ls.maxOf { it.height } + dp(14f), dp(32f))
                    val top = y + dp(4f)
                    row.forEachIndexed { k, _ ->
                        val r = RectF(pad + k * (bw + gap), top, pad + k * (bw + gap) + bw, top + h)
                        o.add { c -> c.drawRoundRect(r, dp(6f), dp(6f), stroke) }
                        o.text(ls[k], r.left + dp(4f), r.centerY() - ls[k].height / 2f)
                    }
                    y = top + h + dp(10f); i += row.size; continue
                }
                Shape.CHECKBOX -> {
                    val s = dp(16f)
                    val l = lay(n.label, value, (inner - s - dp(8f)).toInt())
                    val top = y; val h = max(s, l.height.toFloat())
                    val r = RectF(pad, top + (h - s) / 2, pad + s, top + (h - s) / 2 + s)
                    val checked = n.attributes.any { it.equals("checked", true) || it == "*" || it.equals("yes", true) || it.equals("true", true) }
                    o.add { c -> c.drawRect(r, stroke); if (checked) { c.drawLine(r.left + s * .2f, r.centerY(), r.left + s * .42f, r.bottom - s * .2f, stroke); c.drawLine(r.left + s * .42f, r.bottom - s * .2f, r.right - s * .15f, r.top + s * .2f, stroke) } }
                    o.text(l, pad + s + dp(8f), top + (h - l.height) / 2)
                    y = top + h + dp(10f)
                }
                Shape.RADIO -> {
                    val cl = lay(n.label, caption, inner.toInt()); o.text(cl, pad, y); y += cl.height + dp(4f)
                    val s = dp(14f)
                    n.attributes.ifEmpty { listOf("") }.forEach { raw ->
                        val on = raw.startsWith("*")
                        val l = lay(raw.removePrefix("*").trim(), value, (inner - s - dp(16f)).toInt())
                        val top = y; val h = max(s, l.height.toFloat())
                        val cx = pad + dp(4f) + s / 2; val cy = top + h / 2
                        o.add { c -> c.drawCircle(cx, cy, s / 2, stroke); if (on) c.drawCircle(cx, cy, s / 4, fill) }
                        o.text(l, pad + dp(4f) + s + dp(8f), top + (h - l.height) / 2)
                        y = top + h + dp(5f)
                    }
                    y += dp(5f)
                }
                Shape.DISPLAY -> {
                    // Read-only output: caption and value, no input box (dashed underline).
                    val cl = lay(n.label, caption, inner.toInt()); o.text(cl, pad, y); y += cl.height + dp(2f)
                    val vl = lay(n.attributes.joinToString("\n").ifBlank { "—" }, paint(14f, bold = true), (inner - dp(8f)).toInt())
                    o.text(vl, pad + dp(4f), y); y += vl.height + dp(3f)
                    val line = y
                    o.add { c -> var x = pad; while (x < pad + inner) { c.drawLine(x, line, min(x + dp(4f), pad + inner), line, thin); x += dp(7f) } }
                    y += dp(10f)
                }
                else -> {
                    // text_box / text_area / dropdown: caption above a full-width box.
                    val cl = lay(n.label, caption, inner.toInt()); o.text(cl, pad, y); y += cl.height + dp(3f)
                    val drop = n.shape == Shape.DROPDOWN
                    val arrowW = if (drop) dp(24f) else 0f
                    val shown = if (drop) n.attributes.firstOrNull()?.removePrefix("*")?.trim() ?: "" else n.attributes.joinToString("\n")
                    val vl = lay(shown, if (drop) value else hint, (inner - arrowW - dp(12f)).toInt())
                    val minH = if (n.shape == Shape.TEXT_AREA) dp(64f) else dp(30f)
                    val r = box(y, max(vl.height + dp(12f), minH))
                    o.add { c -> c.drawRect(r, stroke) }
                    o.text(vl, r.left + dp(6f), if (n.shape == Shape.TEXT_AREA) r.top + dp(6f) else r.centerY() - vl.height / 2f)
                    if (drop) {
                        val ax = r.right - arrowW
                        o.add { c ->
                            c.drawLine(ax, r.top, ax, r.bottom, thin)
                            val t = Path().apply { moveTo(ax + arrowW * .28f, r.centerY() - dp(3f)); lineTo(ax + arrowW * .72f, r.centerY() - dp(3f)); lineTo(ax + arrowW / 2, r.centerY() + dp(4f)); close() }
                            c.drawPath(t, fill)
                        }
                    }
                    y = r.bottom + dp(4f)
                    if (drop && n.attributes.size > 1) {
                        val ol = lay("options: " + n.attributes.joinToString(" · ") { it.removePrefix("*").trim() }, hint, inner.toInt())
                        o.text(ol, pad, y); y += ol.height + dp(2f)
                    }
                    y += dp(8f)
                }
            }
            i++
        }
        val bottom = y
        o.add { c -> c.drawRoundRect(stroke.strokeWidth / 2, stroke.strokeWidth / 2, w - stroke.strokeWidth / 2, bottom, dp(4f), dp(4f), stroke) }
        return bottom + dp(2f)
    }
}
