package com.visionnative.glasses

import com.google.gson.*
import com.visionnative.glasses.ai.*
import com.visionnative.glasses.math.*
import com.visionnative.glasses.network.ServiceFailure

/** Local recorded-response fixtures and fault injection. No network or Android HUD execution. */
object GeometryRecoveryChecks {
    private var count=0
    private fun test(name:String,body:()->Unit){body();count++;println("PASS geometry recovery: $name")}
    private fun question(root:JsonObject)=root.getAsJsonArray("questions")[0].asJsonObject
    private fun prepare(root:JsonObject=MathChecks.fixture())=AnalysisRecovery.prepare(AiReply("resp_fixture",root.toString()),LearningSubject.GEOMETRY)
    @JvmStatic fun main(args:Array<String>){
        val prepared=prepare()
        test("actual fixture answer kept and structured result persists"){
            check(prepared.readable.contains("AC = 10 см"));check(MathSavedResult.decode(prepared.saved)==prepared.mathematics)
        }
        test("answer and context saved in order"){
            val order=mutableListOf<String>();val o=AnalysisRecovery.commit(prepared,{check(it==prepared.saved);order.add("answer")},{order.add("create");"context"},{check(it=="context");order.add("context")})
            check(o.answerSaved&&o.contextSaved&&o.issues.isEmpty());check(order==listOf("answer","create","context"))
        }
        test("context factory failure retains received answer"){
            var saved="";val o=AnalysisRecovery.commit<String>(prepared,{saved=it},{throw IllegalArgumentException("private fixture text")},{error("must not run")})
            check(saved==prepared.saved&&o.answerSaved&&o.context==null&&o.issues==listOf("CONTEXT_UNAVAILABLE"))
        }
        test("context disk failure retains saved answer and RAM context"){
            val o=AnalysisRecovery.commit(prepared,{}, {"context"},{throw java.io.IOException("private path")})
            check(o.answerSaved&&!o.contextSaved&&o.context=="context"&&o.issues==listOf("CONTEXT_NOT_SAVED"))
        }
        test("primary disk failure cannot overwrite context bound to old answer"){
            var contextWrites=0;val phases=mutableListOf<AnalysisPhase>()
            val o=AnalysisRecovery.commit(prepared,{throw java.io.IOException("full")},{"new context"},{contextWrites++},{p,_->phases.add(p)})
            check(!o.answerSaved&&o.context=="new context"&&contextWrites==0&&phases==listOf(AnalysisPhase.SAVING_ANSWER))
        }
        test("local save retry needs zero API requests"){
            var writes=0;fun save(){AnalysisRecovery.commit(prepared,{writes++;if(writes==1)throw java.io.IOException()},{"ctx"},{})}
            save();save();check(writes==2&&prepared.mathematics!!.questions.single().finalText=="AC = 10 см")
        }
        test("formatted view failure falls back to actual response"){
            var text="";check(!ResultPresentation.render({throw IllegalStateException("WebView unavailable")},{text=prepared.readable}));check(text==prepared.readable)
        }
        test("missing WebView class falls back"){var fallback=false;check(!ResultPresentation.render({throw NoClassDefFoundError("fixture")},{fallback=true}));check(fallback)}
        test("successful view does not invoke fallback"){check(ResultPresentation.render({},{error("unexpected fallback")}))}
        for(phase in AnalysisPhase.values())test("safe classified failure at $phase"){
            val e=AnalysisRecovery.failure(phase,java.io.IOException("secret-fixture-never-display"));check(e.message!!.contains(phase.name));check(!e.message!!.contains("secret-fixture"))
        }
        test("typed API failures retained"){
            val e=ServiceFailure("AUTHENTICATION","API KEY REJECTED (401)");check(AnalysisRecovery.failure(AnalysisPhase.SENDING_REQUEST,e)===e)
        }
        val invalidScenes=listOf<JsonElement>(JsonPrimitive("not a scene"),JsonArray(),MathChecks.sceneJson().apply{remove("objects")},MathChecks.sceneJson().apply{getAsJsonArray("objects")[0].asJsonObject.addProperty("type","executable")})
        invalidScenes.forEachIndexed{i,scene->test("malformed optional scene $i omits drawing without losing answer"){
            val r=MathChecks.fixture();question(r).add("diagram",scene);val q=prepare(r).mathematics!!.questions.single();check(q.scene==null&&q.finalText=="AC = 10 см"&&q.warnings.isNotEmpty())
        }}
        test("valid right triangle survives complete answer pipeline"){
            val r=MathChecks.fixture();question(r).add("diagram",MathChecks.sceneJson());check(prepare(r).mathematics!!.questions.single().scene!=null)
        }
        test("missing formula retains genuine plain text"){
            val r=MathChecks.fixture();question(r).addProperty("final_answer_latex","");val q=prepare(r).mathematics!!.questions.single();check(q.finalLatex.isEmpty()&&q.finalText=="AC = 10 см"&&q.warnings.isNotEmpty())
        }
        test("formula-only answer derives readable fallback from supplied formula"){
            val r=MathChecks.fixture();question(r).addProperty("final_answer_text","");val q=prepare(r).mathematics!!.questions.single();check(q.finalText.isNotBlank()&&q.finalLatex.contains("10"))
        }
        test("empty answer is rejected, never fabricated"){
            val r=MathChecks.fixture();question(r).addProperty("final_answer_text","");question(r).addProperty("final_answer_latex","");try{prepare(r);error("accepted empty answer")}catch(e:ServiceFailure){check(e.code=="MATH_FORMAT")}
        }
        test("malformed root remains an error"){
            try{AnalysisRecovery.prepare(AiReply("resp_fixture","{malformed"),LearningSubject.GEOMETRY);error("accepted malformed")}catch(e:ServiceFailure){check(e.code=="MATH_FORMAT")}
        }
        test("untrusted formula is never rendered or shown (answer text kept)"){
            val r=MathChecks.fixture();question(r).addProperty("final_answer_latex","\\href{https://example.invalid}{x}");val p=prepare(r);val q=p.mathematics!!.questions.single()
            check(q.finalLatex.isEmpty()&&q.finalText=="AC = 10 см"&&!p.readable.contains("href")&&!p.readable.contains("example.invalid"))
            check(MathSavedResult.decode(p.saved)!!.questions.single().finalLatex.isEmpty())
        }
        test("non-math answer stays unchanged"){
            val text="English practice answer";val p=AnalysisRecovery.prepare(AiReply("fixture",text),LearningSubject.ENGLISH);check(p.readable==text&&p.saved==text&&p.mathematics==null)
        }
        test("refusal text never mistaken for structured mathematics"){
            val p=AnalysisRecovery.prepare(AiReply("fixture","No readable question",true),LearningSubject.GEOMETRY);check(p.mathematics==null&&p.readable=="No readable question")
        }
        test("zero-based model numbering does not reject a valid solution"){
            val r=MathChecks.fixture();question(r).getAsJsonArray("steps")[0].asJsonObject.addProperty("id",0)
            check(prepare(r).mathematics!!.questions.single().steps.single().id==1)
        }
        test("ordered multi-step IDs normalized without changing mathematics"){
            val r=MathChecks.fixture();val steps=question(r).getAsJsonArray("steps");steps[0].asJsonObject.addProperty("id",5)
            steps.add(steps[0].deepCopy().asJsonObject.apply{addProperty("id",9);addProperty("latex","AC=10")})
            val q=prepare(r).mathematics!!.questions.single();check(q.steps.map{it.id}==listOf(1,2)&&q.steps[1].latex=="AC=10")
        }
        // Out-of-contract answers are no longer reduced to plain text: they are read leniently, keep formulas/diagram, and survive restore.
        fun plain(r:JsonObject)=prepare(r).also{check(it.mathematics!=null&&it.saved.startsWith(MathSavedResult.PREFIX)&&it.readable.contains("Recovered from format error")&&it.readable.contains("AC = 10 см"));check(MathSavedResult.decode(it.saved)!!.questions.single().finalText=="AC = 10 см")}
        test("duplicate step IDs show the received answer as plain text with reason and field"){
            val r=MathChecks.fixture();val steps=question(r).getAsJsonArray("steps");steps.add(steps[0].deepCopy())
            val p=plain(r);check(p.readable.contains("STEP_ID")&&p.readable.contains("steps.[1].id")&&p.readable.contains("Пифагор"))
        }
        test("negative step ID shows plain answer"){
            val r=MathChecks.fixture();question(r).getAsJsonArray("steps")[0].asJsonObject.addProperty("id",-1);check(plain(r).readable.contains("STEP_ID"))
        }
        test("partial readability without model warning gets explicit local warning"){
            val r=MathChecks.fixture();question(r).addProperty("readability","partial");val q=prepare(r).mathematics!!.questions.single();check(q.warnings.any{it.contains("partial")})
        }
        test("over-long field keeps the answer visible, bounded, with exact field"){
            val r=MathChecks.fixture();question(r).addProperty("problem_statement","Условие ".repeat(900))
            val p=plain(r);check(p.readable.contains("STRING_LIMIT")&&p.readable.contains("questions[0].problem_statement")&&p.readable.length<60500)
        }
        test("hard failure diagnostics never contain actual answer"){
            try{AnalysisRecovery.prepare(AiReply("resp_fixture","{\"questions\":\"PRIVATE-FIXTURE"),LearningSubject.GEOMETRY);error("accepted malformed")}catch(e:ServiceFailure){check(e.code=="MATH_FORMAT"&&e.message!!.contains("MALFORMED_JSON")&&!e.message!!.contains("PRIVATE-FIXTURE"))}
        }
        test("unknown extra field no longer hides the answer"){val r=MathChecks.fixture();question(r).addProperty("comment","x");check(plain(r).readable.contains("UNKNOWN_FIELDS"))}
        test("nothing to show remains an explicit error"){
            val r=MathChecks.fixture();val q=question(r);q.addProperty("final_answer_text","");q.addProperty("final_answer_latex","");q.add("steps",JsonArray());q.addProperty("language",42)
            try{prepare(r);error("accepted empty")}catch(e:ServiceFailure){check(e.code=="MATH_FORMAT")}
        }
        test("unsafe content is never shown as plain text"){
            val r=MathChecks.fixture();question(r).addProperty("problem_statement","<script>x</script>");try{prepare(r);error("accepted unsafe")}catch(e:ServiceFailure){check(e.message!!.contains("UNSAFE_CONTENT"))}
        }
        test("incorrect field type is distinguishable from malformed JSON"){
            val r=MathChecks.fixture();question(r).addProperty("language",42);val p=plain(r);check(p.readable.contains("STRING_TYPE")&&p.readable.contains("language"))
        }
        test("schema advertises all math array budgets"){
            val root=MathContract.schema().getAsJsonObject("properties");val questions=root.getAsJsonObject("questions")
            check(questions["minItems"].asInt==1&&questions["maxItems"].asInt==12)
            val q=questions.getAsJsonObject("items").getAsJsonObject("properties")
            check(q.getAsJsonObject("steps")["maxItems"].asInt==24&&q.getAsJsonObject("warnings")["maxItems"].asInt==16&&q.getAsJsonObject("givens")["maxItems"].asInt==32)
        }
        test("schema string budgets match native reader"){
            val q=MathContract.schema().getAsJsonObject("properties").getAsJsonObject("questions").getAsJsonObject("items").getAsJsonObject("properties")
            val pattern=q.getAsJsonObject("final_answer_text")["pattern"].asString
            check(Regex(pattern).matches("Ответ\n10 см")&&!Regex(pattern).matches("x".repeat(2001)))
        }
        test("complete Responses HTTP fixture parses and renders math document"){
            val text=MathChecks.fixture().toString()
            val response=JsonObject().apply{
                addProperty("id","resp_geometry_fixture");addProperty("object","response");addProperty("status","completed")
                add("output",JsonArray().apply{add(JsonObject().apply{
                    addProperty("type","message");addProperty("role","assistant")
                    add("content",JsonArray().apply{add(JsonObject().apply{addProperty("type","output_text");addProperty("text",text)})})
                })})
            }
            val reply=ResponsesProtocol.parse(response.toString(),200,120000)
            check(AnalysisRecovery.prepare(reply,LearningSubject.GEOMETRY).mathematics!!.questions.single().finalText=="AC = 10 см")
        }
        test("single-backslash LaTeX decoded by JSON into control characters is restored, answer kept"){
            // Exact wire form the model sometimes emits: "\frac", "\beta", "\theta", "\right", "\neq" with one backslash.
            val wire=MathChecks.fixture().toString()
                .replace("\"AC=10\\\\text{ см}\"","\"S=\\\\frac{1}{2}\\frac{a}{b}\\beta\\theta\\\\left(x\\right)\\neq 0\"")
            check(wire.contains("\\frac{a}{b}\\beta"))
            val p=AnalysisRecovery.prepare(AiReply("resp_fixture",wire),LearningSubject.GEOMETRY)
            val q=p.mathematics!!.questions.single()
            check(q.finalLatex=="S=\\frac{1}{2}\\frac{a}{b}\\beta\\theta\\left(x\\right)\\neq 0"){q.finalLatex}
            check(q.warnings.none{it.startsWith("Unsupported formula")})
        }
        test("invalid JSON escapes from single-backslash LaTeX (\\sqrt, \\left, \\cdot) are repaired, answer kept"){
            val wire=MathChecks.fixture().toString().replace("\"AC=10\\\\text{ см}\"","\"AC=\\sqrt{25}\\cdot 2=\\left(10\\right)\\\\text{ см}\"")
            check(runCatching{com.google.gson.JsonParser.parseString(wire);MathContract.strictJsonBounded(wire,120000)}.isFailure)
            val q=AnalysisRecovery.prepare(AiReply("resp_fixture",wire),LearningSubject.GEOMETRY).mathematics!!.questions.single()
            check(q.finalLatex=="AC=\\sqrt{25}\\cdot 2=\\left(10\\right)\\text{ см}"){q.finalLatex}
            check(MathContract.repairJsonEscapes("{\"a\":\"x\\\\y\\n\\u0041\"}")=="{\"a\":\"x\\\\y\\n\\u0041\"}")
        }
        test("ordinary newlines, tabs and words are not mistaken for LaTeX"){
            for(s in listOf("Line one\nLine two","Шаг 1\nШаг 2","a\n\nusing b","x\tvalue","a\r\nb","\nu")) {
                val expected=if(s=="\nu")"\\nu" else s
                check(MathContract.repairEscapes(s)==expected){s}
            }
            check(MathContract.repairEscapes("bad\u0001text")=="badtext")
        }
        test("stray control character no longer discards the whole answer"){
            val r=MathChecks.fixture();question(r).addProperty("problem_statement","AB = 6\u0001 см");val p=prepare(r)
            check(p.mathematics!!.questions.single().statement=="AB = 6 см")
        }
        test("stereometry answer that breaks the format still gets its exact drawing and DRAW steps"){
            val r=MathChecks.fixture();val q=question(r);q.addProperty("comment","extra field");q.addProperty("language","ru")
            q.add("construction",JsonParser.parseString("""{"template":"regular_pyramid","parameters":[{"name":"sides","value":"3"},{"name":"base_side","value":"6"},{"name":"height","value":"2"}]}"""))
            q.addProperty("final_answer_text","SA = 4 см")
            q.getAsJsonArray("steps")[0].asJsonObject.add("diagram_highlight",JsonParser.parseString("[\"SA\",\"OS\"]"))
            val p=prepare(r);val m=p.mathematics!!.questions.single()
            check(m.scene!=null&&m.template=="regular_pyramid"&&m.drawSteps.size>=3&&m.checks.any{it.contains("✓")}){m.checks.toString()}
            check(m.steps.single().highlights.containsAll(listOf("SA","SO")))
            check(m.warnings.first().contains("UNKNOWN_FIELDS"))
            check(MathSavedResult.decode(p.saved)!!.questions.single().scene!=null)
        }
        test("answer wrapped in extra text or a code fence is still read"){
            val r=MathChecks.fixture();question(r).add("construction",JsonParser.parseString("""{"template":"cylinder","parameters":[{"name":"radius","value":"4"},{"name":"height","value":"4"}]}"""))
            val p=AnalysisRecovery.prepare(AiReply("resp_fixture","```json\n$r\n```"),LearningSubject.GEOMETRY)
            check(p.mathematics!!.questions.single().scene!=null&&p.readable.contains("AC = 10 см"))
        }
        test("dangerous formula is dropped, the rest of the answer and drawing stay"){
            val r=MathChecks.fixture();question(r).getAsJsonArray("steps")[0].asJsonObject.addProperty("latex","\\href{https://x.test}{AC}=10")
            val m=prepare(r).mathematics!!.questions.single();check(m.steps.single().latex.isEmpty()&&m.finalText=="AC = 10 см")
        }
        println("$count geometry recovery checks passed (fixtures/fault injection, not real API or hardware)")
    }
}
