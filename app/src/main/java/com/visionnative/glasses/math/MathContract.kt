package com.visionnative.glasses.math

import com.google.gson.*
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.visionnative.glasses.geometry.*
import java.io.StringReader
import java.math.BigDecimal

class InvalidMathOutput : IllegalArgumentException("Invalid structured mathematics")
data class MathStep(val id: Int,val explanation: String,val latex: String,val highlights: List<String>)
data class MathQuestion(val number: String,val language: String,val topic: String,val statement: String,val givens: List<String>,val find: String,
    val steps: List<MathStep>,val finalLatex: String,val finalText: String,val essentialLatex: String,val scene: GeometryScene?,val warnings: List<String>,val readability: String)
data class MathDocument(val questions: List<MathQuestion>) {
    fun readableText() = questions.joinToString("\n\n") { q -> buildString {
        append("${q.number}. ${q.finalText}")
        q.steps.forEach { append("\n${it.id}. ${it.explanation}\n${TexSafety.readable(it.latex)}") }
        q.warnings.forEach { append("\n⚠ $it") }
    } }.take(60000)
}

/** Shared closed schema and local validation. JSON never enters a WebView as HTML. */
object MathContract {
    private fun fail(): Nothing = throw InvalidMathOutput()
    fun obj(e: JsonElement, keys: Set<String>): JsonObject { if(!e.isJsonObject)fail(); val o=e.asJsonObject; if(o.keySet()!=keys)fail(); return o }
    fun str(e: JsonElement, max: Int=4000): String {
        if(!e.isJsonPrimitive || !e.asJsonPrimitive.isString)fail()
        return e.asString.also { s -> if(s.length>max || s.any { it.code<32 && it !in "\n\t\r" } || Regex("(?i)<script|<iframe|javascript:|data:text/html|onerror\\s*=").containsMatchIn(s))fail() }
    }
    fun num(e: JsonElement): Double { if(!e.isJsonPrimitive || !e.asJsonPrimitive.isNumber)fail(); return e.asDouble.also { if(!it.isFinite())fail() } }
    fun integer(e: JsonElement): Int { val n=num(e); if(n!=n.toInt().toDouble())fail(); return n.toInt() }
    fun bool(e: JsonElement): Boolean { if(!e.isJsonPrimitive || !e.asJsonPrimitive.isBoolean)fail();return e.asBoolean }
    fun array(e: JsonElement,max: Int): List<JsonElement> { if(!e.isJsonArray || e.asJsonArray.size()>max)fail();return e.asJsonArray.toList() }
    fun strings(e: JsonElement,max: Int,length: Int=200)=array(e,max).map { str(it,length) }
    fun nullable(e: JsonElement,max: Int=48)=if(e.isJsonNull)null else str(e,max)
    fun strictJson(text: String): JsonElement = strictJsonBounded(text,120000)
    fun strictJsonBounded(text:String,maxChars:Int):JsonElement {
        if(text.length>maxChars)fail()
        try {
            val reader=JsonReader(StringReader(text)).apply { isLenient=false }
            fun read(depth: Int): JsonElement {
                if(depth>24)fail()
                return when(reader.peek()) {
                    JsonToken.BEGIN_OBJECT -> JsonObject().apply { reader.beginObject(); val seen=HashSet<String>(); while(reader.hasNext()) { val key=reader.nextName(); if(!seen.add(key))fail(); add(key,read(depth+1)) }; reader.endObject() }
                    JsonToken.BEGIN_ARRAY -> JsonArray().apply { reader.beginArray(); var n=0;while(reader.hasNext()) { if(++n>1000)fail();add(read(depth+1)) }; reader.endArray() }
                    JsonToken.STRING -> JsonPrimitive(reader.nextString())
                    JsonToken.NUMBER -> JsonPrimitive(BigDecimal(reader.nextString()))
                    JsonToken.BOOLEAN -> JsonPrimitive(reader.nextBoolean())
                    JsonToken.NULL -> { reader.nextNull();JsonNull.INSTANCE }
                    else -> fail()
                }
            }
            val result=read(0); if(reader.peek()!=JsonToken.END_DOCUMENT)fail(); reader.close(); return result
        } catch(e: InvalidMathOutput) { throw e } catch(_: Exception) { fail() }
    }
    private val rootKeys=setOf("schema_version","subject","questions")
    private val questionKeys=setOf("question_number","language","topic","problem_statement","givens","find","steps","final_answer_latex","final_answer_text","essential_formula_latex","diagram","warnings","readability")
    private val stepKeys=setOf("id","explanation","latex","diagram_highlight")
    fun parse(text: String): MathDocument {
        val root=obj(strictJson(text),rootKeys)
        if(integer(root["schema_version"])!=1 || str(root["subject"])!="mathematics")fail()
        val questions=array(root["questions"],12).map { element ->
            val q=obj(element,questionKeys); val warnings=strings(q["warnings"],16,300).toMutableList()
            val number=str(q["question_number"],40); val language=str(q["language"],8); val topic=str(q["topic"],60)
            if(language !in setOf("kk","ru","en","other"))fail()
            val readability=str(q["readability"],16); if(readability !in setOf("readable","partial","unreadable"))fail()
            fun formula(e: JsonElement): String { val value=str(e); if(TexSafety.dangerous(value))fail(); if(value.isNotBlank() && !TexSafety.supported(value))warnings.add("Unsupported formula: use readable text view.");return value }
            val scene=if(q["diagram"].isJsonNull)null else {
                val candidate=GeometryCodec.parse(q["diagram"])
                try { GeometryValidation.validate(candidate) } catch(_: InvalidScene) { warnings.add("Diagram omitted: inconsistent or invalid geometry."); null }
            }
            val sceneIds=scene?.objects?.map { it.id }?.toSet().orEmpty()
            val steps=array(q["steps"],24).mapIndexed { i,e -> val s=obj(e,stepKeys); val id=integer(s["id"]); if(id!=i+1)fail()
                val highlights=strings(s["diagram_highlight"],16,32); if(scene!=null && highlights.any { it !in sceneIds }) warnings.add("Unknown diagram highlight ignored.")
                MathStep(id,str(s["explanation"],800),formula(s["latex"]),highlights.filter { it in sceneIds }) }
            val finalText=str(q["final_answer_text"],2000); val finalLatex=formula(q["final_answer_latex"])
            if(readability=="readable" && (finalText.isBlank() || finalLatex.isBlank()))fail()
            if(readability!="readable" && warnings.isEmpty())fail()
            MathQuestion(number,language,topic,str(q["problem_statement"],5000),strings(q["givens"],32,300),str(q["find"],500),steps,finalLatex,finalText,formula(q["essential_formula_latex"]),scene,warnings.distinct().take(24),readability)
        }
        if(questions.isEmpty())fail()
        return MathDocument(questions)
    }
    fun stringSchema()=JsonObject().apply { addProperty("type","string") }
    fun numberSchema()=JsonObject().apply { addProperty("type","number") }
    fun booleanSchema()=JsonObject().apply { addProperty("type","boolean") }
    fun enumeration(vararg values: String)=stringSchema().apply { add("enum",JsonArray().apply { values.forEach { add(it) } }) }
    fun listSchema(item: JsonObject)=JsonObject().apply { addProperty("type","array");add("items",item) }
    fun nullableSchema(item: JsonObject)=JsonObject().apply { add("anyOf",JsonArray().apply { add(item);add(JsonObject().apply { addProperty("type","null") }) }) }
    fun objectSchema(vararg fields: Pair<String,JsonObject>)=JsonObject().apply {
        addProperty("type","object");addProperty("additionalProperties",false)
        add("properties",JsonObject().apply { fields.forEach { (key,value)->add(key,value) } })
        add("required",JsonArray().apply { fields.forEach { add(it.first) } })
    }
    fun schema(): JsonObject {
        val step=objectSchema("id" to JsonObject().apply { addProperty("type","integer") },"explanation" to stringSchema(),"latex" to stringSchema(),"diagram_highlight" to listSchema(stringSchema()))
        val question=objectSchema("question_number" to stringSchema(),"language" to enumeration("kk","ru","en","other"),"topic" to stringSchema(),"problem_statement" to stringSchema(),
            "givens" to listSchema(stringSchema()),"find" to stringSchema(),"steps" to listSchema(step),"final_answer_latex" to stringSchema(),"final_answer_text" to stringSchema(),
            "essential_formula_latex" to stringSchema(),"diagram" to nullableSchema(GeometryCodec.schema()),"warnings" to listSchema(stringSchema()),"readability" to enumeration("readable","partial","unreadable"))
        return objectSchema("schema_version" to JsonObject().apply { addProperty("type","integer");add("enum",JsonArray().apply { add(1) }) },"subject" to enumeration("mathematics"),"questions" to listSchema(question))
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
