package com.visionnative.glasses.math

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.util.Base64
import android.view.View
import android.widget.*
import com.visionnative.glasses.geometry.DrawStep
import com.visionnative.glasses.geometry.DrawSteps
import com.visionnative.glasses.geometry.GeometryDiagramView
import com.visionnative.glasses.geometry.GeometryScene
import com.visionnative.glasses.input.InputAction
import java.io.ByteArrayOutputStream

/** Ordered content of the chat-style result: diagram → how to draw → solution → answer → problem. */
object MathFeed {
    data class Labels(val draw: String, val solution: String, val answer: String, val problem: String, val note: String, val given: String, val find: String, val end: String)
    fun labels(language: String) = if (language.lowercase().startsWith("ru") || language.lowercase().startsWith("kk"))
        Labels("КАК ПОСТРОИТЬ", "РЕШЕНИЕ", "ОТВЕТ", "УСЛОВИЕ", "ПРИМЕЧАНИЕ", "Дано:", "Найти:", "▼ конец — свайп вперёд: меню действий")
    else Labels("HOW TO DRAW", "SOLUTION", "ANSWER", "PROBLEM", "NOTE", "Given:", "Find:", "▼ end — swipe forward: actions")

    fun blocks(q: MathQuestion, index: Int, total: Int, diagramPng: String?, drawSteps: List<DrawStep>, note: String, usage: String): List<Map<String, String>> {
        val l = labels(q.language); val out = mutableListOf<Map<String, String>>()
        fun add(vararg pairs: Pair<String, String>) { out += mapOf(*pairs) }
        add("t" to "title", "text" to listOf("Q${q.number}", if (total > 1) "${index + 1}/$total" else "", q.topic).filter { it.isNotBlank() }.joinToString(" · "))
        if (diagramPng != null) add("t" to "img", "src" to diagramPng)
        if (note.isNotBlank()) { add("t" to "h", "text" to l.note); add("t" to "p", "text" to note.trim()) }
        if (drawSteps.isNotEmpty()) { add("t" to "h", "text" to l.draw); drawSteps.forEachIndexed { i, s -> add("t" to "li", "n" to "${i + 1}", "text" to sup(s.text), "plain" to s.text) } }
        // Given / Find come before the solution, one quantity per line, as in a written solution.
        if (q.givens.isNotEmpty()) {
            add("t" to "h", "text" to l.given.trimEnd(':').uppercase())
            q.givens.forEach { add("t" to "given", "text" to sup(it), "plain" to it) }
            if (q.find.isNotBlank()) add("t" to "given", "text" to sup("${l.find} ${q.find}"), "plain" to "${l.find} ${q.find}")
        } else if (q.find.isNotBlank()) {
            // Nothing given (e.g. "find the derivative"): a FIND header alone, not an empty GIVEN section.
            add("t" to "h", "text" to l.find.trimEnd(':').uppercase())
            add("t" to "given", "text" to sup(q.find), "plain" to q.find)
        }
        if (q.steps.isNotEmpty()) {
            add("t" to "h", "text" to l.solution)
            q.steps.forEach { s ->
                add("t" to "li", "n" to "${s.id}", "text" to sup(s.explanation), "plain" to s.explanation)
                if (s.latex.isNotBlank()) add("t" to "eq", "latex" to s.latex.takeIf(TexSafety::supported)?.let(::forScreen).orEmpty(), "fallback" to TexSafety.readable(s.latex))
            }
        }
        add("t" to "h", "text" to l.answer)
        add("t" to "answer", "latex" to q.finalLatex.takeIf(TexSafety::supported)?.let(::forScreen).orEmpty(), "fallback" to q.finalText, "text" to sup(q.finalText))
        (q.checks + q.warnings).filter { it.isNotBlank() }.forEach { add("t" to "small", "text" to it) }
        add("t" to "h", "text" to l.problem)
        add("t" to "p", "text" to sup(q.statement), "plain" to q.statement)
        if (usage.isNotBlank()) add("t" to "small", "text" to usage)
        return out
    }

