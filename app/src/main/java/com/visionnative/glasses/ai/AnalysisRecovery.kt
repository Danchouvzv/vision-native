package com.visionnative.glasses.ai

import com.visionnative.glasses.math.*
import com.visionnative.glasses.network.ServiceFailure

/** No upstream bodies/messages in diagnostics; stages separate API, disk and HUD failures. */
enum class AnalysisPhase { VALIDATING_PHOTOS,PREPARING_REQUEST,SENDING_REQUEST,WAITING_FOR_AI,READING_RESPONSE,PARSING_MATH,SAVING_ANSWER,SAVING_CONTEXT,SHOWING_RESULT }
data class PreparedAnalysis(val readable:String,val saved:String,val mathematics:MathDocument?)
data class CommitOutcome<T>(val answerSaved:Boolean,val context:T?,val contextSaved:Boolean,val issues:List<String>)
object AnalysisRecovery {
    fun prepare(reply:AiReply,subject:LearningSubject):PreparedAnalysis {
        val math=if(subject.isMath&&!reply.refused)try{MathContract.parse(reply.answer)}catch(e:InvalidMathOutput){
            // A paid, well-formed answer with one out-of-contract field is shown as plain text instead of being discarded.
            if(e.reason !in MathContract.hardFailures||e.reason=="MALFORMED_JSON"||e.reason=="UNSAFE_FORMULA")
                MathContract.lenient(reply.answer,"${e.reason} | FIELD: ${e.field}")?.let{return recovered(it,reply)}
            val text=(if(e.reason in MathContract.hardFailures)null else MathContract.salvageText(reply.answer))
                ?: throw ServiceFailure("MATH_FORMAT","MATH FORMAT: ${e.reason}\nFIELD: ${e.field}\nPHOTOS KEPT — RETRY / BACK")
            val shown="⚠ MATH FORMAT: ${e.reason} | FIELD: ${e.field}\nPLAIN TEXT ONLY — formatted formulas and diagram are off.\n\n$text"
            return PreparedAnalysis(shown,shown,null)
        }catch(e:Exception){
            // An unexpected local defect while reading a valid paid answer: show the text, name only the error class.
            val reason="INTERNAL_"+e.javaClass.simpleName.ifBlank{"ERROR"}
            MathContract.lenient(reply.answer,reason)?.let{return recovered(it,reply)}
            val text=MathContract.salvageText(reply.answer) ?: throw ServiceFailure("MATH_FORMAT","MATH FORMAT: $reason\nPHOTOS KEPT — RETRY / BACK")
            val shown="⚠ MATH FORMAT: $reason\nPLAIN TEXT ONLY — formatted formulas and diagram are off.\n\n$text"
            return PreparedAnalysis(shown,shown,null)
        }else null
        return PreparedAnalysis(math?.readableText() ?: reply.answer,if(math!=null)MathSavedResult.PREFIX+reply.answer else reply.answer,math)
    }
    /** The lenient document is shown with diagram and DRAW; the raw answer is saved and re-read leniently on restore. */
    private fun recovered(document:MathDocument,reply:AiReply)=PreparedAnalysis(document.readableText(),MathSavedResult.PREFIX+reply.answer,document)
    /** Context failure must never discard a valid paid-for answer. Atomic disk writers own rollback. */
    fun <T> commit(prepared:PreparedAnalysis,saveAnswer:(String)->Unit,createContext:()->T,saveContext:(T)->Unit,onFailure:(AnalysisPhase,Exception)->Unit={_,_->}):CommitOutcome<T>{
        val issues=mutableListOf<String>()
        val saved=try{saveAnswer(prepared.saved);true}catch(e:Exception){issues.add("ANSWER_NOT_SAVED");onFailure(AnalysisPhase.SAVING_ANSWER,e);false}
        val context=try{createContext()}catch(e:Exception){issues.add("CONTEXT_UNAVAILABLE");onFailure(AnalysisPhase.SAVING_CONTEXT,e);null}
        // Keep RAM context for the received answer, but never bind a new history file to an old disk answer.
        val contextSaved=if(saved&&context!=null)try{saveContext(context);true}catch(e:Exception){issues.add("CONTEXT_NOT_SAVED");onFailure(AnalysisPhase.SAVING_CONTEXT,e);false}else false
        return CommitOutcome(saved,context,contextSaved,issues)
    }
    fun failure(phase:AnalysisPhase,error:Exception):ServiceFailure {
        if(error is ServiceFailure)return error
        val code=when(phase){AnalysisPhase.VALIDATING_PHOTOS,AnalysisPhase.PREPARING_REQUEST->"PHOTO_PREPARATION";AnalysisPhase.SENDING_REQUEST,AnalysisPhase.WAITING_FOR_AI,AnalysisPhase.READING_RESPONSE->"REQUEST_PROCESSING";AnalysisPhase.PARSING_MATH->"MATH_FORMAT";AnalysisPhase.SAVING_ANSWER->"ANSWER_STORAGE";AnalysisPhase.SAVING_CONTEXT->"CONTEXT_STORAGE";AnalysisPhase.SHOWING_RESULT->"MATH_DISPLAY"}
        return ServiceFailure(code,"$code [${phase.name}] — PHOTOS KEPT — RETRY / BACK")
    }
}
/** Formatting is optional capability. Its failure must leave a readable actual response. */
object ResultPresentation {
    fun render(formatted:()->Unit,fallback:(Throwable)->Unit):Boolean=try{formatted();true}catch(e:Exception){fallback(e);false}catch(e:LinkageError){fallback(e);false}
}
