package com.visionnative.glasses.math

import com.visionnative.glasses.geometry.AnswerCheck
import com.visionnative.glasses.geometry.GeometryConstructions
import com.visionnative.glasses.geometry.GeometryExamples

object MathDemo {
    /** Local display qualification, explicitly sample dimensions; never used for an analyzed photo. */
    val stereometry:MathDocument by lazy {
        val shapes=listOf(
            Triple("ПРИЗМА", "rectangular_prism", listOf("length" to "6","width" to "4","height" to "8")),
            Triple("ПИРАМИДА", "regular_pyramid", listOf("sides" to "4","base_side" to "6","height" to "8")),
            Triple("ЦИЛИНДР", "cylinder", listOf("radius" to "3","height" to "7")),
            Triple("ТРЕУГОЛЬНАЯ ПРИЗМА", "right_triangular_prism", listOf("side" to "6","height" to "8"))
        )
        MathDocument(shapes.mapIndexed{i,(title,template,parameters)->
            val c=GeometryConstructions.build(template,parameters,"ru")
            MathQuestion("DEMO${i+1}","ru","stereometry","Локальная проверка изображения. Это учебный образец, не решение фотографии.",emptyList(),"Проверка экрана",emptyList(),"",title,"",c.scene,listOf("LOCAL OFFLINE DEMO — NOT AI"),"readable",c.steps,emptyList(),template)
        })
    }

