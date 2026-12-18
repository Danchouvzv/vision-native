package com.visionnative.glasses

import com.google.gson.*
import com.visionnative.glasses.geometry.*
import com.visionnative.glasses.math.*
import com.visionnative.glasses.ai.*
import com.visionnative.glasses.model.*

/** Deterministic topology + actual response-parser code. No camera, microphone, live API or Android Canvas claim. */
object StereometryChecks {
    private var count=0
    private fun test(name:String,body:()->Unit){body();count++;println("PASS stereometry: $name")}
    private fun request(template:String,params:List<Pair<String,String>>)=JsonObject().apply{
        addProperty("template",template);add("parameters",JsonArray().apply{params.forEach{(k,v)->add(JsonObject().apply{addProperty("name",k);addProperty("value",v)})}})
    }
    @JvmStatic fun main(args:Array<String>){
        for(kind in SolidSchematics.supported)test("$kind missing dimensions yields honest unscaled diagram"){
            val params=if(kind in setOf("regular_pyramid","pyramid","prism","truncated_pyramid"))listOf("sides" to "4")else emptyList()
            val built=GeometryRequests.resolve(kind,params,"ru")
            check(built.derived.isEmpty()&&built.scene.approximate&&built.notes.any{it.contains("МАСШТАБА")})
            GeometryValidation.validate(built.scene)
            check(built.scene.objects.filterIsInstance<GeometryObject.Point>().all{it.label==null})
            check(built.scene.objects.none{it is GeometryObject.Label||it is GeometryObject.Angle||it is GeometryObject.Mark})
            check(built.steps.isNotEmpty());built.steps.indices.forEach{GeometryValidation.validate(DrawSteps.reveal(built.scene,built.steps,it))}
        }
        test("prism topology is eight vertices and twelve edges with hidden rear edges"){
            val scene=SolidSchematics.build("rectangular_prism",emptyList(),"en").scene
            check(scene.objects.filterIsInstance<GeometryObject.Point>().size==8)
            val edges=scene.objects.filterIsInstance<GeometryObject.Edge>();check(edges.size==12&&edges.count{it.kind=="hidden_edge"}==3)
        }
        test("pyramid topology is five vertices and eight edges"){
            val scene=SolidSchematics.build("regular_pyramid",listOf("sides" to "4"),"ru").scene
            check(scene.objects.filterIsInstance<GeometryObject.Point>().size==5&&scene.objects.filterIsInstance<GeometryObject.Edge>().size==8)
        }
        test("cylinder shows front solid base and dashed rear base"){
            val arcs=SolidSchematics.build("cylinder",emptyList(),"en").scene.objects.filterIsInstance<GeometryObject.Arc>()
            check(arcs.any{it.dashed&&it.sweep==180.0}&&arcs.any{!it.dashed&&it.sweep==360.0})
        }
        test("explicit visible vertex labels preserved, absent upper labels never fabricated"){
            val scene=SolidSchematics.build("rectangular_prism",listOf("vertices" to "K,L,M,N"),"ru").scene
            check(scene.objects.filterIsInstance<GeometryObject.Point>().mapNotNull{it.label}.toSet()==setOf("K","L","M","N"))
        }
        test("unknown pyramid side count does not guess triangular or quadrilateral base"){
            try{GeometryRequests.resolve("regular_pyramid",emptyList(),"ru");error("guessed base")}catch(e:ConstructionError){check(e.reason=="MISSING:sides")}
        }
        test("fractional side count rejected"){
            try{SolidSchematics.build("regular_pyramid",listOf("sides" to "3.5"),"ru");error("accepted fractional side count")}catch(_:ConstructionError){}
        }
        test("contradictory data never repaired by a generic schematic"){
            try{GeometryRequests.resolve("cylinder",listOf("radius" to "4","height" to "4","axial_diagonal" to "9"),"ru");error("hid contradiction")}catch(e:ConstructionError){check(e.reason.startsWith("INCONSISTENT"))}
        }
        test("missing dimensions cannot hide a negative supplied length"){
            try{GeometryRequests.resolve("rectangular_prism",listOf("height" to "-2"),"ru");error("accepted negative length")}catch(e:ConstructionError){check(e.reason.startsWith("NOT_POSITIVE"))}
        }
        test("duplicate schematic parameters rejected"){
            try{SolidSchematics.build("cylinder",listOf("height" to "4","height" to "6"),"ru");error("accepted duplicate parameter")}catch(e:ConstructionError){check(e.reason=="DUPLICATE_PARAMETER")}
        }
        test("fully dimensioned pyramid retains exact derived lengths"){
            val c=GeometryRequests.resolve("regular_pyramid",listOf("sides" to "3","base_side" to "6","height" to "2"),"ru")
            check(kotlin.math.abs(c.derived.getValue("SA")-4)<1e-9)
        }
        for(kind in listOf("rectangular_prism","regular_pyramid","cylinder"))test("$kind traverses structured answer and persistence with incomplete dimensions"){
            val root=MathChecks.fixture();val q=root.getAsJsonArray("questions")[0].asJsonObject
            q.add("diagram",JsonNull.INSTANCE);q.add("construction",request(kind,if(kind in setOf("regular_pyramid","pyramid","prism"))listOf("sides" to "4")else emptyList()))
            val prepared=AnalysisRecovery.prepare(AiReply("resp_test",root.toString()),LearningSubject.GEOMETRY)
            val restored=MathSavedResult.decode(prepared.saved)!!;val question=restored.questions.single()
            check(question.scene!=null&&question.drawSteps.isNotEmpty()&&question.finalText=="AC = 10 см"&&question.checks.isEmpty())
            check(question.warnings.contains(question.scene!!.description))
        }
        test("four dedicated local demo figures are valid and visibly marked as demos"){
            val docs=MathDemo.stereometry.questions;check(docs.size==4)
            check(docs.map{it.template}.toSet()==setOf("rectangular_prism","regular_pyramid","cylinder","right_triangular_prism"))
            docs.forEach{check(it.warnings.contains("LOCAL OFFLINE DEMO — NOT AI"));GeometryValidation.validate(it.scene!!)}
        }
        test("received response remains byte-for-byte reproducible after receipt codec"){
            val body=MathChecks.fixture().toString();val r=MathReceipt(listOf("photo_a","photo_b"),LearningSubject.GEOMETRY,"gpt-6.2-sol",AiReply("resp_fixture",body))
            val restored=MathReceiptCodec.decode(MathReceiptCodec.encode(r));check(restored==r&&restored.matches(listOf("photo_a","photo_b")))
            check(!restored.matches(listOf("photo_b","photo_a"))&&!restored.matches(listOf("new_photo")))
        }
        test("even malformed paid answer survives for later offline investigation"){
            val r=MathReceipt(listOf("photo_a"),LearningSubject.GEOMETRY,"gpt-6.2-sol",AiReply("resp_fixture","{broken"))
            check(MathReceiptCodec.decode(MathReceiptCodec.encode(r)).reply.answer=="{broken")
        }
        test("receipt limits and unrelated subjects rejected"){
            val r=MathReceipt(listOf("photo_a"),LearningSubject.GEOMETRY,"gpt-6.2-sol",AiReply("resp_fixture","answer"))
            for(bad in listOf(r.copy(subject=LearningSubject.ENGLISH),r.copy(photoIds=emptyList()),r.copy(photoIds=listOf("a","a")),r.copy(reply=r.reply.copy(answer="x".repeat(200001))))){
                try{MathReceiptCodec.encode(bad);error("accepted invalid receipt")}catch(_:IllegalArgumentException){}
            }
        }
        test("local replay can open a result but cannot start an unconfirmed AI request"){
            val machine=StateMachine(Screen.ANALYSIS_ERROR);check(!machine.move(Screen.ANALYZING));check(machine.move(Screen.MATH_RESULT))
        }
        test("native geometry order opens DIAGRAM before the solution"){
            val doc=MathDemo.stereometry;val n=MathNavigation(0,doc)
            check(n.tab==MathAction.DIAGRAM&&n.selectedAction==MathAction.DIAGRAM)
            check(n.actions.take(3)==listOf(MathAction.DIAGRAM,MathAction.STEPS,MathAction.ANSWER))
        }
        test("one forward swipe selects steps and one tap opens them"){
            val doc=MathDemo.stereometry;val n=MathNavigation(0,doc);n.move(1)
            check(n.selectedAction==MathAction.STEPS&&n.tab==MathAction.DIAGRAM)
            check(n.activate(doc)==MathAction.STEPS&&n.tab==MathAction.STEPS&&n.step==0)
        }
        test("one backward swipe reversibly returns to same diagram"){
            val doc=MathDemo.stereometry;val n=MathNavigation(0,doc);n.move(1);n.activate(doc);n.move(-1);n.activate(doc)
            check(n.tab==MathAction.DIAGRAM&&n.question==0&&doc.questions[0].scene!=null)
        }
        test("next question starts with its own diagram and resets solution step"){
            val doc=MathDemo.stereometry;val n=MathNavigation(0,doc)
            n.move(n.actions.indexOf(MathAction.QUESTION_NEXT));n.activate(doc)
            check(n.question==1&&n.tab==MathAction.DIAGRAM&&n.step==0&&n.drawStep==0)
        }
        test("algebra without geometry still opens a real answer"){
            val doc=MathDocument(listOf(MathDemo.document.questions.first()));val n=MathNavigation(0,doc)
            check(n.tab==MathAction.ANSWER&&n.selectedAction==MathAction.ANSWER)
        }
        test("revised diagram fallback also opens before explanation"){
            val doc=MathDocument(listOf(MathDemo.document.questions.first()));val n=MathNavigation(0,doc,true)
            check(n.tab==MathAction.DIAGRAM)
        }
        test("declarative conical frustum has visible outline and dashed hidden base"){
            val c=GeometryRequests.resolve("conical_frustum",emptyList(),"ru")
            check(c.scene.approximate&&c.derived.isEmpty())
            check(c.scene.objects.filterIsInstance<GeometryObject.Arc>().count{it.dashed}==1)
        }
        test("ordinary pyramid does not assert regularity or right angles"){
            val c=GeometryRequests.resolve("pyramid",listOf("sides" to "3"),"ru")
            check(c.derived.isEmpty()&&c.scene.constraints.isEmpty()&&c.scene.objects.none{it is GeometryObject.Angle||it is GeometryObject.Mark})
        }
        test("known base labels bind actual step highlights to schematic edges"){
            val c=GeometryRequests.resolve("prism",listOf("sides" to "4","vertices" to "K,L,M,N"),"ru")
            val id=c.aliases.getValue("KL");check(c.scene.objects.any{it is GeometryObject.Edge&&it.id==id})
        }
        test("unknown general prism topology is never guessed"){
            try{GeometryRequests.resolve("prism",emptyList(),"ru");error("invented base")}catch(e:ConstructionError){check(e.reason=="MISSING:sides")}
        }
        test("schema contains declarative schematic templates"){
            val schema=MathContract.schema().toString()
            for(kind in listOf("prism","pyramid","triangular_prism","conical_frustum"))check(schema.contains("\"$kind\""))
        }
        test("ordinary prism passes entire response parsing and saved diagram restoration"){
            val root=MathChecks.fixture();val q=root.getAsJsonArray("questions")[0].asJsonObject
            q.add("construction",request("prism",listOf("sides" to "4","vertices" to "K,L,M,N")))
            val p=AnalysisRecovery.prepare(AiReply("resp_fixture",root.toString()),LearningSubject.GEOMETRY)
            val doc=MathSavedResult.decode(p.saved)!!;check(doc.questions.single().scene!=null)
            check(MathNavigation(0,doc).tab==MathAction.DIAGRAM)
        }
        println("$count stereometry checks passed (local fixtures, no hardware or live API)")
    }
}
