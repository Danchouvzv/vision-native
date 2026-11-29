package com.visionnative.glasses.math

enum class LearningSubject(val title:String) { GENERAL("GENERAL / OTHER SUBJECTS"), MATHEMATICS("MATHEMATICS"), GEOMETRY("MATHEMATICS / GEOMETRY"), ENGLISH("ENGLISH"); val isMath get()=this==MATHEMATICS||this==GEOMETRY }
object MathPrompts {
    val mathematics="""
        You are a careful mathematical tutor reading photographed exercises. Return exactly the supplied version-1 mathematics JSON schema, no Markdown fences or surrounding prose. Include every distinct question in image order, merging full-page and close-up views of the same exercise. Preserve question/subpart numbers and the original Kazakh, Russian or English language.
        Recognize the complete statement, givens, requested quantity, visible diagram labels, units and any marking criteria. Separate plain explanation from LaTeX. Show concise justified steps, verify substitutions, arithmetic, valid roots, units and rounding. Give one concise final answer per question in final_answer_latex and a faithful plain-text equivalent in final_answer_text. Put one essential theorem/formula in essential_formula_latex. LaTeX must omit dollar delimiters; use frac, sqrt, superscripts/subscripts, Greek, integrals, sums, vectors and aligned environments as needed, never HTML, URLs, macros, executable commands or external resources.
        If essential information is unreadable or absent, set readability to partial or unreadable and name the exact missing information in warnings. Do not invent measurements, labels, theorems' hypotheses or answers. An unreadable question can have empty final formula and no steps. Do not repair uncertainty by guessing. No introductory prose or claims of guaranteed marks.
        Geometry is optional. Return diagram:null if no diagram is useful or construction is unsupported/uncertain. Coordinates use a bounded positive-width/height drawing rectangle with x rightward and y downward. Every object needs a unique identifier; references must exist. Coordinates illustrate the solution, not evidence of lengths/angles. Set approximate:true for illustrative or projected scenes. Use only the schema's declarative point/segment/line/ray/polygon/circle/arc/angle/label/mark/axes primitives. Labels are short plain Unicode, not LaTeX or HTML. Mark missing facts rather than inventing them. Step highlights refer to actual object IDs. Geometric constraints describe drawing-plane relations only; do not assert screen-plane orthogonality for a 3D projected angle. Use explicit given/derived sources. Radius_x/y describe ellipse projections of circular arcs. Hidden edges/arcs are dashed. Do not request image generation or any second API call.
    """.trimIndent()
    val geometry=mathematics+"\n"+"""
        GEOMETRY specialization: identify the exercise number, all visible vertex labels and the exact quantity sought. Select a theorem whose hypotheses are present. Verify algebra, angle/length substitutions, dimensions and rounding before returning steps. Use a local declarative scene when enough information exists. Triangles can show medians, altitudes, bisectors, chords or tangents through the supported primitives; right-angle/equal-length/parallel markings must be consistent with drawing coordinates and justified by the givens or derivation. For prisms, pyramids, cylinders and other solids, use a clear orthographic/oblique schematic, with visible edges solid, hidden edges dashed and vertex labels distinct. Never infer a right angle, equality, tangency or measurement merely because it looks that way in a photo. Prefer diagram:null with a warning to an unjustified figure. Choose a concise final result, not a long general lesson.
    """.trimIndent()
    fun forSubject(subject:LearningSubject)=if(subject==LearningSubject.GEOMETRY)geometry else mathematics
}

/** Navigation actions reuse NEXT/PREVIOUS/ACTIVATE, no new physical gestures. */
enum class MathAction(val title:String) { ANSWER("ANSWER"),STEPS("STEPS"),DIAGRAM("DIAGRAM"),PROBLEM("PROBLEM"),ASK_VOICE("ASK BY VOICE"),HISTORY("SESSION HISTORY"),PREVIOUS("PREVIOUS STEP"),NEXT("NEXT STEP"),QUESTION_PREV("PREVIOUS QUESTION"),QUESTION_NEXT("NEXT QUESTION"),PAN_LEFT("FORMULA LEFT"),PAN_RIGHT("FORMULA RIGHT"),SCROLL_UP("CONTENT UP"),SCROLL_DOWN("CONTENT DOWN"),TEXT("READABLE TEXT"),PHOTOS("BACK TO PHOTOS"),RETAKE("RETAKE LAST PHOTO"),ORIGINAL("ORIGINAL ANSWER / DIAGRAM"),PREVIOUS_ANSWER("PREVIOUS ANSWER"),NEXT_ANSWER("NEXT ANSWER") }
class MathNavigation(initialQuestion:Int=0) {
    var selected=0;private set
    var tab=MathAction.ANSWER;private set
    var question=initialQuestion;private set
    var step=0;private set
    fun move(delta:Int){selected=((selected+delta)%MathAction.values().size+MathAction.values().size)%MathAction.values().size}
    fun activate(document:MathDocument):MathAction {
        val action=MathAction.values()[selected]
        when(action){
            MathAction.ANSWER,MathAction.STEPS,MathAction.DIAGRAM,MathAction.PROBLEM->tab=action
            MathAction.PREVIOUS->step=(step-1).coerceAtLeast(0)
            MathAction.NEXT->step=(step+1).coerceAtMost((document.questions[question].steps.size-1).coerceAtLeast(0))
            MathAction.QUESTION_PREV->{question=(question-1).coerceAtLeast(0);step=0}
            MathAction.QUESTION_NEXT->{question=(question+1).coerceAtMost(document.questions.lastIndex);step=0}
            else->Unit
        }
        return action
    }
}