    /** Demo question drawn by the deterministic construction engine; the local cross-check is shown like for AI answers. */
    private fun geo(number:String,lang:String,statement:String,givens:List<String>,find:String,steps:List<MathStep>,finalLatex:String,finalText:String,essential:String,template:String,vararg params:Pair<String,String>):MathQuestion{
        val c=GeometryConstructions.build(template,params.toList(),lang)
        return MathQuestion(number,lang,"geometry",statement,givens,find,steps,finalLatex,finalText,essential,c.scene,listOf("Local demo — not AI output"),"readable",c.steps,AnswerCheck.compare(c.derived,finalText),template)
    }
    val formulaExamples=listOf("x^2+y^2=r^2","\\sqrt{a^2+b^2}","\\frac{a+b}{c+d}","\\sin^2(x)+\\cos^2(x)=1","\\int_0^1 x^2\\,dx","S=\\pi r(r+l)","V=\\frac{1}{3}\\pi r^2h","\\angle ABC=60^\\circ","\\frac{-b\\pm\\sqrt{b^2-4ac}}{2a}","\\sqrt[3]{\\frac{1+\\sqrt{x}}{2}}","\\begin{aligned}x+2&=5\\\\x&=3\\end{aligned}","\\sum_{k=1}^n k=\\frac{n(n+1)}{2}")
    val document by lazy {
        MathDocument(listOf(
            MathQuestion("DEMO","en","typesetting","LOCAL RENDERER DEMO. Independent formula examples; not a photographed assignment or an AI answer.",emptyList(),"Preview offline typesetting",formulaExamples.mapIndexed { i,f->MathStep(i+1,"Local typesetting example ${i+1}",f,emptyList()) },formulaExamples[8],"Quadratic formula","",null,listOf("Local demo — not AI output"),"readable"),
            MathQuestion("1","kk","geometry","ABC тікбұрышты үшбұрышы: бұрыш B = 90°. AB = 6 см, BC = 8 см. AC табыңыз.",listOf("AB = 6 см","BC = 8 см","∠B = 90°"),"AC",listOf(MathStep(1,"Пифагор теоремасын қолданамыз.","AC^2=AB^2+BC^2",listOf("AB","BC","AC")),MathStep(2,"Мәндерді қойып, квадрат түбірін табамыз.","AC=\\sqrt{6^2+8^2}=10",listOf("AC"))),"AC=10\\text{ см}","AC = 10 см","c^2=a^2+b^2",GeometryExamples.triangle(),listOf("Local demo — not AI output"),"readable"),
            MathQuestion("2","en","geometry","Local rectangular-prism schematic; symbols are generic, no measurements were recognized.",emptyList(),"Volume formula",listOf(MathStep(1,"Base area times perpendicular height.","V=S_{base}h=abc",emptyList())),"V=abc","V = a × b × c","S_{base}=ab",GeometryExamples.prism(),listOf("Local demo — not AI output"),"readable"),
            MathQuestion("3","ru","geometry","Локальная схема пирамиды. Числовые размеры не заданы.",emptyList(),"Формула объема",listOf(MathStep(1,"Используем площадь основания и перпендикулярную высоту.","V=\\frac{1}{3}S_{base}h",emptyList())),"V=\\frac{1}{3}S_{base}h","V = S основания × h / 3","",GeometryExamples.pyramid(),listOf("Local demo — not AI output"),"readable"),
            MathQuestion("4","en","geometry","Local cylinder schematic. No numerical dimensions are given.",emptyList(),"Volume formula",listOf(MathStep(1,"Multiply the circular base area by height.","V=\\pi r^2h",emptyList())),"V=\\pi r^2h","V = πr²h","S_{base}=\\pi r^2",GeometryExamples.cylinder(),listOf("Local demo — not AI output"),"readable"),
            // Worksheet cases: exact local constructions; steps and answers are fixed local text, not AI output.
            geo("W1","ru","Правильный икосаэдр имеет 20 граней — правильных треугольников. Ребро 4 см. Найдите площадь поверхности.",listOf("a = 4 см","20 граней"),"S",listOf(
                MathStep(1,"Площадь одной грани — правильного треугольника.","S_1=\\frac{\\sqrt{3}}{4}a^2=\\frac{\\sqrt{3}}{4}\\cdot 4^2=4\\sqrt{3}",emptyList()),
                MathStep(2,"Граней 20.","S=20\\cdot 4\\sqrt{3}=80\\sqrt{3}",emptyList())),"S=80\\sqrt{3}\\text{ см}^2","S = 80√3 см²","S=20\\cdot\\frac{\\sqrt{3}}{4}a^2","icosahedron","edge" to "4"),
            geo("W1N","ru","Развёртка того же икосаэдра (ребро 4 см): 20 правильных треугольников.",listOf("a = 4 см"),"Развёртка",listOf(
                MathStep(1,"Полоса из 10 треугольников, по 5 сверху и снизу: всего 20 граней.","20=10+5+5",emptyList())),"S=80\\sqrt{3}\\text{ см}^2","S = 80√3 см²","S=20\\cdot\\frac{\\sqrt{3}}{4}a^2","icosahedron_net","edge" to "4"),
            geo("W2","ru","Боковая поверхность цилиндра вдвое больше площади основания. Диагональ осевого сечения 4√5 см. Найдите радиус и высоту.",listOf("S_бок = 2·S_осн","d = 4√5 см"),"r, h",listOf(
                MathStep(1,"Боковая поверхность вдвое больше основания.","2\\pi rh=2\\pi r^2\\Rightarrow h=r",listOf("B_B1","OB")),
                MathStep(2,"Осевое сечение — прямоугольник 2r × h; применяем теорему Пифагора к диагонали.","(2r)^2+h^2=(4\\sqrt{5})^2",listOf("A_B1","AB","B_B1")),
                MathStep(3,"Подставляем h = r.","4r^2+r^2=80\\Rightarrow r=4,\\ h=4",listOf("OB"))),"r=4\\text{ см},\\ h=4\\text{ см}","r = 4 см, h = 4 см","d^2=(2r)^2+h^2","cylinder","radius" to "4","height" to "4","axial_diagonal" to "4√5","axial_section" to "true"),
            geo("W3","ru","Правильная треугольная пирамида: сторона основания 6 см, высота 2 см. Найдите боковое ребро.",listOf("a = 6 см","SO = 2 см"),"SA",listOf(
                MathStep(1,"O — центр основания; OA — радиус описанной окружности.","R=\\frac{a}{\\sqrt{3}}=\\frac{6}{\\sqrt{3}}=2\\sqrt{3}",listOf("OA")),
                MathStep(2,"Треугольник SOA прямоугольный (SO ⟂ основанию).","SA^2=SO^2+OA^2",listOf("SO","OA","SA")),
                MathStep(3,"Вычисляем.","SA=\\sqrt{2^2+(2\\sqrt{3})^2}=\\sqrt{16}=4",listOf("SA"))),"SA=4\\text{ см}","SA = 4 см","SA=\\sqrt{SO^2+OA^2}","regular_pyramid","sides" to "3","base_side" to "6","height" to "2"),
            geo("W4","ru","Прямая призма, основание — ромб со стороной 6 см и острым углом 60°. Боковая грань — квадрат. Найдите угол между большей диагональю призмы и плоскостью основания.",listOf("a = 6 см","∠A = 60°","боковая грань — квадрат"),"θ",listOf(
                MathStep(1,"Боковая грань — квадрат, поэтому высота равна стороне.","h=CC_1=6",listOf("C_C1")),
                MathStep(2,"Большая диагональ ромба лежит против тупого угла.","AC=2\\cdot 6\\cos 30^\\circ=6\\sqrt{3}",listOf("AC")),
                MathStep(3,"AC — проекция AC₁ на основание; треугольник ACC₁ прямоугольный.","\\tan\\theta=\\frac{CC_1}{AC}=\\frac{6}{6\\sqrt{3}}=\\frac{1}{\\sqrt{3}}",listOf("A_C1","AC","C_C1")),
                MathStep(4,"Находим угол.","\\theta=30^\\circ",listOf("A_C1"))),"\\theta=30^\\circ","θ = 30°","\\tan\\theta=\\frac{h}{d}","rhombus_prism","side" to "6","angle_A" to "60","height" to "6"),
            geo("W5","ru","Треугольник ABC: AB = 13 см, AC = 14 см, BC = 15 см. Он вращается вокруг прямой AC. Найдите площадь поверхности тела вращения.",listOf("AB = 13 см","AC = 14 см","BC = 15 см"),"S",listOf(
                MathStep(1,"Площадь треугольника по формуле Герона (p = 21).","S_{ABC}=\\sqrt{21\\cdot 8\\cdot 7\\cdot 6}=84",emptyList()),
                MathStep(2,"Высота BH — радиус общего основания двух конусов.","BH=\\frac{2S_{ABC}}{AC}=\\frac{168}{14}=12",listOf("HB")),
                MathStep(3,"Отрезки оси: AH и HC.","AH=\\sqrt{13^2-12^2}=5,\\ HC=14-5=9",listOf("AH","HC")),
                MathStep(4,"Поверхность — две боковые поверхности конусов с образующими 13 и 15.","S=\\pi r(l_1+l_2)=\\pi\\cdot 12\\cdot(13+15)=336\\pi",listOf("AB","BC","A_Bp","Bp_C"))),"S=336\\pi\\text{ см}^2","S = 336π см²","S=\\pi r(l_1+l_2)","triangle_rotation","AB" to "13","BC" to "15","CA" to "14","axis" to "AC")
        ))
    }