    private val superscripts = mapOf('⁰' to '0', '¹' to '1', '²' to '2', '³' to '3', '⁴' to '4', '⁵' to '5', '⁶' to '6', '⁷' to '7', '⁸' to '8', '⁹' to '9', '⁻' to '-', '⁺' to '+', 'ⁿ' to 'n', 'ⁱ' to 'i', 'ˣ' to 'x', 'ʸ' to 'y', 'ᵏ' to 'k', 'ᵐ' to 'm')
    private val superscriptRun = Regex("((?:[0-9]+(?:[.,][0-9]+)? ?[·×] ?)?[0-9]+(?:[.,][0-9]+)?|(?<![A-Za-zА-Яа-яЁёӘәҒғҚқҢңӨөҰұҮүҺһІі])[A-Za-z])?([⁰¹²³⁴⁵⁶⁷⁸⁹⁻⁺ⁿⁱˣʸᵏᵐ]+)")
    /**
     * Unicode powers such as 10⁻⁴ or m² become inline KaTeX ($10^{-4}$): the glasses' font has no superscript minus,
     * which turned 5.0·10⁻⁴ into "5.0·10 ⁴". Text that already contains $ is left unchanged.
     */
    fun sup(text: String): String = if ('$' in text || superscriptRun.find(text) == null) text else
        superscriptRun.replace(text) { m -> "$" + m.groupValues[1].replace(" ", "").replace(",", "{,}").replace("·", "\\cdot ").replace("×", "\\times ") + "^{" + m.groupValues[2].map { superscripts[it] }.joinToString("") + "}$" }

    private val scientific = Regex("""-?\d+(?:(?:\.|\{,\})\d+)?\s*\\(?:cdot|times)\s*10\^\{-?\d+\}(?:\\,\s*\\text\{[^{}]{1,24}\})?""")
    /**
     * Groups 7.9\cdot10^{3}\,\text{m/s} in braces: KaTeX never breaks inside a group, so a long line wraps at
     * "=" or "≈" instead of between the mantissa and the power of ten.
     */
    fun keepNumbers(latex: String): String = scientific.replace(latex) { "{" + it.value + "}" }

    /**
     * Formulas are typeset inline (so long lines can wrap), where KaTeX shrinks fractions and puts limit
     * subscripts to the side. For reading on glasses: fractions full size (\dfrac) except inside powers or
     * indices, "x→0" under lim, and scientific numbers kept unbroken.
     */
    fun forScreen(latex: String): String {
        val out = StringBuilder()
        val scripts = ArrayDeque<Boolean>()
        var i = 0
        while (i < latex.length) {
            val c = latex[i]
            when {
                c == '\\' && latex.startsWith("\\frac", i) && !latex.startsWith("\\fract", i) -> {
                    // Full size only when both parts are short: a long numerator at full size runs off the 480 px screen.
                    val a = group(latex, i + 5); val b = a?.let { group(latex, it.last + 1) }
                    val short = a != null && b != null && visible(latex.substring(a)) <= 12 && visible(latex.substring(b)) <= 12
                    out.append(if (short && scripts.none { it }) "\\dfrac" else "\\frac"); i += 5; continue
                }
                c == '\\' && latex.startsWith("\\lim_", i) -> { out.append("\\lim\\limits_"); i += 5; continue }
                c == '\\' && i + 1 < latex.length -> { out.append(c).append(latex[i + 1]); i += 2; continue }
                c == '{' -> scripts.addLast(i > 0 && (latex[i - 1] == '^' || latex[i - 1] == '_'))
                c == '}' -> scripts.removeLastOrNull()
            }
            out.append(c); i++
        }
        // "+ C" of an antiderivative stays together instead of leaving C alone on the next line.
        return keepNumbers(out.toString()).replace(Regex("([+\\-])\\s*C\\b")) { "\\nobreak " + it.groupValues[1] + "\\nobreak C" }
    }
    /** Index range of the argument starting at [from]: a {…} group, a \command or one character. */
    private fun group(t: String, from: Int): IntRange? {
        var i = from
        while (i < t.length && t[i] == ' ') i++
        if (i >= t.length) return null
        if (t[i] == '{') { var depth = 0; for (j in i until t.length) { if (t[j] == '{') depth++ else if (t[j] == '}') { depth--; if (depth == 0) return i..j } }; return null }
        if (t[i] == '\\') { var j = i + 1; while (j < t.length && t[j].isLetter()) j++; return i until maxOf(j, i + 2) }
        return i..i
    }
    /** Rough count of characters a formula shows: commands count as one symbol, braces and script marks as none. */
    private fun visible(t: String) = t.replace(Regex("\\\\(sin|cos|tg|ctg|ln|lg|log|exp|arcsin|arccos|arctg)")) { it.value.drop(1) }
        .replace(Regex("\\\\[A-Za-z]+|\\\\."), "x").replace(Regex("[{}^_ ]"), "").length

