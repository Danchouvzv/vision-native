package com.visionnative.glasses.math

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.View
import android.widget.*
import com.visionnative.glasses.geometry.GeometryDiagramView
import com.visionnative.glasses.input.InputAction

/** Fixed native tab strip/body/action indicator. Only equation card uses an offline WebView. */
class MathResultPanel(context:Context,private val document:MathDocument,private val usageText:String,initialQuestion:Int=0,private val extraExplanation:String="",private val questionChanged:(Int)->Unit={},private val diagramFallback:com.visionnative.glasses.geometry.GeometryScene?=null,private val diagramVersion:String="ORIGINAL DIAGRAM",private val actions:(MathAction)->Unit):LinearLayout(context) {
    private val navigation=MathNavigation(initialQuestion)
    private val title=label(17f)
    private val tabs=LinearLayout(context).apply { orientation=HORIZONTAL }
    private val body=FrameLayout(context)
    private val selected=label(17f)
    private val formula=MathFormulaView(context)
    private val diagram=GeometryDiagramView(context)
    private val prose=TextView(context).apply { setTextColor(Color.GREEN);textSize=19f;setPadding(8,4,8,4) }
    private val proseScroll=ScrollView(context).apply { addView(prose) }
    private val diagramColumn=LinearLayout(context).apply { orientation=VERTICAL }
    private val caption=label(13f)
    init {
        orientation=VERTICAL;setBackgroundColor(Color.BLACK)
        addView(title,LayoutParams(-1,-2));addView(tabs,LayoutParams(-1,-2))
        listOf("ANSWER","STEPS","DIAGRAM","PROBLEM").forEach { tabs.addView(label(13f).apply { text=it;gravity=android.view.Gravity.CENTER;setPadding(2,6,2,6) },LayoutParams(0,-2,1f)) }
        addView(body,LayoutParams(-1,0,1f))
        val tutor=LinearLayout(context).apply{orientation=HORIZONTAL}
        listOf("ASK BY VOICE","HISTORY").forEach{value->tutor.addView(label(13f).apply{text=value;gravity=android.view.Gravity.CENTER;setPadding(4,5,4,5)},LayoutParams(0,-2,1f))}
        tutor.tag="tutor-actions";addView(tutor,LayoutParams(-1,-2));addView(selected,LayoutParams(-1,-2))
        diagramColumn.addView(caption,LayoutParams(-1,-2));diagramColumn.addView(diagram,LayoutParams(-1,0,1f))
        show()
    }
    private fun label(size:Float)=TextView(context).apply { setTextColor(Color.rgb(0,255,102));textSize=size;typeface=Typeface.MONOSPACE;setPadding(4,3,4,3) }
    fun input(action:InputAction){
        when(action){InputAction.NEXT->navigation.move(1);InputAction.PREVIOUS->navigation.move(-1);InputAction.ACTIVATE->{
            val command=navigation.activate(document)
            when(command){
                MathAction.PAN_LEFT->formula.pan(-1)
                MathAction.PAN_RIGHT->formula.pan(1)
                MathAction.SCROLL_UP->{formula.scroll(-1);proseScroll.smoothScrollBy(0,-100)}
                MathAction.SCROLL_DOWN->{formula.scroll(1);proseScroll.smoothScrollBy(0,100)}
                MathAction.TEXT,MathAction.PHOTOS,MathAction.RETAKE,MathAction.ASK_VOICE,MathAction.HISTORY,MathAction.ORIGINAL,MathAction.PREVIOUS_ANSWER,MathAction.NEXT_ANSWER->actions(command)
                else->show()
            }
        };else->Unit}
        focus()
    }
    private fun show(){
        questionChanged(navigation.question)
        val q=document.questions[navigation.question];val step=q.steps.getOrNull(navigation.step)
        title.text="Q${q.number}  ${navigation.question+1}/${document.questions.size} | ${navigation.tab.title}"
        body.removeAllViews()
        when(navigation.tab){
            MathAction.ANSWER->{body.addView(formula,FrameLayout.LayoutParams(-1,-1));formula.render((extraExplanation+"\n"+q.warnings.joinToString("\n")).trim(),q.finalLatex,q.finalText,q.essentialLatex)}
            MathAction.STEPS->{body.addView(formula,FrameLayout.LayoutParams(-1,-1));formula.render(if(step==null)"No justified step available." else "${step.id}/${q.steps.size}. ${step.explanation}",step?.latex.orEmpty(),step?.let { TexSafety.readable(it.latex) } ?: q.finalText)}
            MathAction.DIAGRAM->{val shown=q.scene ?: diagramFallback;body.addView(diagramColumn,FrameLayout.LayoutParams(-1,-1));caption.text=diagramVersion+"\n"+(if(shown?.approximate==true)"APPROXIMATE SCHEMATIC" else "SCHEMATIC — NOT A MEASUREMENT")+"\n"+(shown?.description ?: q.warnings.joinToString(" ").ifBlank { "Insufficient information for a diagram." });diagram.setScene(shown,step?.highlights.orEmpty())}
            MathAction.PROBLEM->{body.addView(proseScroll,FrameLayout.LayoutParams(-1,-1));prose.text="${q.statement}\n\nGIVEN:\n${q.givens.joinToString("\n")}\n\nFIND: ${q.find}\n${q.warnings.joinToString("\n")}\n\n$usageText";proseScroll.scrollTo(0,0)}
            else->Unit
        };focus()
    }
    private fun focus(){
        val action=MathAction.values()[navigation.selected]
        selected.text="▶ ${action.title} — TAP"
        val tutor=findViewWithTag<LinearLayout>("tutor-actions")
        listOf(MathAction.ASK_VOICE,MathAction.HISTORY).forEachIndexed{i,a->tutor?.getChildAt(i)?.setBackgroundColor(if(action==a)Color.rgb(0,65,15)else Color.BLACK)}
        for(i in 0..3){val tab=tabs.getChildAt(i) as TextView;tab.setBackgroundColor(if(i==navigation.tab.ordinal)Color.rgb(0,55,10)else Color.BLACK);tab.setTextColor(if(i==navigation.selected)Color.WHITE else Color.GREEN)}
    }
    fun dispose(){formula.dispose()}
}
