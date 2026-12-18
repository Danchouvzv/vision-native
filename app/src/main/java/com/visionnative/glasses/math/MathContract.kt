package com.visionnative.glasses.math

import com.google.gson.*
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.visionnative.glasses.geometry.*
import java.io.StringReader
import java.math.BigDecimal

class InvalidMathOutput(val reason:String="INVALID_VALUE",val field:String="root") : IllegalArgumentException("Invalid structured mathematics: $reason at $field")
data class MathStep(val id: Int,val explanation: String,val latex: String,val highlights: List<String>)
data class MathQuestion(val number: String,val language: String,val topic: String,val statement: String,val givens: List<String>,val find: String,
    val steps: List<MathStep>,val finalLatex: String,val finalText: String,val essentialLatex: String,val scene: GeometryScene?,val warnings: List<String>,val readability: String,
    /** Hand-drawing steps (template steps, or generic steps for a model-drawn scene). */
    val drawSteps: List<DrawStep> = emptyList(),
    /** Deterministic cross-checks of the answer against the local construction. */
    val checks: List<String> = emptyList(),
    val template: String? = null)
data class MathDocument(val questions: List<MathQuestion>) {
    fun readableText() = questions.joinToString("\n\n") { q -> buildString {
        append("${q.number}. ${q.finalText}")
        q.steps.forEach { append("\n${it.id}. ${it.explanation}\n${TexSafety.readable(it.latex)}") }
        q.checks.forEach { append("\n$it") }
        q.warnings.forEach { append("\n⚠ $it") }
    } }.take(60000)
}