    /** Native fallback text when the WebView is unavailable. */
    fun plain(blocks: List<Map<String, String>>) = blocks.filter { it["t"] != "img" }.joinToString("\n") { b ->
        when (b["t"]) { "h" -> "\n== ${b["text"]} =="; "li" -> "${b["n"]}. ${b["plain"] ?: b["text"]}"; "eq" -> "    ${b["fallback"]}"; "answer" -> b["fallback"].orEmpty(); "given" -> "  ${b["plain"] ?: b["text"]}"; else -> b["plain"] ?: b["text"].orEmpty() }
    }.trim()
}

/**
 * Chat-style result: one vertical feed (diagram, drawing steps, solution, answer). Swipe forward/back scrolls a
 * page; past the end the action menu takes over; back from its first item returns to the feed. Tap while reading
 * opens the menu at once. DRAW STEP-BY-STEP keeps the progressive construction as a sub-mode.
 */
class MathResultPanel(context:Context,private val document:MathDocument,private val usageText:String,initialQuestion:Int=0,private val extraExplanation:String="",private val questionChanged:(Int)->Unit={},private val diagramFallback:GeometryScene?=null,private val diagramVersion:String="ORIGINAL DIAGRAM",private val actions:(MathAction)->Unit):LinearLayout(context) {
    private enum class Mode { READING, MENU, DRAWING }
    private var mode=Mode.READING
    private var question=initialQuestion.coerceIn(0,document.questions.lastIndex)
    private var atEnd=false
    private var menuIndex=0
    private var drawIndex=0
    private val header=label(14f)
    private val body=FrameLayout(context)
    private val formula=MathFormulaView(context)
    private val nativeText=TextView(context).apply { setTextColor(Color.GREEN);textSize=19f;setPadding(8,4,8,4) }
    private val nativeDiagram=GeometryDiagramView(context)
    private val nativeFeed=ScrollView(context).apply { addView(LinearLayout(context).apply { orientation=VERTICAL
        addView(nativeDiagram,LayoutParams(-1,(context.resources.displayMetrics.widthPixels*0.8).toInt()));addView(nativeText,LayoutParams(-1,-2)) }) }
    private var useNative=false
    private val drawColumn=LinearLayout(context).apply { orientation=VERTICAL }
    private val drawCaption=label(15f)
    private val drawView=GeometryDiagramView(context)
    private val menu=LinearLayout(context).apply { orientation=VERTICAL;setBackgroundColor(Color.rgb(0,20,6)) }
    private val hint=label(13f).apply { gravity=android.view.Gravity.CENTER;setTextColor(Color.rgb(0,170,70)) }
    init {
        orientation=VERTICAL;setBackgroundColor(Color.BLACK)
        addView(header,LayoutParams(-1,-2));addView(body,LayoutParams(-1,0,1f));addView(menu,LayoutParams(-1,-2));addView(hint,LayoutParams(-1,-2))
        drawColumn.addView(drawCaption,LayoutParams(-1,-2));drawColumn.addView(drawView,LayoutParams(-1,0,1f))
        formula.onFeedUnavailable={ if(!useNative){useNative=true;show()} }
        try{show()}catch(e:Exception){runCatching{formula.dispose()};throw e}
    }
    private fun label(size:Float)=TextView(context).apply { setTextColor(Color.rgb(0,255,102));textSize=size;typeface=Typeface.MONOSPACE;setPadding(6,3,6,3) }
    private val current get()=document.questions[question]
    private val shownScene get()=current.scene ?: diagramFallback
    private val ru get()=current.language.lowercase().let{it.startsWith("ru")||it.startsWith("kk")}
    private fun drawSteps(q:MathQuestion,shown:GeometryScene?)=
        if(shown!=null&&shown===q.scene&&q.drawSteps.isNotEmpty())q.drawSteps else shown?.let{DrawSteps.auto(it,q.language)}.orEmpty()

