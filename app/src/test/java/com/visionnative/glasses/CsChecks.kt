package com.visionnative.glasses

import com.google.gson.JsonParser
import com.visionnative.glasses.ai.CsContract
import com.visionnative.glasses.ai.CsContract.End
import com.visionnative.glasses.ai.CsContract.Kind
import com.visionnative.glasses.ai.CsContract.Shape
import com.visionnative.glasses.ai.ResponsesProtocol
import com.visionnative.glasses.math.LearningSubject

object CsChecks {
    private var count = 0
    private fun test(name: String, body: () -> Unit) { body(); count++; println("PASS computer science: $name") }
    private const val SAMPLE = """{"questions":[
      {"number":"1","title":"Students and classes ERD","blocks":[
        {"kind":"erd","title":"3NF","text":"","columns":[],"rows":[],"nodes":[
          {"id":"S","shape":"entity","label":"STUDENT","attributes":["PK StudentID","FirstName","FK ClassID"]},
          {"id":"C","shape":"entity","label":"CLASS","attributes":["PK ClassID","Room"]}],
         "edges":[{"from":"C","to":"S","label":"has","from_end":"one_and_only_one","to_end":"zero_or_many"},{"from":"C","to":"GHOST","label":"bad","from_end":"one","to_end":"many"}]},
        {"kind":"sql","title":"","text":"SELECT s.FirstName, c.Room\nFROM STUDENT s\n  INNER JOIN CLASS c ON s.ClassID = c.ClassID\nWHERE c.Room = 'select from';","columns":[],"rows":[],"nodes":[],"edges":[]}],
       "answer":"1 : M"},
      {"number":"2","title":"Average loop","blocks":[
        {"kind":"flowchart","title":"","text":"","columns":[],"rows":[],"nodes":[
          {"id":"1","shape":"start_end","label":"Start","attributes":[]},{"id":"2","shape":"input_output","label":"INPUT mark","attributes":[]},
          {"id":"3","shape":"decision","label":"mark >= 0?","attributes":[]},{"id":"4","shape":"start_end","label":"Stop","attributes":[]}],
         "edges":[{"from":"1","to":"2","label":"","from_end":"none","to_end":"none"},{"from":"2","to":"3","label":"","from_end":"none","to_end":"none"},
                  {"from":"3","to":"2","label":"Yes","from_end":"none","to_end":"none"},{"from":"3","to":"4","label":"No","from_end":"none","to_end":"none"}]},
        {"kind":"table","title":"Test plan","text":"","columns":["Data","Type","Expected"],"rows":[["50","normal","accepted","EXTRA"],["-1"]],"nodes":[],"edges":[]},
        {"kind":"dfd","title":"","text":"","columns":[],"rows":[],"nodes":[],"edges":[]}],
       "answer":""}],
     "warnings":["Question 3 cut off"]}"""

    @JvmStatic fun main(args: Array<String>) {
        test("request uses the strict computer-science schema and prompt") {
            val sb = StringBuilder()
            ResponsesProtocol.writeImages(ResponsesProtocol.DEFAULT_MODEL, 1, { byteArrayOf(-1, -40, -1, -39) }, LearningSubject.COMPUTER_SCIENCE) { sb.append(it) }
            val r = JsonParser.parseString(sb.toString()).asJsonObject
            val f = r.getAsJsonObject("text").getAsJsonObject("format")
            check(f["name"].asString == CsContract.NAME && f["strict"].asBoolean)
            check(sb.contains("COMPUTER SCIENCE / ICT specialization") && sb.contains("every flow starts or ends at a process") && sb.contains("crow's-foot"))
            check(LearningSubject.COMPUTER_SCIENCE.structured && !LearningSubject.COMPUTER_SCIENCE.isMath && LearningSubject.MATHEMATICS.structured && !LearningSubject.ENGLISH.structured)
        }
        test("schema is strict everywhere: every property required, no extra properties") {
            fun walk(o: com.google.gson.JsonObject) {
                if (o["type"]?.asString == "object") {
                    check(!o["additionalProperties"].asBoolean)
                    val props = o.getAsJsonObject("properties").keySet(); val req = o.getAsJsonArray("required").map { it.asString }.toSet()
                    check(props == req) { "$props vs $req" }
                    o.getAsJsonObject("properties").entrySet().forEach { walk(it.value.asJsonObject) }
                }
                if (o["type"]?.asString == "array") walk(o.getAsJsonObject("items"))
            }
            walk(CsContract.schema())
        }
        test("parse keeps valid blocks, drops dangling edges and empty diagrams, pads and trims table rows") {
            val d = CsContract.parse(SAMPLE)!!
            check(d.questions.size == 2 && d.warnings == listOf("Question 3 cut off"))
            val erd = d.questions[0].blocks[0]
            check(erd.kind == Kind.ERD && erd.nodes.size == 2 && erd.edges.size == 1 && erd.edges[0].fromEnd == End.ONE_AND_ONLY_ONE && erd.edges[0].toEnd == End.ZERO_OR_MANY)
            check(CsContract.ratio(erd.edges[0]) == "1 : M")
            val blocks = d.questions[1].blocks
            check(blocks.size == 2) { blocks.map { it.kind }.toString() }
            val fc = blocks[0]; check(fc.nodes.map { it.shape } == listOf(Shape.START_END, Shape.INPUT_OUTPUT, Shape.DECISION, Shape.START_END) && fc.edges.size == 4)
            check(blocks[1].rows == listOf(listOf("50", "normal", "accepted"), listOf("-1", "", "")))
        }
        test("non-contract text is not taken for a diagram answer") {
            check(CsContract.parse("Plain answer {with braces}") == null)
            check(CsContract.parse("{\"answer\":\"x\"}") == null)
            check(CsContract.parse("{\"questions\":[]}") == null)
            check(CsContract.parse("{\"questions\": [ broken") == null)
        }
        test("SQL keywords are bold only outside string literals and only when written in capitals") {
            val code = "SELECT name FROM t WHERE x = 'SELECT FROM' AND y_from = 1 order by name;"
            val words = CsContract.keywordRanges(code).map { code.substring(it) }
            check(words == listOf("SELECT", "FROM", "WHERE", "AND")) { words.toString() }
        }
        test("readable fallback lists elements and connections") {
            val t = CsContract.readable(CsContract.parse(SAMPLE)!!)
            check(t.contains("Q1. Students and classes ERD") && t.contains("[S] STUDENT: PK StudentID, FirstName, FK ClassID") && t.contains("CLASS -> STUDENT (has)"))
            check(t.contains("Data | Type | Expected") && t.contains("ANSWER: 1 : M") && t.contains("WARNING: Question 3 cut off"))
        }
        test("offline sample uses every block kind and parses in the real contract") {
            val d = CsContract.parse(com.visionnative.glasses.ai.CsSample.json)!!
            val kinds = d.questions.flatMap { q -> q.blocks.map { it.kind } }.toSet()
            check(kinds == setOf(Kind.TEXT, Kind.ERD, Kind.SQL, Kind.FLOWCHART, Kind.DFD, Kind.TABLE)) { kinds.toString() }
            val fc = d.questions[2].blocks[0]; check(fc.edges.size == 8 && fc.nodes[4].label.contains("\n"))
            check(d.questions[3].blocks[0].edges.size == 7 && d.questions[0].blocks[1].edges.size == 3)
        }
        println("$count computer science checks passed (fixtures; drawing on the display not covered)")
    }
}
