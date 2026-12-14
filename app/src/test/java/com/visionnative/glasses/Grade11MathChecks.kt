package com.visionnative.glasses

import com.visionnative.glasses.geometry.*
import com.visionnative.glasses.math.*
import kotlin.math.*

/** Grade 11 term 2: polyhedra, solids of revolution, nets and function graphs (calculus II). */
object Grade11MathChecks {
    private var count=0
    private fun test(name:String,body:()->Unit){body();count++;println("PASS grade11: $name")}
    private fun near(a:Double,b:Double)=abs(a-b)<=1e-6*max(1.0,abs(b))
    private fun build(t:String,vararg p:Pair<String,String>,lang:String="ru"):Construction{
        val c=GeometryRequests.resolve(t,p.toList(),lang)
        GeometryValidation.validate(c.scene)
        check(c.steps.isNotEmpty()){"$t has no drawing steps"}
        c.steps.indices.forEach{GeometryValidation.validate(DrawSteps.reveal(c.scene,c.steps,it))}
        return c
    }
    @JvmStatic fun main(args:Array<String>){
        test("school notation parses into the right function"){
            fun v(s:String,x:Double)=RealFunction.parse(s)!!(x)
            check(near(v("x^3-3x^2+1",2.0),-3.0)); check(near(v("f(x) = 2x+8/x",2.0),8.0)); check(near(v("y=\\frac{x^2}{4}-2\\sqrt{x}",4.0),0.0))
            check(near(v("x³ − 3x",2.0),2.0)); check(near(v("-x^2+4x",1.0),3.0)); check(near(v("x^{-2}",2.0),0.25)); check(near(v("\\sqrt[3]{x}",-8.0),-2.0))
            check(near(v("sin 2x",PI/4),1.0)); check(near(v("x·e^x",0.0),0.0)); check(near(v("2x^{\\frac{3}{2}}",4.0),16.0)); check(near(v("x^(2/3)",-8.0),4.0))
            check(near(v("(x-1)(x+2)",3.0),10.0)); check(near(v("3,5x",2.0),7.0)); check(near(v("\\frac{1}{3}x^3-x",3.0),6.0))
            check(RealFunction.parse("2+3")==null&&RealFunction.parse("x+")==null&&RealFunction.parse("import x")==null)
        }
        test("cubic graph: exact extrema, intercept and answer check"){
            val c=build("function_graph","f" to "x^3-3x^2+1")
            check(near(c.derived.getValue("x_max"),0.0)&&near(c.derived.getValue("y_max"),1.0)&&near(c.derived.getValue("x_min"),2.0)&&near(c.derived.getValue("y_min"),-3.0))
            val labels=c.scene.objects.filterIsInstance<GeometryObject.Label>().map{it.text}
            check("max(0;1)" in labels&&"min(2;−3)" in labels){labels.toString()}
            check(c.scene.objects.any{it is GeometryObject.Curve}&&c.scene.objects.any{it is GeometryObject.Axes})
            check(AnswerCheck.compare(c.derived,"x_max = 0, y_max = 1, x_min = 2, y_min = −3").all{it.startsWith("LOCAL CHECK ✓")})
        }
        test("greatest and least value on a segment use the ends and inner critical points"){
            val c=build("function_graph","f" to "x^3-3x^2+1","a" to "-1","b" to "4")
            check(near(c.derived.getValue("max"),17.0)&&near(c.derived.getValue("min"),-3.0))
            check(c.scene.objects.filterIsInstance<GeometryObject.Curve>().any{it.dashed})
        }
        test("a pole is not reported as an extremum; x + 4/x has max at −2 and min at 2"){
            val c=build("function_graph","f" to "x+4/x")
            check(near(c.derived.getValue("x_max"),-2.0)&&near(c.derived.getValue("y_max"),-4.0)&&near(c.derived.getValue("x_min"),2.0)&&near(c.derived.getValue("y_min"),4.0))
            check(c.scene.objects.count{it is GeometryObject.Curve}>=2)
        }
        test("corner minimum where f′ is undefined (|x − 1|)"){
            val c=build("function_graph","f" to "|x-1|")
            check(near(c.derived.getValue("x_min"),1.0)&&near(c.derived.getValue("y_min"),0.0))
        }
        test("quartic with two minima keeps both points without a single-valued claim"){
            val c=build("function_graph","f" to "x^4-2x^2")
            check(c.derived["x_min"]==null&&near(c.derived.getValue("x_max"),0.0))
            check(c.scene.objects.filterIsInstance<GeometryObject.Label>().count{it.text.startsWith("min")}==2)
        }
        test("regular hexagonal prism areas"){
            val c=build("regular_prism","sides" to "6","base_side" to "2","height" to "5")
            check(near(c.derived.getValue("S_base"),6*sqrt(3.0))&&near(c.derived.getValue("S_lat"),60.0)&&near(c.derived.getValue("S"),60+12*sqrt(3.0))&&near(c.derived.getValue("edges"),18.0)&&c.derived["V"]!=12.0)
        }
        test("regular truncated pyramid from apothem"){
            val c=build("regular_frustum","sides" to "4","base_side" to "6","top_side" to "2","apothem" to "5")
            check(near(c.derived.getValue("h"),sqrt(21.0))&&near(c.derived.getValue("S_lat"),80.0)&&near(c.derived.getValue("S"),120.0))
            check(near(c.derived.getValue("V"),sqrt(21.0)/3*(36+4+12)))
            check(AnswerCheck.compare(c.derived,"S_bok = 80 см²").single().startsWith("LOCAL CHECK ✓"))
        }
        test("triangular truncated pyramid from height"){
            val c=build("regular_frustum","sides" to "3","base_side" to "6","top_side" to "3","height" to "2",lang="kk")
            val di=(6-3)/(2*tan(PI/3));check(near(c.derived.getValue("apothem"),sqrt(4+di*di)))
        }
        test("truncated cone areas and volume"){
            val c=build("cone_frustum","radius" to "5","top_radius" to "2","height" to "4")
            check(near(c.derived.getValue("l"),5.0)&&near(c.derived.getValue("S_lat"),35*PI)&&near(c.derived.getValue("S"),64*PI)&&near(c.derived.getValue("V"),52*PI))
        }
        test("cone net: sector angle 360·r/l"){
            val c=build("cone_net","radius" to "3","slant" to "5")
            check(near(c.derived.getValue("α"),216.0)&&near(c.derived.getValue("S_lat"),15*PI))
            check(AnswerCheck.compare(c.derived,"α = 216°").single().startsWith("LOCAL CHECK ✓"))
            check(near(build("cone_net","radius" to "6","height" to "8").derived.getValue("α"),216.0))
        }
        test("cylinder net rectangle 2πr × h"){
            val c=build("cylinder_net","radius" to "2","height" to "5")
            check(near(c.derived.getValue("C"),4*PI)&&near(c.derived.getValue("S"),28*PI))
        }
        test("truncated cone net: annular sector"){
            val c=build("cone_frustum_net","radius" to "6","top_radius" to "3","slant" to "5")
            check(near(c.derived.getValue("L"),10.0)&&near(c.derived.getValue("α"),216.0))
        }
        test("box net and regular prism net"){
            check(near(build("prism_net","length" to "3","width" to "4","height" to "5").derived.getValue("S"),94.0))
            val t=build("prism_net","sides" to "3","base_side" to "4","height" to "10");check(near(t.derived.getValue("S"),120+8*sqrt(3.0)))
            check(near(build("prism_net","sides" to "6","base_side" to "2","height" to "3").derived.getValue("S_lat"),36.0))
        }
        test("pyramid net from height"){
            val c=build("pyramid_net","sides" to "4","base_side" to "6","height" to "4")
            check(near(c.derived.getValue("m"),5.0)&&near(c.derived.getValue("S_lat"),60.0)&&near(c.derived.getValue("S"),96.0))
            build("pyramid_net","sides" to "3","base_side" to "6","apothem" to "5",lang="en")
        }
        test("impossible or missing values are refused, truncated cone without sizes is an honest schematic"){
            for((t,p) in listOf("regular_frustum" to listOf("sides" to "4","base_side" to "2","top_side" to "4","height" to "3"),"cone_net" to listOf("radius" to "5","slant" to "3"),"cone_frustum" to listOf("radius" to "2","top_radius" to "5","height" to "1"),"function_graph" to listOf("f" to "2+2")))
                check(runCatching{GeometryRequests.resolve(t,p,"ru")}.exceptionOrNull() is ConstructionError){t}
            val s=GeometryRequests.resolve("cone_frustum",emptyList(),"ru");check(s.derived.isEmpty()&&s.scene.approximate)
        }
        test("new templates are offered in the strict schema"){
            val schema=MathContract.schema().toString()
            listOf("function_graph","regular_frustum","cone_frustum","cone_net","cylinder_net","prism_net","pyramid_net","regular_prism","cone_frustum_net").forEach{check(schema.contains("\"$it\"")){it}}
        }
        test("one prompt for a mixed paper: algebra, calculus and solids rules for both subjects"){
            check(MathPrompts.forSubject(LearningSubject.MATHEMATICS)==MathPrompts.forSubject(LearningSubject.GEOMETRY))
            val m=MathPrompts.mathematics
            listOf("TEST PAPERS","Mark allocation","second derivative","Critical points","f''(x₀) > 0 → minimum","square brackets","Greatest and least value","optimisation","antiderivative","M(x₀; y₀)","vertices − edges + faces = 2","truncated pyramid","S_lat = π(R + r)l","360°\\cdot r","annular sector","кризистік нүкте","жазба","усечённый конус","function_graph").forEach{check(m.contains(it)){it}}
            check(!MathPrompts.physics.contains("function_graph"))
        }
        test("offline mixed test sample: every formula renders, every construction checks out"){
            val d=MathDemo.term2;check(d.questions.size==14)
            d.questions.forEach{q->(q.steps.map{it.latex}+q.finalLatex+q.essentialLatex).filter{it.isNotBlank()}.forEach{f->check(TexSafety.supported(f)){"unsupported: $f"}}
                check(q.finalText.isNotBlank()&&q.steps.isNotEmpty())
                q.scene?.let{GeometryValidation.validate(it);check(q.drawSteps.isNotEmpty())}
                check(q.checks.none{it.startsWith("⚠")}){"${q.number}: ${q.checks}"}
            }
            check(d.questions.count{it.scene!=null}==9&&d.questions.sumOf{it.checks.size}>=12){d.questions.map{it.number to it.checks}.toString()}
            check(d.questions.any{it.language=="kk"})
        }
        println("Grade 11 mathematics checks passed: $count")
    }
}