    private fun menuActions():List<MathAction> = buildList {
        add(MathAction.ASK_VOICE)
        if(shownScene!=null&&drawSteps(current,shownScene).isNotEmpty())add(MathAction.DRAW)
        if(question<document.questions.lastIndex)add(MathAction.QUESTION_NEXT)
        if(question>0)add(MathAction.QUESTION_PREV)
        addAll(listOf(MathAction.HISTORY,MathAction.ORIGINAL,MathAction.PREVIOUS_ANSWER,MathAction.NEXT_ANSWER,MathAction.TEXT,MathAction.PHOTOS,MathAction.RETAKE,MathAction.SAVE_RESULT))
    }
    private fun title(a:MathAction)=if(!ru)when(a){MathAction.DRAW->"DRAW STEP BY STEP";else->a.title} else when(a){
        MathAction.ASK_VOICE->"СПРОСИТЬ ГОЛОСОМ";MathAction.DRAW->"ЧЕРТИТЬ ПО ШАГАМ";MathAction.QUESTION_NEXT->"СЛЕДУЮЩАЯ ЗАДАЧА";MathAction.QUESTION_PREV->"ПРЕДЫДУЩАЯ ЗАДАЧА"
        MathAction.HISTORY->"ИСТОРИЯ ВОПРОСОВ";MathAction.ORIGINAL->"ИСХОДНЫЙ ОТВЕТ";MathAction.PREVIOUS_ANSWER->"ПРЕДЫДУЩИЙ ОТВЕТ";MathAction.NEXT_ANSWER->"СЛЕДУЮЩИЙ ОТВЕТ"
        MathAction.TEXT->"ПРОСТОЙ ТЕКСТ";MathAction.PHOTOS->"К ФОТО";MathAction.RETAKE->"ПЕРЕСНЯТЬ ФОТО";MathAction.SAVE_RESULT->"СОХРАНИТЬ ОТВЕТ";else->a.title}