/** Shared closed schema and local validation. JSON never enters a WebView as HTML. */
object MathContract {
    private fun fail(reason:String="INVALID_VALUE"): Nothing = throw InvalidMathOutput(reason)
    private inline fun <T> at(path:String,read:()->T):T=try{read()}catch(e:InvalidMathOutput){throw InvalidMathOutput(e.reason,if(e.field=="root")path else "$path.${e.field}")}
    fun obj(e: JsonElement, keys: Set<String>): JsonObject { if(!e.isJsonObject)fail("OBJECT_TYPE"); val o=e.asJsonObject; if(!o.keySet().containsAll(keys))fail("MISSING_FIELDS"); if(o.keySet()!=keys)fail("UNKNOWN_FIELDS"); return o }
    fun str(e: JsonElement, max: Int=4000): String {
        if(!e.isJsonPrimitive || !e.asJsonPrimitive.isString)fail("STRING_TYPE")
        return repairEscapes(e.asString).also { s ->
            if(s.length>max)fail("STRING_LIMIT")
            if(Regex("(?i)<script|<iframe|javascript:|data:text/html|onerror\\s*=").containsMatchIn(s))fail("UNSAFE_CONTENT")
        }
    }
    /**
     * LaTeX written with a single backslash inside JSON ("\frac", "\beta", "\theta", "\right", "\neq") decodes to a
     * control character followed by the rest of the command name. Restore the command; drop any other control
     * character instead of discarding the whole paid answer.
     */
    fun repairEscapes(s:String):String {
        if(s.none{it.code<32})return s
        val out=StringBuilder(s.length+8);var i=0
        while(i<s.length){
            val c=s[i]
            val letter=when(c){'\u000C'->'f';'\u0008'->'b';'\t'->'t';'\r'->'r';'\n'->'n';else->null}
            if(letter!=null){
                var j=i+1;while(j<s.length&&s[j].isLetter()&&s[j]<'\u0080')j++
                val word=letter+s.substring(i+1,j)
                if(c=='\u000C'||c=='\u0008'||(j>i+1&&TexSafety.isCommand(word))){out.append('\\').append(word);i=j;continue}
            }
            if(c.code>=32||c=='\n'||c=='\t'||c=='\r')out.append(c)
            i++
        }
        return out.toString()
    }
    fun num(e: JsonElement): Double { if(!e.isJsonPrimitive || !e.asJsonPrimitive.isNumber)fail("NUMBER_TYPE"); return e.asDouble.also { if(!it.isFinite())fail("NUMBER_FINITE") } }
    fun integer(e: JsonElement): Int { val n=num(e); if(n!=n.toInt().toDouble())fail("INTEGER_TYPE"); return n.toInt() }
    fun bool(e: JsonElement): Boolean { if(!e.isJsonPrimitive || !e.asJsonPrimitive.isBoolean)fail("BOOLEAN_TYPE");return e.asBoolean }
    fun array(e: JsonElement,max: Int): List<JsonElement> { if(!e.isJsonArray)fail("ARRAY_TYPE");if(e.asJsonArray.size()>max)fail("ARRAY_LIMIT");return e.asJsonArray.toList() }
    fun strings(e: JsonElement,max: Int,length: Int=200)=array(e,max).map { str(it,length) }
    fun nullable(e: JsonElement,max: Int=48)=if(e.isJsonNull)null else str(e,max)
    fun strictJson(text: String): JsonElement = try{strictJsonBounded(text,200000)}catch(e:InvalidMathOutput){
        // LaTeX with one backslash ("\sqrt", "\left", "\cdot") is not a JSON escape: double it and read once more.
        val repaired=if(e.reason=="MALFORMED_JSON")repairJsonEscapes(text) else text
        if(repaired==text)throw e
        strictJsonBounded(repaired,200000)
    }
    /** Inside JSON strings, a backslash before a character that is not a JSON escape becomes a literal backslash. */
    fun repairJsonEscapes(text:String):String{
        val out=StringBuilder(text.length+16);var inString=false;var i=0
        while(i<text.length){
            val c=text[i]
            if(!inString){if(c=='"')inString=true;out.append(c);i++;continue}
            when{
                c=='"'->{inString=false;out.append(c);i++}
                c=='\\'&&i+1<text.length->{
                    val n=text[i+1]
                    val valid=n in "\"\\/bfnrt"||(n=='u'&&i+5<text.length&&text.substring(i+2,i+6).all{it in "0123456789abcdefABCDEF"})
                    if(valid){out.append(c).append(n);i+=2}else{out.append("\\\\");i++}
                }
                else->{out.append(c);i++}
            }
        }
        return out.toString()
    }
    fun strictJsonBounded(text:String,maxChars:Int):JsonElement {
        if(text.length>maxChars)fail("JSON_LIMIT")
        try {
            val reader=JsonReader(StringReader(text)).apply { isLenient=false }
            fun read(depth: Int): JsonElement {
                if(depth>24)fail("JSON_DEPTH")
                return when(reader.peek()) {
                    JsonToken.BEGIN_OBJECT -> JsonObject().apply { reader.beginObject(); val seen=HashSet<String>(); while(reader.hasNext()) { val key=reader.nextName(); if(!seen.add(key))fail("DUPLICATE_KEY"); add(key,read(depth+1)) }; reader.endObject() }
                    JsonToken.BEGIN_ARRAY -> JsonArray().apply { reader.beginArray(); var n=0;while(reader.hasNext()) { if(++n>1000)fail("JSON_ARRAY_LIMIT");add(read(depth+1)) }; reader.endArray() }
                    JsonToken.STRING -> JsonPrimitive(reader.nextString())
                    JsonToken.NUMBER -> JsonPrimitive(BigDecimal(reader.nextString()))
                    JsonToken.BOOLEAN -> JsonPrimitive(reader.nextBoolean())
                    JsonToken.NULL -> { reader.nextNull();JsonNull.INSTANCE }
                    else -> fail()
                }
            }
            val result=read(0); if(reader.peek()!=JsonToken.END_DOCUMENT)fail("TRAILING_JSON"); reader.close(); return result
        } catch(e: InvalidMathOutput) { throw e } catch(_: Exception) { fail("MALFORMED_JSON") }
    }
    private val rootKeys=setOf("schema_version","subject","questions")
    private val questionKeys=setOf("question_number","language","topic","problem_statement","givens","find","steps","final_answer_latex","final_answer_text","essential_formula_latex","diagram","warnings","readability")
    private val stepKeys=setOf("id","explanation","latex","diagram_highlight")
    fun parse(text: String): MathDocument {
        val root=obj(strictJson(text),rootKeys)
        at("schema_version"){if(integer(root["schema_version"])!=1)fail("SCHEMA_VERSION")}
        at("subject"){if(str(root["subject"])!="mathematics")fail("SUBJECT")}
        val questions=at("questions"){array(root["questions"],24)}.mapIndexed { index,element -> at("questions[$index]") {
            // "construction" is optional when reading: answers saved before it existed must still open.
            val q=obj(element,questionKeys+listOf("construction","calc_checks").filter{element.isJsonObject&&element.asJsonObject.has(it)})
            fun text(key:String,max:Int=4000)=at(key){str(q[key],max)}
            val warnings=at("warnings"){strings(q["warnings"],16,300)}.toMutableList()
            val number=text("question_number",40);val language=text("language",8);val topic=text("topic",60)
            if(language !in setOf("kk","ru","en","other"))at("language"){fail("LANGUAGE")}
            val readability=text("readability",16)
            if(readability !in setOf("readable","partial","unreadable"))at("readability"){fail("READABILITY")}
            fun formula(key:String,e:JsonElement):String=at(key){
                val value=str(e);if(TexSafety.dangerous(value))fail("UNSAFE_FORMULA")
                if(value.isNotBlank()&&!TexSafety.supported(value))warnings.add("Unsupported formula: use readable text view.")
                value
            }
            val modelScene=if(q["diagram"].isJsonNull)null else try { GeometryValidation.validate(GeometryCodec.parse(q["diagram"])) }
                catch(_:Exception){warnings.add("Diagram omitted: inconsistent or invalid geometry.");null}
            // A named construction is built locally and replaces any model-drawn coordinates.
            val request=q["construction"]?.takeUnless{it.isJsonNull}?.let{c->try{
                val o=obj(c,setOf("template","parameters"))
                str(o["template"],40) to array(o["parameters"],24).map{e->val po=obj(e,setOf("name","value"));str(po["name"],40) to str(po["value"],60)}
            }catch(_:InvalidMathOutput){warnings.add("Construction ignored: malformed request.");null}}
            var built:Construction?=null
            var scene=modelScene
            if(request!=null)try{built=GeometryRequests.resolve(request.first,request.second,language);scene=built.scene;warnings.addAll(built.notes)}
            catch(e:ConstructionError){
                val contradictory=listOf("IMPOSSIBLE","INCONSISTENT","ANGLE_SUM","POINT_NOT_OUTSIDE","NOT_PERPENDICULAR").any{e.reason.startsWith(it)}
                if(contradictory)scene=null
                warnings.add(if(contradictory)"The given values are geometrically impossible or contradictory (${e.reason}); no diagram is drawn. Check the recognized statement."
                    else "Exact construction unavailable (${e.reason})${if(scene!=null)"; showing the model's schematic diagram" else ""}.")
            }
            catch(e:Exception){built=null;warnings.add("Exact construction unavailable (INTERNAL)${if(scene!=null)"; showing the model's schematic diagram" else ""}.")}
            val sceneIds=scene?.objects?.map{it.id}?.toSet().orEmpty()
            val aliases=built?.aliases.orEmpty()
            val seenStepIds=mutableSetOf<Int>()
            val steps=at("steps"){array(q["steps"],24).mapIndexed{i,e->at("[$i]"){
                val step=obj(e,stepKeys);val id=at("id"){integer(step["id"])}
                if(id<0||!seenStepIds.add(id))at("id"){fail("STEP_ID")}
                // Array order is authoritative: zero-based/gapped model IDs are presentation metadata.
                if(id!=i+1)warnings.add("Step numbering normalized to the received array order.")
                val highlights=at("diagram_highlight"){strings(step["diagram_highlight"],16,32)}.map{aliases[it] ?: it}
                if(scene!=null&&highlights.any{it !in sceneIds})warnings.add("Unknown diagram highlight ignored.")
                MathStep(i+1,at("explanation"){str(step["explanation"],800)},formula("latex",step["latex"]),highlights.filter{it in sceneIds})
            }}}
            var finalText=text("final_answer_text",2000);val finalLatex=formula("final_answer_latex",q["final_answer_latex"])
            if(readability=="readable"&&finalText.isBlank()&&finalLatex.isBlank())at("final_answer_text"){fail("EMPTY_ANSWER")}
            if(finalText.isBlank()&&finalLatex.isNotBlank()){
                finalText=TexSafety.readable(finalLatex);warnings.add("Answer text derived from the supplied formula; check the problem statement.")
            }
            if(readability=="readable"&&finalLatex.isBlank())warnings.add("No formatted final formula supplied; showing the received text.")
            if(readability!="readable"&&warnings.isEmpty())warnings.add("The model marked this question $readability. Check the original photo before using the answer.")
            // Optional extras: their failure never costs the answer.
            val claims=runCatching{q["calc_checks"]?.takeIf{it.isJsonArray}?.asJsonArray?.take(8)?.mapNotNull{e->e.takeIf{it.isJsonObject}?.asJsonObject?.let{o->
                runCatching{CalcCheck.Claim(str(o["kind"]!!,40),str(o["f"]!!,240),str(o["x"]!!,60),str(o["claim"]!!,240))}.getOrNull()}}.orEmpty()}.getOrDefault(emptyList())
            val checks=runCatching{built?.let{AnswerCheck.compare(it.derived,finalText)}.orEmpty()}.getOrDefault(emptyList())+runCatching{CalcCheck.run(claims)}.getOrDefault(emptyList())
            val drawSteps=runCatching{built?.steps ?: scene?.let{DrawSteps.auto(it,language)}.orEmpty()}.getOrDefault(emptyList())
            MathQuestion(number,language,topic,text("problem_statement",5000),at("givens"){strings(q["givens"],32,300)},text("find",500),steps,finalLatex,finalText,formula("essential_formula_latex",q["essential_formula_latex"]),scene,warnings.distinct().take(24),readability,drawSteps,checks,built?.template)
        }}
        if(questions.isEmpty())at("questions"){fail("EMPTY_QUESTIONS")}
        return MathDocument(questions)
    }
    /**
     * Last-resort reader for a paid answer that failed the strict contract. Reads every usable field with safe
     * defaults (over-long text is cut, numbers become text, unknown fields are ignored, a hostile string or formula is
     * dropped) and still builds the local construction, so ANSWER / STEPS / DIAGRAM / DRAW stay available.
     * Null only when nothing answer-like can be read.
     */
    fun lenient(text:String,reason:String):MathDocument? {
        if(text.length>200000)return null
        val root=runCatching{strictJson(text)}.getOrNull()
            ?: runCatching{val a=text.indexOf('{');val b=text.lastIndexOf('}');if(a<0||b<=a)null else JsonParser.parseString(repairJsonEscapes(text.substring(a,b+1)))}.getOrNull()
            ?: return null
        if(!root.isJsonObject)return null
        val r=root.asJsonObject
        val elements=r.get("questions")?.takeIf{it.isJsonArray}?.asJsonArray?.toList() ?: listOf(r)
        val unsafe=Regex("(?i)<script|<iframe|javascript:|data:text/html|onerror\\s*=")
        fun clean(raw:String,max:Int):String{val v=repairEscapes(raw).filter{it.code>=32||it=='\n'||it=='\t'};return if(unsafe.containsMatchIn(v))"" else v.take(max)}
        fun sv(o:JsonObject,key:String,max:Int):String{
            val e=o.get(key) ?: return ""
            return when{
                e.isJsonPrimitive->clean(e.asString,max)
                e.isJsonArray->clean(e.asJsonArray.filter{it.isJsonPrimitive}.joinToString("\n"){it.asString},max)
                else->""
            }
        }
        fun list(o:JsonObject,key:String,count:Int,max:Int)=o.get(key)?.takeIf{it.isJsonArray}?.asJsonArray?.filter{it.isJsonPrimitive}?.map{clean(it.asString,max)}?.filter{it.isNotBlank()}?.take(count).orEmpty()
        fun tex(o:JsonObject,key:String)=sv(o,key,4000).takeUnless{TexSafety.dangerous(it)}.orEmpty()
        val questions=elements.take(24).mapIndexedNotNull{index,element->runCatching{
            val q=element.takeIf{it.isJsonObject}?.asJsonObject ?: return@runCatching null
            val warnings=list(q,"warnings",14,300).toMutableList()
            warnings.add(0,"Recovered from format error ($reason); answer read leniently — check it against the photo.")
            val language=sv(q,"language",8).takeIf{it in setOf("kk","ru","en","other")} ?: "other"
            val built=q.get("construction")?.takeIf{it.isJsonObject}?.asJsonObject?.let{c->
                val template=sv(c,"template",40)
                val params=c.get("parameters").let{p->when{
                    p!=null&&p.isJsonArray->p.asJsonArray.mapNotNull{e->e.takeIf{it.isJsonObject}?.asJsonObject?.let{o->sv(o,"name",40) to sv(o,"value",60)}}
                    p!=null&&p.isJsonObject->p.asJsonObject.entrySet().mapNotNull{(k,v)->if(v.isJsonPrimitive)k.take(40) to clean(v.asString,60) else null}
                    else->emptyList()
                }}.filter{it.first.isNotBlank()}.take(24)
                try{GeometryRequests.resolve(template,params,language).also{warnings.addAll(it.notes)}}
                catch(e:ConstructionError){warnings.add("Exact construction unavailable (${e.reason}).");null}
                catch(e:Exception){warnings.add("Exact construction unavailable (INTERNAL).");null}
            }
            val modelScene=if(built!=null)null else q.get("diagram")?.takeIf{it.isJsonObject}?.let{d->runCatching{GeometryValidation.validate(GeometryCodec.parse(d))}.getOrNull()}
            val scene=built?.scene ?: modelScene
            val ids=scene?.objects?.map{it.id}?.toSet().orEmpty();val aliases=built?.aliases.orEmpty()
            val steps=q.get("steps")?.takeIf{it.isJsonArray}?.asJsonArray?.take(24)?.mapNotNull{e->when{
                e.isJsonObject->e.asJsonObject.let{o->Triple(sv(o,"explanation",800),tex(o,"latex"),list(o,"diagram_highlight",16,32))}
                e.isJsonPrimitive->Triple(clean(e.asString,800),"",emptyList())
                else->null
            }}?.filter{it.first.isNotBlank()||it.second.isNotBlank()}?.mapIndexed{i,(ex,lx,hl)->MathStep(i+1,ex,lx,hl.map{aliases[it] ?: it}.filter{it in ids})}.orEmpty()
            val finalLatex=tex(q,"final_answer_latex")
            val finalText=sv(q,"final_answer_text",2000).ifBlank{if(finalLatex.isNotBlank())TexSafety.readable(finalLatex) else ""}
            if(finalText.isBlank()&&steps.isEmpty()&&scene==null)return@runCatching null
            if((listOf(finalLatex)+steps.map{it.latex}).any{it.isNotBlank()&&!TexSafety.supported(it)})warnings.add("Unsupported formula: use readable text view.")
            val claims=q.get("calc_checks")?.takeIf{it.isJsonArray}?.asJsonArray?.take(8)?.mapNotNull{e->e.takeIf{it.isJsonObject}?.asJsonObject?.let{o->
                CalcCheck.Claim(sv(o,"kind",40),sv(o,"f",240),sv(o,"x",60),sv(o,"claim",240))}}.orEmpty()
            val checks=runCatching{built?.let{AnswerCheck.compare(it.derived,finalText)}.orEmpty()}.getOrDefault(emptyList())+runCatching{CalcCheck.run(claims)}.getOrDefault(emptyList())
            val drawSteps=runCatching{built?.steps ?: scene?.let{DrawSteps.auto(it,language)}.orEmpty()}.getOrDefault(emptyList())
            MathQuestion(sv(q,"question_number",40).ifBlank{"${index+1}"},language,sv(q,"topic",60),sv(q,"problem_statement",5000),list(q,"givens",32,300),sv(q,"find",500),
                steps,finalLatex,finalText.ifBlank{"(no final answer received)"},tex(q,"essential_formula_latex"),scene,warnings.distinct().take(24),
                sv(q,"readability",16).takeIf{it in setOf("readable","partial","unreadable")} ?: "partial",drawSteps,checks,built?.template)
        }.getOrNull()}
        return questions.takeIf{it.isNotEmpty()}?.let{MathDocument(it)}
    }
    /** Reasons that never fall back to plain text: unreadable/hostile JSON or no answer at all. */
    val hardFailures=setOf("MALFORMED_JSON","JSON_LIMIT","JSON_DEPTH","JSON_ARRAY_LIMIT","DUPLICATE_KEY","TRAILING_JSON","OBJECT_TYPE","UNSAFE_CONTENT","UNSAFE_FORMULA","EMPTY_ANSWER","EMPTY_QUESTIONS")
    /**
     * Best-effort plain text from well-formed JSON that failed strict validation (an over-long string, a step
     * numbering defect, an unknown field…). Shown only in a native TextView, never in the WebView. Reads only the
     * received values; nothing is invented. Null when no question has an answer or a step.
     */
    fun salvageText(text:String):String? {
        val root=runCatching{strictJson(text)}.getOrNull()?.takeIf{it.isJsonObject}?.asJsonObject ?: return null
        val questions=root.get("questions")?.takeIf{it.isJsonArray}?.asJsonArray ?: return null
        fun s(o:JsonObject,key:String,max:Int)=o.get(key)?.takeIf{it.isJsonPrimitive&&it.asJsonPrimitive.isString}?.asString.orEmpty().let(::repairEscapes)
            .filter{it.code>=32||it=='\n'}.trim().let{if(it.length>max)it.take(max)+"…" else it}
        fun list(o:JsonObject,key:String,max:Int)=o.get(key)?.takeIf{it.isJsonArray}?.asJsonArray?.take(max).orEmpty()
        val parts=questions.take(24).mapNotNull{element->
            val q=element.takeIf{it.isJsonObject}?.asJsonObject ?: return@mapNotNull null
            val answer=s(q,"final_answer_text",2000).ifBlank{TexSafety.readable(s(q,"final_answer_latex",4000))}
            val steps=list(q,"steps",24).mapIndexedNotNull{i,step->
                val o=step.takeIf{it.isJsonObject}?.asJsonObject ?: return@mapIndexedNotNull null
                listOf(s(o,"explanation",800),TexSafety.readable(s(o,"latex",4000))).filter{it.isNotBlank()}.joinToString("\n").takeIf{it.isNotBlank()}?.let{"${i+1}. $it"}
            }
            if(answer.isBlank()&&steps.isEmpty())return@mapNotNull null
            buildString{
                append("${s(q,"question_number",40).ifBlank{"?"}}. ${answer.ifBlank{"(no final answer received)"}}")
                s(q,"problem_statement",1500).takeIf{it.isNotBlank()}?.let{append("\n\nPROBLEM: $it")}
                steps.forEach{append("\n$it")}
                list(q,"warnings",16).mapNotNull{w->w.takeIf{it.isJsonPrimitive&&it.asJsonPrimitive.isString}?.asString?.trim()?.take(300)}.filter{it.isNotBlank()}.forEach{append("\n⚠ $it")}
            }
        }
        return parts.takeIf{it.isNotEmpty()}?.joinToString("\n\n")?.take(60000)
    }
    fun stringSchema(max:Int?=null)=JsonObject().apply { addProperty("type","string");if(max!=null)addProperty("pattern","^[\\s\\S]{0,$max}$") }
    fun numberSchema()=JsonObject().apply { addProperty("type","number") }
    fun booleanSchema()=JsonObject().apply { addProperty("type","boolean") }
    fun enumeration(vararg values: String)=stringSchema().apply { add("enum",JsonArray().apply { values.forEach { add(it) } }) }
    fun listSchema(item: JsonObject,max:Int?=null,min:Int?=null)=JsonObject().apply { addProperty("type","array");add("items",item);if(max!=null)addProperty("maxItems",max);if(min!=null)addProperty("minItems",min) }
    fun nullableSchema(item: JsonObject)=JsonObject().apply { add("anyOf",JsonArray().apply { add(item);add(JsonObject().apply { addProperty("type","null") }) }) }
    fun objectSchema(vararg fields: Pair<String,JsonObject>)=JsonObject().apply {
        addProperty("type","object");addProperty("additionalProperties",false)
        add("properties",JsonObject().apply { fields.forEach { (key,value)->add(key,value) } })
        add("required",JsonArray().apply { fields.forEach { add(it.first) } })
    }
    fun schema(): JsonObject {
        val step=objectSchema("id" to JsonObject().apply { addProperty("type","integer");addProperty("minimum",0) },"explanation" to stringSchema(800),"latex" to stringSchema(4000),"diagram_highlight" to listSchema(stringSchema(32),16))
        val question=objectSchema("question_number" to stringSchema(40),"language" to enumeration("kk","ru","en","other"),"topic" to stringSchema(60),"problem_statement" to stringSchema(5000),
            "givens" to listSchema(stringSchema(300),32),"find" to stringSchema(500),"steps" to listSchema(step,24),"final_answer_latex" to stringSchema(4000),"final_answer_text" to stringSchema(2000),
            "essential_formula_latex" to stringSchema(4000),"diagram" to nullableSchema(GeometryCodec.schema()),
            "construction" to nullableSchema(objectSchema("template" to enumeration(*(GeometryConstructions.templates+GeometryRequests.schematicOnly).toTypedArray()),"parameters" to listSchema(objectSchema("name" to stringSchema(40),"value" to stringSchema(60)),24))),
            "calc_checks" to listSchema(objectSchema("kind" to enumeration(*CalcCheck.kinds.toTypedArray()),"f" to stringSchema(240),"x" to stringSchema(60),"claim" to stringSchema(240)),8),"warnings" to listSchema(stringSchema(300),16),"readability" to enumeration("readable","partial","unreadable"))
        return objectSchema("schema_version" to JsonObject().apply { addProperty("type","integer");add("enum",JsonArray().apply { add(1) }) },"subject" to enumeration("mathematics"),"questions" to listSchema(question,24,1))
    }
    fun format()=JsonObject().apply { addProperty("type","json_schema");addProperty("name","vision_native_mathematics_v1");addProperty("strict",true);add("schema",schema()) }
}

object GeometryCodec {
    private val pointKeys=setOf("type","id","x","y","label")
    private fun fields(type: String): Set<String> = when(type) {
        "point" -> pointKeys
        in GeometryValidation.edgeKinds -> setOf("type","id","from","to")
        "polygon" -> setOf("type","id","vertices")
        "circle" -> setOf("type","id","center","radius")
        "arc" -> setOf("type","id","center","radius_x","radius_y","start_degrees","sweep_degrees","dashed")
        "angle","right_angle" -> setOf("type","id","vertex","from","to","label")
        "label","vertex_label","dimension_label" -> setOf("type","id","target","text","dx","dy")
        "parallel_mark","equal_mark" -> setOf("type","id","target","count")
        "axes" -> setOf("type","id","origin","x_end","y_end")
        else -> throw InvalidMathOutput()
    }
    fun parse(e: JsonElement): GeometryScene = with(MathContract) {
        val root=obj(e,setOf("width","height","projection","approximate","description","objects","constraints"))
        val objects=array(root["objects"],160).map { item ->
            if(!item.isJsonObject)throw InvalidMathOutput();val type=str(item.asJsonObject.get("type") ?: throw InvalidMathOutput(),32);val o=obj(item,fields(type));val id=str(o["id"],32)
            fun s(key: String)=str(o[key],48)
            fun n(key: String)=num(o[key])
            when(type) {
                "point" -> GeometryObject.Point(id,n("x"),n("y"),nullable(o["label"]))
                in GeometryValidation.edgeKinds -> GeometryObject.Edge(id,type,s("from"),s("to"))
                "polygon" -> GeometryObject.Polygon(id,strings(o["vertices"],32,32))
                "circle" -> GeometryObject.Circle(id,s("center"),n("radius"))
                "arc" -> GeometryObject.Arc(id,s("center"),n("radius_x"),n("radius_y"),n("start_degrees"),n("sweep_degrees"),bool(o["dashed"]))
                "angle","right_angle" -> GeometryObject.Angle(id,s("vertex"),s("from"),s("to"),nullable(o["label"]),type=="right_angle")
                "label","vertex_label","dimension_label" -> GeometryObject.Label(id,type,s("target"),s("text"),n("dx"),n("dy"))
                "parallel_mark","equal_mark" -> GeometryObject.Mark(id,type,s("target"),integer(o["count"]))
                "axes" -> GeometryObject.Axes(id,s("origin"),s("x_end"),s("y_end"))
                else -> throw InvalidMathOutput()
            }
        }
        val constraints=array(root["constraints"],64).map { c -> val o=obj(c,setOf("type","first","second","value","source"));GeometryConstraint(str(o["type"],32),str(o["first"],32),str(o["second"],32),if(o["value"].isJsonNull)null else num(o["value"]),str(o["source"],16)) }
        GeometryScene(num(root["width"]),num(root["height"]),str(root["projection"],20),bool(root["approximate"]),str(root["description"],300),objects,constraints)
    }
    fun schema(): JsonObject = with(MathContract) {
        val types=listOf("point","segment","line","ray","dashed_line","hidden_edge","highlighted_edge","polygon","circle","arc","angle","right_angle","label","vertex_label","dimension_label","parallel_mark","equal_mark","axes")
        val variants=JsonArray()
        types.forEach { type ->
            val fields=fields(type).map { key -> key to when(key) {
                "type" -> enumeration(type)
                "label" -> nullableSchema(stringSchema())
                "vertices" -> listSchema(stringSchema())
                "dashed" -> booleanSchema()
                "x","y","radius","radius_x","radius_y","start_degrees","sweep_degrees","dx","dy" -> numberSchema()
                "count" -> JsonObject().apply { addProperty("type","integer") }
                else -> stringSchema()
            } }.toTypedArray()
            variants.add(objectSchema(*fields))
        }
        val constraint=objectSchema("type" to enumeration("parallel","perpendicular","equal_length","point_on_circle","angle_degrees"),"first" to stringSchema(),"second" to stringSchema(),"value" to nullableSchema(numberSchema()),"source" to enumeration("given","derived"))
        objectSchema("width" to numberSchema(),"height" to numberSchema(),"projection" to enumeration("2d","orthographic","oblique"),"approximate" to booleanSchema(),"description" to stringSchema(),
            "objects" to listSchema(JsonObject().apply { add("anyOf",variants) }),"constraints" to listSchema(constraint))
    }
}
