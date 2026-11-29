package com.visionnative.glasses

import com.google.gson.*
import com.visionnative.glasses.math.*
import com.visionnative.glasses.geometry.*
import com.visionnative.glasses.ai.ResponsesProtocol

/** Deterministic local fixtures: no live AI, Android Canvas, or physical-device claims. */
object MathChecks {
    private var count=0
    private fun test(name:String,action:()->Unit){action();count++;println("PASS $name")}
    private fun rejects(action:()->Unit){var failed=false;try{action()}catch(_:IllegalArgumentException){failed=true};check(failed)}
    private fun fixture():JsonObject=JsonParser.parseString("""{"schema_version":1,"subject":"mathematics","questions":[{"question_number":"2","language":"kk","topic":"geometry","problem_statement":"AB = 6 см, BC = 8 см, бұрыш B = 90°. AC табыңыз.","givens":["AB = 6 см","BC = 8 см"],"find":"AC","steps":[{"id":1,"explanation":"Пифагор теоремасы.","latex":"AC=\\sqrt{6^2+8^2}=10","diagram_highlight":[]}],"final_answer_latex":"AC=10\\text{ см}","final_answer_text":"AC = 10 см","essential_formula_latex":"AC^2=AB^2+BC^2","diagram":null,"warnings":[],"readability":"readable"}]}""").asJsonObject
    private fun question(root:JsonObject)=root.getAsJsonArray("questions")[0].asJsonObject
    private fun sceneJson():JsonObject=JsonParser.parseString("""{"width":100,"height":100,"projection":"2d","approximate":false,"description":"6–8–10 reference","objects":[{"type":"point","id":"A","x":15,"y":20,"label":"A"},{"type":"point","id":"B","x":15,"y":80,"label":"B"},{"type":"point","id":"C","x":95,"y":80,"label":"C"},{"type":"segment","id":"AB","from":"A","to":"B"},{"type":"segment","id":"BC","from":"B","to":"C"},{"type":"segment","id":"AC","from":"A","to":"C"},{"type":"right_angle","id":"rightB","vertex":"B","from":"A","to":"C","label":null}],"constraints":[{"type":"perpendicular","first":"AB","second":"BC","value":null,"source":"given"}]}""").asJsonObject
    @JvmStatic fun main(args:Array<String>){
        if(args.contains("--schema")){println(MathContract.schema());return}
        if(args.contains("--fixture")){val r=fixture();question(r).add("diagram",sceneJson());println(r);return}

        listOf("fraction" to "\\frac{a+b}{c+d}","nested fraction" to "\\frac{1}{1+\\frac{1}{x}}","nested roots" to "\\sqrt{a+\\sqrt[3]{b}}","exponents" to "x^2+y^2=r^2","subscripts" to "a_{n+1}=a_n+1","Greek" to "\\alpha+\\beta=\\pi","angle" to "\\angle ABC=60^\\circ","trigonometry" to "\\sin^2(x)+\\cos^2(x)=1","integral" to "\\int_0^1 x^2\\,dx","derivative" to "\\frac{\\partial f}{\\partial x}","sum" to "\\sum_{n=1}^{N}n","vector" to "\\vec{AB}","aligned" to "\\begin{aligned}x+1&=2\\\\x&=1\\end{aligned}").forEach{(name,tex)->test("LaTeX policy: $name"){check(TexSafety.supported(tex))}}
        test("invalid LaTeX braces fallback"){check(!TexSafety.supported("\\frac{1}{2"))}
        test("unknown command fallback"){check(!TexSafety.supported("\\unknown{a}"))}
        test("unbalanced environments fallback"){check(!TexSafety.supported("\\begin{aligned}a\\end{matrix}"))}
        test("dangerous URL/macros rejected"){listOf("\\href{https://example.com}{x}","\\def\\x{x}","\\htmlClass{x}{y}").forEach{check(TexSafety.dangerous(it));check(!TexSafety.supported(it))}}
        test("LaTeX expansion/depth bounds"){check(!TexSafety.supported("{".repeat(33)+"x"+"}".repeat(33)));check(!TexSafety.supported("\\pi ".repeat(513)))}
        test("readable fallback contains no raw commands"){check('\\' !in TexSafety.readable("x=\\frac{1}{2}\\sqrt{a}"))}
        val tri=GeometryExamples.triangle()
        test("6–8–10 reference triangle and right angle"){check(GeometryValidation.validate(tri)==tri);check(kotlin.math.hypot(6.0,8.0)==10.0)}
        listOf("rectangular prism" to GeometryExamples.prism(),"cube" to GeometryExamples.prism(cube=true),"triangular prism" to GeometryExamples.prism(true),"pyramid" to GeometryExamples.pyramid(),"triangular pyramid" to GeometryExamples.pyramid(3),"cylinder" to GeometryExamples.cylinder(),"frustum" to GeometryExamples.cylinder(15.0),"cone" to GeometryExamples.cone(),"sphere" to GeometryExamples.sphere(),"circle/chord" to GeometryExamples.circle(),"icosahedron" to GeometryExamples.icosahedron()).forEach{(name,scene)->test("validated local $name projection"){GeometryValidation.validate(scene)}}
        test("prism has 12 edges and dashed hidden edges"){val e=GeometryExamples.prism().objects.filterIsInstance<GeometryObject.Edge>();check(e.size==12&&e.any{it.kind=="hidden_edge"})}
        test("icosahedron topology 12 vertices 30 edges"){val s=GeometryExamples.icosahedron();check(s.objects.filterIsInstance<GeometryObject.Point>().size==12);check(s.objects.filterIsInstance<GeometryObject.Edge>().size==30)}
        test("cylinder rear arc dashed"){check(GeometryExamples.cylinder().objects.filterIsInstance<GeometryObject.Arc>().any{it.dashed})}
        test("undefined point reference rejected"){rejects{GeometryValidation.validate(tri.copy(objects=tri.objects+GeometryObject.Edge("bad","segment","A","missing")))}}
        test("nonfinite coordinate rejected"){rejects{GeometryValidation.validate(tri.copy(objects=tri.objects+GeometryObject.Point("N",Double.NaN,0.0)))}}
        test("outside coordinate rejected"){rejects{GeometryValidation.validate(tri.copy(objects=tri.objects+GeometryObject.Point("N",101.0,0.0)))}}
        test("empty scene rejected"){rejects{GeometryValidation.validate(tri.copy(objects=emptyList()))}}
        test("duplicate IDs rejected"){rejects{GeometryValidation.validate(tri.copy(objects=tri.objects+tri.objects.first()))}}
        test("complexity limit enforced"){rejects{GeometryValidation.validate(tri.copy(objects=(0..160).map{GeometryObject.Point("P$it",1.0,1.0)}))}}
        test("false right angle rejected"){rejects{GeometryValidation.validate(tri.copy(objects=tri.objects+GeometryObject.Angle("falseAngle","A","B","C",null,true)))}}
        test("long labels rejected"){rejects{GeometryValidation.validate(tri.copy(objects=tri.objects+GeometryObject.Label("L","label","A","x".repeat(49))))}}
        test("circle outside viewport rejected"){rejects{GeometryValidation.validate(tri.copy(objects=tri.objects+GeometryObject.Circle("O","A",100.0)))}}
        test("false equality marks rejected"){rejects{GeometryValidation.validate(tri.copy(objects=tri.objects+listOf(GeometryObject.Mark("m1","equal_mark","AB",1),GeometryObject.Mark("m2","equal_mark","BC",1))))}}
        test("false parallel constraint rejected"){rejects{GeometryValidation.validate(tri.copy(constraints=listOf(GeometryConstraint("parallel","AB","BC",null,"given"))))}}
        test("uniform transform preserves aspect and padding"){val t=DiagramTransform.fit(tri,640.0,360.0);check(t.scale==3.04);val(a,b)=t.map(100.0,100.0);check(a<=612&&b<=332)}
        test("labels move away from occupied position"){val first=DiagramLabels.place(100.0,100.0,20.0,20.0,300.0,200.0,emptyList());val second=DiagramLabels.place(100.0,100.0,20.0,20.0,300.0,200.0,listOf(first));check(first.overlap(second)==0.0)}
        test("long labels bounded within viewport"){val b=DiagramLabels.place(600.0,0.0,900.0,30.0,640.0,360.0,emptyList());check(b.x>=0&&b.x+b.width<=640&&b.y>=0&&b.y+b.height<=360)}
        test("valid structured Kazakh response"){check(MathContract.parse(fixture().toString()).questions.single().language=="kk")}
        test("all three languages and multiple questions"){val r=fixture();val qs=r.getAsJsonArray("questions");listOf("ru","en").forEach{lang->qs.add(question(fixture()).apply{addProperty("language",lang)})};check(MathContract.parse(r.toString()).questions.size==3)}
        test("null diagram valid"){check(MathContract.parse(fixture().toString()).questions.single().scene==null)}
        test("valid declarative triangle parsed"){val r=fixture();question(r).add("diagram",sceneJson());check(MathContract.parse(r.toString()).questions.single().scene!=null)}
        test("invalid geometry omitted with warning"){val r=fixture();val s=sceneJson();s.getAsJsonArray("objects")[0].asJsonObject.addProperty("x",-1);question(r).add("diagram",s);val q=MathContract.parse(r.toString()).questions.single();check(q.scene==null&&q.warnings.isNotEmpty())}
        test("unknown geometry fields rejected"){val r=fixture();question(r).add("diagram",sceneJson().apply{addProperty("script","x")});rejects{MathContract.parse(r.toString())}}
        test("missing field rejected"){val r=fixture();question(r).remove("find");rejects{MathContract.parse(r.toString())}}
        test("unknown response field rejected"){val r=fixture();r.addProperty("extra",true);rejects{MathContract.parse(r.toString())}}
        test("malformed JSON rejected"){rejects{MathContract.parse("{broken")}}
        test("duplicate JSON field rejected"){rejects{MathContract.parse(fixture().toString().replace("\"schema_version\":1","\"schema_version\":1,\"schema_version\":1"))}}
        test("trailing JSON rejected"){rejects{MathContract.parse(fixture().toString()+" {}")}}
        test("unsupported schema version rejected"){val r=fixture();r.addProperty("schema_version",2);rejects{MathContract.parse(r.toString())}}
        test("unsupported subject rejected"){val r=fixture();r.addProperty("subject","chemistry");rejects{MathContract.parse(r.toString())}}
        test("multiple sequential steps"){val r=fixture();val steps=question(r).getAsJsonArray("steps");steps.add(steps[0].deepCopy().asJsonObject.apply{addProperty("id",2)});check(MathContract.parse(r.toString()).questions.single().steps.size==2)}
        test("out of order step rejected"){val r=fixture();question(r).getAsJsonArray("steps")[0].asJsonObject.addProperty("id",2);rejects{MathContract.parse(r.toString())}}
        test("unreadable photo requires explicit warning"){val r=fixture();question(r).apply{addProperty("readability","unreadable");addProperty("final_answer_latex","");addProperty("final_answer_text","")};rejects{MathContract.parse(r.toString())};question(r).getAsJsonArray("warnings").add("Angle label unreadable; retake photo.");check(MathContract.parse(r.toString()).questions.single().readability=="unreadable")}
        test("script and TeX injection rejected"){listOf("<script>alert(1)</script>","\\href{x}{y}").forEach{bad->val r=fixture();question(r).addProperty("final_answer_latex",bad);rejects{MathContract.parse(r.toString())}}}
        test("unsupported LaTeX retains readable answer with warning"){val r=fixture();question(r).addProperty("final_answer_latex","\\unsupported{x}");check(MathContract.parse(r.toString()).questions.single().warnings.isNotEmpty())}
        test("saved structured result roundtrip"){val json=fixture().toString();check(MathSavedResult.decode(MathSavedResult.encode(json))==MathContract.parse(json))}
        test("legacy nonmath result unchanged"){check(MathSavedResult.decode("An ordinary history answer")==null)}
        test("all structured objects closed and all keys required"){fun visit(e:JsonElement){if(e.isJsonObject){val o=e.asJsonObject;if(o.get("type")?.takeIf{it.isJsonPrimitive}?.asString=="object"){check(!o["additionalProperties"].asBoolean);check(o.getAsJsonArray("required").map{it.asString}.toSet()==o.getAsJsonObject("properties").keySet())};o.entrySet().forEach{visit(it.value)}}else if(e.isJsonArray)e.asJsonArray.forEach{visit(it)}};visit(MathContract.schema())}
        test("math request strict format, photos, specialized prompt"){val s=StringBuilder();ResponsesProtocol.writeImages("gpt-6.2-sol",2,{byteArrayOf(-1,-40,-1,-39)},LearningSubject.GEOMETRY){s.append(it)};val r=JsonParser.parseString(s.toString()).asJsonObject;check(r.getAsJsonObject("text").getAsJsonObject("format")["strict"].asBoolean);check(s.contains("GEOMETRY specialization"));check(Regex("data:image/jpeg;base64,").findAll(s).count()==2)}
        test("general subject keeps original text contract"){val s=StringBuilder();ResponsesProtocol.writeImages("gpt-6.2-sol",1,{byteArrayOf(-1,-40,-1,-39)}){s.append(it)};check(!JsonParser.parseString(s.toString()).asJsonObject.getAsJsonObject("text").has("format"))}
        test("one navigation input selects exactly one item"){val n=MathNavigation();n.move(1);check(n.selected==1);n.activate(MathDemo.document);check(n.tab==MathAction.STEPS);n.move(-1);check(n.selected==0&&n.tab==MathAction.STEPS)}
        test("step navigation bounds and reversible tabs"){val n=MathNavigation();n.move(MathAction.NEXT.ordinal);repeat(30){n.activate(MathDemo.document)};check(n.step==MathDemo.document.questions.first().steps.lastIndex);n.move(-1);repeat(30){n.activate(MathDemo.document)};check(n.step==0);n.move(MathAction.DIAGRAM.ordinal-n.selected);n.activate(MathDemo.document);check(n.tab==MathAction.DIAGRAM)}
        test("static assets only"){check(MathAssetPolicy.allowed("https://math.visionnative.invalid/vendor/fonts/KaTeX_Main-Regular.woff2","GET")!=null);listOf("https://evil.invalid/index.html","file:///index.html","https://math.visionnative.invalid/../secret","https://math.visionnative.invalid/%2e%2e/secret","https://math.visionnative.invalid:444/index.html","https://user@math.visionnative.invalid/index.html","https://math.visionnative.invalid/index.html?x=1").forEach{check(MathAssetPolicy.allowed(it,"GET")==null)};check(MathAssetPolicy.allowed("https://math.visionnative.invalid/index.html","POST")==null)}
        test("actual usage and cached tokens parsed"){val body="""{"id":"resp_fixture","object":"response","status":"completed","model":"gpt-6.2-sol","output":[{"type":"message","role":"assistant","content":[{"type":"output_text","text":"OK"}]}],"usage":{"input_tokens":1000,"output_tokens":100,"total_tokens":1100,"input_tokens_details":{"cached_tokens":200}}}""";val u=ResponsesProtocol.parse(body,200).usage!!;check(u.input==1000&&u.cachedInput==200);check(kotlin.math.abs(MathUsage.estimate(u)!!-.00262)<1e-10);check(ResponsesProtocol.parse(body.replace("200}","200.5}"),200).usage?.cachedInput==null)}
        test("unknown usage does not invent metrics"){check(MathUsage.display(null).contains("unavailable"));check(MathUsage.estimate(com.visionnative.glasses.ai.ApiUsage(1000,100,1100,0,"unknown"))==null)}
        test("missing cache tokens produces no fabricated price"){check(MathUsage.estimate(com.visionnative.glasses.ai.ApiUsage(1000,100,1100,null,"gpt-6.2-sol"))==null)}
        test("math result cannot skip manual upload confirmation"){val m=com.visionnative.glasses.model.StateMachine(com.visionnative.glasses.model.Screen.MATH_RESULT);check(!m.move(com.visionnative.glasses.model.Screen.ANALYZING));check(m.move(com.visionnative.glasses.model.Screen.ANALYSIS_CONFIRMATION))}
        test("math result can return to photos or retake"){for(next in listOf(com.visionnative.glasses.model.Screen.PHOTO_GALLERY,com.visionnative.glasses.model.Screen.CAMERA_OPENING)){check(com.visionnative.glasses.model.StateMachine(com.visionnative.glasses.model.Screen.MATH_RESULT).move(next))}}
        println("$count mathematics/geometry checks passed (local fixtures, not live API or hardware)")
    }
}