    private fun diagramPng(scene:GeometryScene):String?=runCatching{
        val w=(context.resources.displayMetrics.widthPixels-16).coerceAtLeast(200);val h=(w*0.72).toInt()
        val view=GeometryDiagramView(context);view.setScene(scene)
        view.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));view.layout(0,0,w,h)
        val bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);view.draw(Canvas(bmp))
        val bytes=ByteArrayOutputStream().also{bmp.compress(Bitmap.CompressFormat.PNG,100,it)}.toByteArray();bmp.recycle()
        "data:image/png;base64,"+Base64.encodeToString(bytes,Base64.NO_WRAP)
    }.getOrNull()

    private fun show(){
        questionChanged(question)
        val q=current;val scene=shownScene
        header.text=(if(diagramVersion.startsWith("REVISED"))"REVISED · " else "")+"Q${q.number}"+(if(document.questions.size>1)"  ${question+1}/${document.questions.size}" else "")
        body.removeAllViews()
        when(mode){
            Mode.DRAWING->{
                body.addView(drawColumn,FrameLayout.LayoutParams(-1,-1))
                val steps=drawSteps(q,scene);drawIndex=drawIndex.coerceIn(0,(steps.size-1).coerceAtLeast(0))
                if(scene==null||steps.isEmpty()){drawCaption.text=if(ru)"Нет чертежа для построения." else "No diagram to construct.";drawView.setScene(null)}
                else{drawCaption.text="${drawIndex+1}/${steps.size}  ${steps[drawIndex].text}";drawView.setScene(DrawSteps.reveal(scene,steps,drawIndex),emptyList(),scene)}
            }
            else->{
                val steps=drawSteps(q,scene)
                if(useNative){
                    val blocks=MathFeed.blocks(q,question,document.questions.size,null,steps,extraExplanation,usageText)
                    body.addView(nativeFeed,FrameLayout.LayoutParams(-1,-1))
                    nativeDiagram.visibility=if(scene==null)GONE else VISIBLE;nativeDiagram.setScene(scene)
                    nativeText.text=MathFeed.plain(blocks)
                }else{
                    body.addView(formula,FrameLayout.LayoutParams(-1,-1))
                    formula.renderFeed(MathFeed.blocks(q,question,document.questions.size,scene?.let(::diagramPng),steps,extraExplanation,usageText))
                }
            }
        }
        focus()
    }
    private fun focus(){
        menu.removeAllViews()
        when(mode){
            Mode.READING->hint.text=if(ru)"свайп ▼▲ листать · тап — меню" else "swipe ▼▲ scroll · tap — menu"
            Mode.DRAWING->hint.text=if(ru)"свайп — шаг · тап — назад к решению" else "swipe — step · tap — back to solution"
            Mode.MENU->{
                val list=menuActions();menuIndex=menuIndex.coerceIn(0,list.lastIndex)
                (maxOf(0,menuIndex-1)..minOf(list.lastIndex,menuIndex+1)).forEach{i->
                    menu.addView(label(17f).apply{text=(if(i==menuIndex)"▶ " else "   ")+title(list[i]);if(i==menuIndex){setBackgroundColor(Color.rgb(0,90,25));setTextColor(Color.WHITE)}},LayoutParams(-1,-2))
                }
                hint.text=(if(ru)"${menuIndex+1}/${list.size} · тап — выбрать · назад с 1-го — к решению" else "${menuIndex+1}/${list.size} · tap — select · back from first — to solution")
            }
        }
    }
    private fun scroll(direction:Int){
        if(useNative){
            val page=(nativeFeed.height*0.85).toInt().coerceAtLeast(80);nativeFeed.scrollBy(0,direction*page)
            val child=nativeFeed.getChildAt(0);atEnd=child==null||nativeFeed.scrollY+nativeFeed.height>=child.height-2
        } else formula.scrollFeed(direction){_,end->atEnd=end}
    }
    fun input(action:InputAction){
        when(mode){
            Mode.READING->when(action){
                InputAction.NEXT->if(atEnd){mode=Mode.MENU;menuIndex=0;focus()}else scroll(1)
                InputAction.PREVIOUS->{atEnd=false;scroll(-1)}
                InputAction.ACTIVATE->{mode=Mode.MENU;menuIndex=0;focus()}
                else->Unit
            }
            Mode.MENU->{
                val list=menuActions()
                when(action){
                    InputAction.NEXT->{menuIndex=(menuIndex+1).coerceAtMost(list.lastIndex);focus()}
                    InputAction.PREVIOUS->if(menuIndex==0){mode=Mode.READING;focus()}else{menuIndex--;focus()}
                    InputAction.ACTIVATE->activate(list[menuIndex])
                    else->Unit
                }
            }
            Mode.DRAWING->when(action){
                InputAction.NEXT->{drawIndex++;show()}
                InputAction.PREVIOUS->{drawIndex=(drawIndex-1).coerceAtLeast(0);show()}
                InputAction.ACTIVATE->{mode=Mode.READING;atEnd=false;show()}
                else->Unit
            }
        }
    }
    private fun activate(a:MathAction){
        when(a){
            MathAction.DRAW->{mode=Mode.DRAWING;drawIndex=0;show()}
            MathAction.QUESTION_NEXT->{question++;mode=Mode.READING;atEnd=false;show()}
            MathAction.QUESTION_PREV->{question--;mode=Mode.READING;atEnd=false;show()}
            else->actions(a)
        }
    }
    fun dispose(){formula.dispose()}
}