    /** Offline physics sample (term 2 topics), values checked by hand; previews formula sizes on the display. */
    val physics by lazy {
        val w=listOf("Offline sample — not AI output")
        fun s(id:Int,e:String,l:String)=MathStep(id,e,l,emptyList())
        MathDocument(listOf(
            MathQuestion("1","en","Young modulus","A steel wire of length 2.0 m and diameter 0.50 mm stretches by 2.0 mm under a load of 50 N. Calculate the Young modulus.",
                listOf("L₀ = 2.0 m","d = 0.50 mm = 5.0·10⁻⁴ m","ΔL = 2.0 mm = 2.0·10⁻³ m","F = 50 N"),"E — Young modulus",listOf(
                s(1,"Cross-sectional area of the wire.","A=\\frac{\\pi d^2}{4}=\\frac{\\pi(5.0\\cdot10^{-4})^2}{4}"),
                s(2,"Compute the area.","A\\approx1.96\\cdot10^{-7}\\,\\text{m}^2"),
                s(3,"Stress is force per unit area.","\\sigma=\\frac{F}{A}=\\frac{50\\,\\text{N}}{1.96\\cdot10^{-7}\\,\\text{m}^2}"),
                s(4,"Compute the stress.","\\sigma\\approx2.55\\cdot10^{8}\\,\\text{Pa}"),
                s(5,"Strain is extension over original length (no unit).","\\varepsilon=\\frac{\\Delta L}{L_0}=\\frac{2.0\\cdot10^{-3}}{2.0}=1.0\\cdot10^{-3}"),
                s(6,"Young modulus is stress over strain.","E=\\frac{\\sigma}{\\varepsilon}=\\frac{2.55\\cdot10^{8}}{1.0\\cdot10^{-3}}"),
                s(7,"Check: steel E ≈ 2·10¹¹ Pa, so the order of magnitude is right.","E\\approx2.5\\cdot10^{11}\\,\\text{Pa}")),
                "E\\approx2.5\\cdot10^{11}\\,\\text{Pa}","E ≈ 2.5·10¹¹ Pa","E=\\frac{FL_0}{A\\Delta L}",null,w,"readable"),
            MathQuestion("2","en","Cosmic velocities","Derive the first and second cosmic velocities and calculate them for the Earth.",
                listOf("G = 6.67·10⁻¹¹ N·m²/kg²","M = 5.97·10²⁴ kg","R = 6.37·10⁶ m"),"v₁, v₂",listOf(
                s(1,"Gravity provides the centripetal force on a satellite at the surface.","G\\frac{Mm}{R^2}=\\frac{mv_1^2}{R}"),
                s(2,"Cancel m and one R.","v_1=\\sqrt{\\frac{GM}{R}}"),
                s(3,"Substitute.","v_1=\\sqrt{\\frac{6.67\\cdot10^{-11}\\cdot5.97\\cdot10^{24}}{6.37\\cdot10^{6}}}"),
                s(4,"Compute.","v_1\\approx7.9\\cdot10^{3}\\,\\text{m/s}"),
                s(5,"Escape: kinetic energy equals the work needed to reach infinity.","\\frac{mv_2^2}{2}=G\\frac{Mm}{R}"),
                s(6,"Solve for v₂.","v_2=\\sqrt{\\frac{2GM}{R}}=\\sqrt{2}\\,v_1"),
                s(7,"Compute. Check: known values 7.9 and 11.2 km/s.","v_2\\approx11.2\\,\\text{km/s}")),
                "v_1\\approx7.9\\,\\text{km/s},\\ v_2\\approx11.2\\,\\text{km/s}","v₁ ≈ 7.9 km/s, v₂ ≈ 11.2 km/s","v_1=\\sqrt{\\frac{GM}{R}}",null,w,"readable"),
            MathQuestion("3","en","Momentum","A 2.0 kg trolley moving at 3.0 m/s hits a stationary 1.0 kg trolley and they stick together. Their common velocity is: A 1.0 m/s  B 1.5 m/s  C 2.0 m/s  D 3.0 m/s",
                listOf("m₁ = 2.0 kg","v₁ = 3.0 m/s","m₂ = 1.0 kg","v₂ = 0"),"v — common velocity",listOf(
                s(1,"Take the initial direction as positive. Momentum is conserved.","m_1v_1+m_2v_2=(m_1+m_2)v"),
                s(2,"Substitute.","v=\\frac{2.0\\cdot3.0+1.0\\cdot0}{2.0+1.0}"),
                s(3,"Compute; positive, so in the original direction.","v=2.0\\,\\text{m/s}"),
                s(4,"Check: kinetic energy falls, as in any inelastic collision. B would ignore the mass of the first trolley.","E_k:\\ 9.0\\,\\text{J}\\to6.0\\,\\text{J}")),
                "\\text{C) }v=2.0\\,\\text{m/s}","C) 2.0 m/s","p=mv",null,w,"readable"),
            MathQuestion("4","en","Gravitational potential","Calculate the gravitational potential at the Earth's surface.",
                listOf("G = 6.67·10⁻¹¹ N·m²/kg²","M = 5.97·10²⁴ kg","R = 6.37·10⁶ m"),"φ",listOf(
                s(1,"Potential of a point mass; zero at infinity.","\\varphi=-\\frac{GM}{r}"),
                s(2,"Substitute r = R.","\\varphi=-\\frac{6.67\\cdot10^{-11}\\cdot5.97\\cdot10^{24}}{6.37\\cdot10^{6}}"),
                s(3,"Compute. Negative: work is needed to take 1 kg to infinity.","\\varphi\\approx-6.25\\cdot10^{7}\\,\\text{J/kg}")),
                "\\varphi\\approx-6.25\\cdot10^{7}\\,\\text{J/kg}","φ ≈ −6.25·10⁷ J/kg","\\varphi=-\\frac{GM}{r}",null,w,"readable"),
            MathQuestion("5","en","Geostationary orbit","Find the radius and height of a geostationary orbit.",
                listOf("G = 6.67·10⁻¹¹ N·m²/kg²","M = 5.97·10²⁴ kg","R = 6.37·10⁶ m","T = 24 h = 8.64·10⁴ s"),"r, h",listOf(
                s(1,"Gravity provides the centripetal force.","G\\frac{Mm}{r^2}=m\\omega^2r,\\quad\\omega=\\frac{2\\pi}{T}"),
                s(2,"Solve for r.","r=\\sqrt[3]{\\frac{GMT^2}{4\\pi^2}}"),
                s(3,"Substitute (GM = 3.98·10¹⁴ m³/s²).","r=\\sqrt[3]{\\frac{3.98\\cdot10^{14}\\cdot(8.64\\cdot10^{4})^2}{4\\pi^2}}"),
                s(4,"Compute.","r\\approx4.22\\cdot10^{7}\\,\\text{m}"),
                s(5,"Height above the surface. Check: known value ≈ 36 000 km.","h=r-R\\approx3.58\\cdot10^{7}\\,\\text{m}")),
                "r\\approx4.22\\cdot10^{7}\\,\\text{m},\\ h\\approx3.6\\cdot10^{7}\\,\\text{m}","r ≈ 4.22·10⁷ m, h ≈ 3.6·10⁷ m","r=\\sqrt[3]{\\frac{GMT^2}{4\\pi^2}}",null,w,"readable")
        ))
    }
}
