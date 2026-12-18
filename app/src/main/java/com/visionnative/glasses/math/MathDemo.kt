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

    /** Offline grade-11 term-2 test paper: 11.2A solids/nets and 11.2B calculus mixed; every value checked by hand and by the construction engine. */
    val term2 by lazy {
        val w=listOf("Офлайн-пример — не ответ ИИ")
        fun s(id:Int,e:String,l:String)=MathStep(id,e,l,emptyList())
        fun q(n:String,lang:String,topic:String,statement:String,find:String,steps:List<MathStep>,fl:String,ft:String,ess:String)=MathQuestion(n,lang,topic,statement,emptyList(),find,steps,fl,ft,ess,null,w,"readable")
        fun g(n:String,lang:String,topic:String,statement:String,givens:List<String>,find:String,steps:List<MathStep>,fl:String,ft:String,ess:String,template:String,vararg params:Pair<String,String>):MathQuestion{
            val c=GeometryConstructions.build(template,params.toList(),lang)
            return MathQuestion(n,lang,topic,statement,givens,find,steps,fl,ft,ess,c.scene,w+c.notes,"readable",c.steps,AnswerCheck.compare(c.derived,ft),template)
        }
        MathDocument(listOf(
            g("1","ru","Правильная призма","Правильная шестиугольная призма: сторона основания 2 см, высота 5 см. Сколько у неё вершин, рёбер и граней? Найдите площадь полной поверхности. [4]",listOf("n = 6","a = 2 см","h = 5 см"),"вершины, рёбра, грани; S",listOf(
                s(1,"n-угольная призма: 2n вершин, 3n рёбер, n + 2 граней.","2n=12,\\ 3n=18,\\ n+2=8"),
                s(2,"Проверка по формуле Эйлера.","12-18+8=2"),
                s(3,"Основание — правильный шестиугольник из 6 правильных треугольников.","S_{\\text{осн}}=6\\cdot\\frac{\\sqrt{3}}{4}\\cdot2^2=6\\sqrt{3}"),
                s(4,"Боковая поверхность: периметр основания × высота.","S_{\\text{бок}}=P\\cdot h=12\\cdot5=60"),
                s(5,"Полная поверхность.","S=60+2\\cdot6\\sqrt{3}=60+12\\sqrt{3}"),
                s(6,"Приближённо.","S\\approx80{,}8\\text{ см}^2")),
                "S=60+12\\sqrt{3}\\approx80{,}8\\text{ см}^2","вершин 12, рёбер 18, граней 8; S = 60 + 12√3 см², S ≈ 80,8 см²","S=S_{\\text{бок}}+2S_{\\text{осн}}","regular_prism","sides" to "6","base_side" to "2","height" to "5"),
            g("2","ru","Усечённая пирамида","Правильная четырёхугольная усечённая пирамида: стороны оснований 6 см и 2 см, апофема 5 см. Найдите высоту и площадь полной поверхности. [5]",listOf("a = 6 см","b = 2 см","m = 5 см"),"h, S",listOf(
                s(1,"Радиусы вписанных окружностей оснований: r = a/2.","r_1=3,\\quad r_2=1"),
                s(2,"Высота из прямоугольной трапеции: h² = m² − (r₁ − r₂)².","h=\\sqrt{5^2-2^2}=\\sqrt{21}"),
                s(3,"Боковая поверхность: ½(P₁ + P₂)·m.","S_{\\text{бок}}=\\frac{1}{2}(24+8)\\cdot5=80"),
                s(4,"Площади оснований.","S_1=36,\\quad S_2=4"),
                s(5,"Полная поверхность.","S=80+36+4=120")),
                "h=\\sqrt{21}\\text{ см},\\ S=120\\text{ см}^2","h = √21 см, S = 120 см²","S_{\\text{бок}}=\\frac{1}{2}(P_1+P_2)m","regular_frustum","sides" to "4","base_side" to "6","top_side" to "2","apothem" to "5","apothem_segment" to "true"),
            g("3","ru","Развёртка конуса","Радиус основания конуса 3 см, образующая 5 см. Найдите центральный угол развёртки боковой поверхности и площадь полной поверхности. [3]",listOf("r = 3 см","l = 5 см"),"α, S",listOf(
                s(1,"Длина дуги сектора равна длине окружности основания: 2πl·α/360° = 2πr.","\\alpha=\\frac{360^\\circ\\cdot r}{l}"),
                s(2,"Подставляем.","\\alpha=\\frac{360^\\circ\\cdot3}{5}=216^\\circ"),
                s(3,"Полная поверхность конуса.","S=\\pi r(r+l)=\\pi\\cdot3\\cdot8=24\\pi")),
                "\\alpha=216^\\circ,\\ S=24\\pi\\text{ см}^2","α = 216°, S = 24π см²","\\alpha=\\frac{360^\\circ r}{l}","cone_net","radius" to "3","slant" to "5"),
            g("4","ru","Усечённый конус","Радиусы оснований усечённого конуса 5 см и 2 см, высота 4 см. Найдите образующую и площадь полной поверхности. [4]",listOf("R = 5 см","r = 2 см","h = 4 см"),"l, S",listOf(
                s(1,"Осевое сечение — равнобедренная трапеция; образующая — гипотенуза.","l=\\sqrt{h^2+(R-r)^2}"),
                s(2,"Подставляем.","l=\\sqrt{16+9}=5"),
                s(3,"Боковая поверхность.","S_{\\text{бок}}=\\pi(R+r)l=35\\pi"),
                s(4,"Полная поверхность.","S=35\\pi+25\\pi+4\\pi=64\\pi")),
                "l=5\\text{ см},\\ S=64\\pi\\text{ см}^2","l = 5 см, S = 64π см²","S=\\pi(R^2+r^2+(R+r)l)","cone_frustum","radius" to "5","top_radius" to "2","height" to "4"),
            g("5","ru","Развёртка цилиндра","Для модели цилиндра (r = 2 см, h = 5 см) найдите размеры прямоугольника развёртки и площадь полной поверхности. [3]",listOf("r = 2 см","h = 5 см"),"Размеры, S",listOf(
                s(1,"Длина прямоугольника — длина окружности основания.","C=2\\pi r=4\\pi\\approx12{,}6\\text{ см}"),
                s(2,"Ширина — высота цилиндра.","h=5\\text{ см}"),
                s(3,"Полная поверхность.","S=2\\pi r(r+h)=28\\pi")),
                "4\\pi\\times5,\\ S=28\\pi\\text{ см}^2","C = 4π см, h = 5 см, S = 28π см²","S=2\\pi r(r+h)","cylinder_net","radius" to "2","height" to "5"),
            g("6","ru","Развёртка пирамиды","Правильная четырёхугольная пирамида: сторона основания 6 см, высота 4 см. Найдите апофему и площадь полной поверхности; постройте развёртку. [4]",listOf("a = 6 см","h = 4 см"),"m, S",listOf(
                s(1,"Апофема — гипотенуза треугольника с катетами h и r = a/2.","m=\\sqrt{4^2+3^2}=5"),
                s(2,"Боковая поверхность: ½P·m.","S_{\\text{бок}}=\\frac{1}{2}\\cdot24\\cdot5=60"),
                s(3,"Полная поверхность.","S=60+36=96")),
                "m=5\\text{ см},\\ S=96\\text{ см}^2","m = 5 см, S = 96 см²","S_{\\text{бок}}=\\frac{1}{2}Pm","pyramid_net","sides" to "4","base_side" to "6","height" to "4"),
            q("7","ru","Производная степенной функции","Найдите производную функции y = 4√x − 3/x². [2]","y'",listOf(
                s(1,"Записываем корень и дробь как степени.","y=4x^{\\frac{1}{2}}-3x^{-2}"),
                s(2,"(axⁿ)' = a·n·xⁿ⁻¹.","y'=2x^{-\\frac{1}{2}}+6x^{-3}"),
                s(3,"Обратно к корням и дробям.","y'=\\frac{2}{\\sqrt{x}}+\\frac{6}{x^3}")),
                "y'=\\frac{2}{\\sqrt{x}}+\\frac{6}{x^3}","y' = 2/√x + 6/x³","(ax^n)'=anx^{n-1}"),
            q("8","ru","Вторая производная","f(x) = x⁴ − 2x³ + 5x. Найдите f''(2). [2]","f''(2)",listOf(
                s(1,"Первая производная.","f'(x)=4x^3-6x^2+5"),
                s(2,"Вторая производная.","f''(x)=12x^2-12x"),
                s(3,"Значение в точке.","f''(2)=48-24=24")),
                "f''(2)=24","f''(2) = 24","f''(x)=(f'(x))'"),
            g("9","ru","Исследование функции","Исследуйте функцию f(x) = x³ − 3x² + 1 с помощью производной (экстремумы — по второй производной, промежутки монотонности) и постройте эскиз графика. [6]",emptyList(),"Экстремумы, промежутки, график",listOf(
                s(1,"Область определения.","D(f)=\\mathbb{R}"),
                s(2,"Производная.","f'(x)=3x^2-6x=3x(x-2)"),
                s(3,"Критические точки.","x=0,\\quad x=2"),
                s(4,"Вторая производная.","f''(x)=6x-6"),
                s(5,"f''(0) < 0 — максимум.","f''(0)=-6,\\ f(0)=1"),
                s(6,"f''(2) > 0 — минимум.","f''(2)=6,\\ f(2)=-3"),
                s(7,"Знаки f': возрастает на (−∞; 0] и [2; +∞), убывает на [0; 2].","f'>0:\\ (-\\infty;0),\\ (2;+\\infty)"),
                s(8,"Пересечение с Oy и эскиз.","f(0)=1")),
                "x_{max}=0,\\ y_{max}=1;\\ x_{min}=2,\\ y_{min}=-3","x_max = 0, y_max = 1; x_min = 2, y_min = −3; возрастает на (−∞; 0] и [2; +∞), убывает на [0; 2]","f''(x_0)<0\\Rightarrow\\max","function_graph","f" to "x^3-3x^2+1"),
            g("10","ru","Наибольшее и наименьшее значения","Найдите наибольшее и наименьшее значения f(x) = x³ − 3x² + 1 на отрезке [−1; 4]. [4]",emptyList(),"max, min",listOf(
                s(1,"Критические точки: f'(x) = 3x(x − 2) = 0.","x=0,\\quad x=2"),
                s(2,"Обе лежат на [−1; 4]. Значения в критических точках.","f(0)=1,\\quad f(2)=-3"),
                s(3,"Значения на концах.","f(-1)=-3,\\quad f(4)=17"),
                s(4,"Сравниваем.","\\max=f(4)=17,\\ \\min=-3")),
                "\\max_{[-1;4]}f=17,\\ \\min_{[-1;4]}f=-3","max = 17, min = −3 (f(−1) = f(2) = −3)","\\max,\\ \\min\\text{ среди }f(a),f(b),f(x_k)","function_graph","f" to "x^3-3x^2+1","a" to "-1","b" to "4"),
            q("11","ru","Задача на оптимизацию","Число 12 представьте в виде суммы двух положительных слагаемых так, чтобы произведение квадрата первого на второе было наибольшим. [5]","x",listOf(
                s(1,"Первое слагаемое x, второе 12 − x, 0 < x < 12.","P(x)=x^2(12-x)=12x^2-x^3"),
                s(2,"Производная.","P'(x)=24x-3x^2=3x(8-x)"),
                s(3,"Критическая точка на (0; 12).","x=8"),
                s(4,"P'' = 24 − 6x, P''(8) = −24 < 0 — максимум.","P(8)=64\\cdot4=256"),
                s(5,"Ответ.","12=8+4")),
                "12=8+4","8 и 4 (наибольшее произведение 256)","P'(x_0)=0,\\ P''(x_0)<0"),
            q("12","ru","Неопределённый интеграл","Найдите ∫(6x² − 4/x³ + 3√x)dx. [3]","F(x)",listOf(
                s(1,"Записываем дробь и корень как степени.","\\int(6x^2-4x^{-3}+3x^{\\frac{1}{2}})\\,dx"),
                s(2,"∫axⁿdx = axⁿ⁺¹/(n + 1) + C почленно.","=2x^3+2x^{-2}+2x^{\\frac{3}{2}}+C"),
                s(3,"Обратно к дробям и корням.","=2x^3+\\frac{2}{x^2}+2x\\sqrt{x}+C"),
                s(4,"Проверка дифференцированием.","(2x^{-2})'=-4x^{-3}")),
                "2x^3+\\frac{2}{x^2}+2x\\sqrt{x}+C","2x³ + 2/x² + 2x√x + C","\\int ax^n\\,dx=\\frac{ax^{n+1}}{n+1}+C"),
            q("13","ru","Первообразная через точку","Для f(x) = 3x² − 2x найдите первообразную, график которой проходит через M(1; 4). [3]","F(x)",listOf(
                s(1,"Общий вид первообразной.","F(x)=x^3-x^2+C"),
                s(2,"Подставляем M(1; 4).","1-1+C=4\\Rightarrow C=4"),
                s(3,"Ответ.","F(x)=x^3-x^2+4")),
                "F(x)=x^3-x^2+4","F(x) = x³ − x² + 4","F'(x)=f(x)"),
            g("14","kk","Кризистік нүктелер","y = x⁴ − 2x² функциясының кризистік нүктелерін, экстремумдарын және өсу/кему аралықтарын табыңыз. [5]",emptyList(),"Кризистік нүктелер, экстремумдар",listOf(
                s(1,"Туынды.","y'=4x^3-4x=4x(x-1)(x+1)"),
                s(2,"Кризистік нүктелер: y' = 0.","x=-1,\\quad x=0,\\quad x=1"),
                s(3,"Таңбалар: (−∞; −1) кемиді, (−1; 0) өседі, (0; 1) кемиді, (1; +∞) өседі.","y'<0:\\ (-\\infty;-1),\\ (0;1)"),
                s(4,"x = 0 — максимум.","y(0)=0"),
                s(5,"x = ±1 — минимум.","y(\\pm1)=-1")),
                "x_{max}=0,\\ x_{min}=\\pm1","x_max = 0, y_max = 0; x_min = ±1, y_min = −1; өседі [−1; 0] және [1; +∞), кемиді (−∞; −1] және [0; 1]","f'(x_0)=0","function_graph","f" to "x^4-2x^2")
        ))
    }

    /** The real grade 11 term-2 sample paper (Kazakh): every task with the method, the drawing and the local check. */
    val probe by lazy {
        val w=listOf("Офлайн-үлгі — ЖИ жауабы емес")
        fun s(id:Int,e:String,l:String)=MathStep(id,e,l,emptyList())
        fun q(n:String,topic:String,statement:String,find:String,steps:List<MathStep>,fl:String,ft:String,ess:String)=MathQuestion(n,"kk",topic,statement,emptyList(),find,steps,fl,ft,ess,null,w,"readable")
        fun g(n:String,topic:String,statement:String,givens:List<String>,find:String,steps:List<MathStep>,fl:String,ft:String,ess:String,template:String,vararg params:Pair<String,String>):MathQuestion{
            val c=GeometryConstructions.build(template,params.toList(),"kk")
            return MathQuestion(n,"kk",topic,statement,givens,find,steps,fl,ft,ess,c.scene,w+c.notes,"readable",c.steps,AnswerCheck.compare(c.derived,ft),template)
        }
        fun c(kind:String,f:String,x:String,claim:String)=CalcCheck.Claim(kind,f,x,claim)
        val calc=mapOf(
            "2" to listOf(c("derivative","8/x^3+sqrt(x^5)+x/16-7","","-24/x^4+2.5x^1.5+1/16"),c("derivative_value","8/x^3+sqrt(x^5)+x/16-7","4","639/32")),
            "5" to listOf(c("minimum","x^2-0.8x+0.76","0.4","0.6"),c("least_value","x^2-0.8x+0.76","0;5","0.6")),
            "6" to listOf(c("antiderivative","-7/(2sqrt(x))+x^(4/5)/10","","-7sqrt(x)+x^(9/5)/18")),
            "8" to listOf(c("derivative","-(2x^3+9x^2-27)/27","","-2/9x(x+3)"),c("minimum","-(2x^3+9x^2-27)/27","-3","0"),c("maximum","-(2x^3+9x^2-27)/27","0","1")),
            "9" to listOf(c("derivative","(x-3)(x+2)^2","","3x^2+2x-8"),c("second_derivative","(x-3)(x+2)^2","","6x+2"),c("maximum","(x-3)(x+2)^2","-2","0"),c("minimum","(x-3)(x+2)^2","4/3","-500/27")))
        MathDocument(listOf(
            q("1","Туынды графигі бойынша монотондылық","Суретте (−3; 8) аралығында анықталған y = f(x) функциясының туындысы y = f'(x) графигі берілген. Функцияның монотонды аралықтарын анықтаңыз. [2]","өсу және кему аралықтары",listOf(
                s(1,"Бұл y = f'(x) графигі: f-тің өсуі/кемуі f'-тің таңбасымен анықталады, қисықтың өрлеуімен емес.","f'(x)>0\\Rightarrow f\\uparrow,\\quad f'(x)<0\\Rightarrow f\\downarrow"),
                s(2,"Қисық x = 3-ке дейін Ox осінен төмен (−1 және 1 маңындағы төбелер де осьтен төмен).","f'(x)<0,\\quad x\\in(-3;3)"),
                s(3,"x = 3-те Ox-ті қиып, 8-ге дейін осьтен жоғары.","f'(x)>0,\\quad x\\in(3;8)"),
                s(4,"f' таңбасы − тен + ке ауысады: x = 3 — минимум нүктесі.","x_{min}=3")),
                "f\\downarrow\\ (-3;3],\\quad f\\uparrow\\ [3;8)","кемиді (−3; 3], өседі [3; 8); x = 3 — минимум (нөлді торкөз бойынша тексеріңіз)","f'(x)>0\\Rightarrow f\\uparrow"),
            q("2","Туындының мәні","f(x) = 8/x³ + √(x⁵) + x/16 − 7 функциясы берілген. f'(4) мәнін есептеңіз. [2]","f'(4)",listOf(
                s(1,"Түбір мен бөлшекті дәреже түрінде жазамыз.","f(x)=8x^{-3}+x^{\\frac{5}{2}}+\\frac{1}{16}x-7"),
                s(2,"Дәреженің туындысы (xⁿ)' = n·xⁿ⁻¹, қосылғыштар бойынша.","f'(x)=-24x^{-4}+\\frac{5}{2}x^{\\frac{3}{2}}+\\frac{1}{16}=-\\frac{24}{x^4}+\\frac{5}{2}x\\sqrt{x}+\\frac{1}{16}"),
                s(3,"x = 4 қоямыз: 4⁴ = 256, 4√4 = 8.","f'(4)=-\\frac{24}{256}+\\frac{5}{2}\\cdot8+\\frac{1}{16}=-\\frac{3}{32}+20+\\frac{2}{32}"),
                s(4,"Есептейміз.","f'(4)=20-\\frac{1}{32}=\\frac{639}{32}=19\\frac{31}{32}")),
                "f'(4)=\\frac{639}{32}=19{,}96875","f'(4) = 639/32 = 19,96875","(x^n)'=nx^{n-1}"),
            g("3","Цилиндр, осьтік қима","Табанының радиусы 10 см, осьтік қимасының диагоналі 25 см тік цилиндр берілген. a) Сызбасын салыңыз. b) Цилиндрдің жасаушысын табыңыз. [2]",listOf("r = 10 см","d = 25 см"),"жасаушы h",listOf(
                s(1,"Осьтік қима — тіктөртбұрыш, қабырғалары 2r және h (жасаушы).","AB=2r=20"),
                s(2,"Тік бұрышты ABB₁ үшбұрышынан Пифагор теоремасы.","h^2=d^2-(2r)^2=625-400=225"),
                s(3,"Жасаушы.","h=15\\text{ см}")),
                "h=15\\text{ см}","h = 15 см","d^2=(2r)^2+h^2","cylinder","radius" to "10","axial_diagonal" to "25"),
            g("4","Қиық пирамиданың жазбасы","Сызбада ABCA₁B₁C₁ қиық пирамидасы берілген. K нүктесі — AC қабырғасының ортасы. a) Қиық пирамиданың жазбасын салыңыз. [2] b) Жазбадан K нүктесінің орналасуын көрсетіңіз. [1]",listOf("ABCA₁B₁C₁ — қиық пирамида","K — AC ортасы"),"жазба, K нүктесі",listOf(
                s(1,"Жазба: төменгі табан ABC, әр қабырғаға бір бүйір жақ (трапеция) және жоғарғы табан A₁B₁C₁.","\\triangle ABC,\\ AA_1B_1B,\\ BB_1C_1C,\\ CC_1A_1A,\\ \\triangle A_1B_1C_1"),
                s(2,"Барлығы 5 жақ: 2 табан + 3 трапеция.","2+3=5"),
                s(3,"K — AC ортасы; AC — ABC табаны мен AA₁C₁C жағының ортақ қыры (бүктелу сызығы).","AK=KC")),
                "K\\in AC,\\ AK=KC","K — AC-ның ортасы: ABC табаны мен ACC₁A₁ трапециясының ортақ қабырғасында","S=S_{\\text{бүйір}}+S_1+S_2","frustum_net","sides" to "3","vertices" to "ABC","midpoints" to "K:AC"),
            g("5","Ең кіші мән (қолданбалы есеп)","A(t) = t² − 4/5·t + 19/25, 0 < t ≤ 5 (t — баланың жасы). Қай жаста есте сақтау қабілеті ең төмен? [5]",listOf("A(t) = t² − 0,8t + 0,76","0 < t ≤ 5"),"A(t) ең кіші болатын t",listOf(
                s(1,"Туынды.","A'(t)=2t-\\frac{4}{5}"),
                s(2,"Кризистік нүкте: A'(t) = 0.","2t-\\frac{4}{5}=0\\Rightarrow t=\\frac{2}{5}=0{,}4\\in(0;5]"),
                s(3,"Таңба: t < 0,4 болғанда A' < 0, t > 0,4 болғанда A' > 0 — минимум.","A''(t)=2>0"),
                s(4,"Мәндері: кризистік нүктеде және шетте.","A(0{,}4)=0{,}16-0{,}32+0{,}76=0{,}6,\\quad A(5)=21{,}76"),
                s(5,"t → 0 болғанда A → 0,76 > 0,6: ең кіші мән t = 0,4-те.","A_{\\min}=A(0{,}4)=0{,}6")),
                "t=0{,}4\\text{ жас}\\ (\\approx5\\text{ ай}),\\ A_{\\min}=0{,}6","t = 0,4 жас (≈ 5 ай), A_min = 0,6","A'(t)=0","function_graph","f" to "x^2-0.8x+0.76","a" to "0","b" to "5"),
            q("6","Анықталмаған интеграл","Есептеңіз: ∫(−7/(2√x) + ⁵√(x⁴)/10) dx. [2]","алғашқы функция",listOf(
                s(1,"Дәреже түрінде жазамыз.","-\\frac{7}{2}x^{-\\frac{1}{2}}+\\frac{1}{10}x^{\\frac{4}{5}}"),
                s(2,"∫xⁿdx = xⁿ⁺¹/(n + 1) + C, әр қосылғыш бойынша.","-\\frac{7}{2}\\cdot\\frac{x^{\\frac{1}{2}}}{\\frac{1}{2}}+\\frac{1}{10}\\cdot\\frac{x^{\\frac{9}{5}}}{\\frac{9}{5}}+C"),
                s(3,"Ықшамдаймыз.","=-7\\sqrt{x}+\\frac{x^{\\frac{9}{5}}}{18}+C=-7\\sqrt{x}+\\frac{x\\sqrt[5]{x^4}}{18}+C"),
                s(4,"Тексеру: туындысы интеграл астындағы функцияға тең.","\\left(-7\\sqrt{x}+\\frac{x^{\\frac{9}{5}}}{18}\\right)'=-\\frac{7}{2\\sqrt{x}}+\\frac{\\sqrt[5]{x^4}}{10}")),
                "-7\\sqrt{x}+\\frac{x\\sqrt[5]{x^4}}{18}+C","−7√x + x·⁵√(x⁴)/18 + C","\\int x^n\\,dx=\\frac{x^{n+1}}{n+1}+C"),
            g("7","Қиық конус","Қиық конустың биіктігі 12 см, табандарының радиустары 3 см және 8 см. Табыңыз: a) осьтік қимасының ауданын [1]; b) бүйір бетінің ауданының дәл мәнін [2]; c) толық бетінің ауданының дәл мәнін [2].",listOf("h = 12 см","r = 3 см","R = 8 см"),"S_ос, S_бүйір, S_толық",listOf(
                s(1,"a) Осьтік қима — тең бүйірлі трапеция, табандары 2R = 16 және 2r = 6, биіктігі 12.","S_{\\text{ос}}=\\frac{16+6}{2}\\cdot12=132\\text{ см}^2"),
                s(2,"Жасаушы: l² = h² + (R − r)².","l=\\sqrt{12^2+5^2}=13"),
                s(3,"b) Бүйір беті S = π(R + r)l.","S_{\\text{бүйір}}=\\pi(8+3)\\cdot13=143\\pi\\text{ см}^2"),
                s(4,"c) Толық беті = бүйір + екі табан.","S=143\\pi+64\\pi+9\\pi=216\\pi\\text{ см}^2")),
                "132\\text{ см}^2;\\ 143\\pi\\text{ см}^2;\\ 216\\pi\\text{ см}^2","S_axial = 132 см², S_lat = 143π см², S = 216π см²","S_{\\text{бүйір}}=\\pi(R+r)l","cone_frustum","radius" to "8","top_radius" to "3","height" to "12","axial_section" to "true"),
            g("8","Функцияны зерттеу","y = −1/27·(2x³ + 9x² − 27). a) Туынды көмегімен экстремум нүктелерінің координаталарын табыңыз [3]; b) монотонды аралықтарын анықтаңыз [1]; c) графигінің эскизін салыңыз [1].",emptyList(),"экстремумдар, аралықтар, эскиз",listOf(
                s(1,"Анықталу облысы: барлық нақты сандар. Туынды.","y'=-\\frac{1}{27}(6x^2+18x)=-\\frac{2}{9}x(x+3)"),
                s(2,"Кризистік нүктелер: y' = 0.","x=-3,\\quad x=0"),
                s(3,"Таңбалар: (−∞; −3) y' < 0, (−3; 0) y' > 0, (0; +∞) y' < 0.","x=-3:\\ \\min,\\quad x=0:\\ \\max"),
                s(4,"Экстремум мәндері.","y(-3)=-\\frac{1}{27}(-54+81-27)=0,\\quad y(0)=1"),
                s(5,"Монотондылық.","\\downarrow(-\\infty;-3],\\ \\uparrow[-3;0],\\ \\downarrow[0;+\\infty)")),
                "\\min(-3;0),\\ \\max(0;1)","x_min = −3, y_min = 0; x_max = 0, y_max = 1; кемиді (−∞; −3] және [0; +∞), өседі [−3; 0]","y'=0","function_graph","f" to "-(2x^3+9x^2-27)/27"),
            q("9","Екінші ретті туынды","Екінші ретті туынды көмегімен f(x) = (x − 3)(x + 2)² функциясының экстремумдарын табыңыз. [6]","экстремумдар",listOf(
                s(1,"Жақшаны ашамыз.","f(x)=(x-3)(x^2+4x+4)=x^3+x^2-8x-12"),
                s(2,"Бірінші туынды.","f'(x)=3x^2+2x-8=(x+2)(3x-4)"),
                s(3,"Кризистік нүктелер: f'(x) = 0.","x_1=-2,\\quad x_2=\\frac{4}{3}"),
                s(4,"Екінші туынды.","f''(x)=6x+2"),
                s(5,"x = −2: f'' < 0 — максимум.","f''(-2)=-10<0,\\quad f(-2)=0"),
                s(6,"x = 4/3: f'' > 0 — минимум.","f''\\left(\\frac{4}{3}\\right)=10>0,\\quad f\\left(\\frac{4}{3}\\right)=-\\frac{5}{3}\\cdot\\frac{100}{9}=-\\frac{500}{27}")),
                "x_{\\max}=-2,\\ f_{\\max}=0;\\ x_{\\min}=\\frac{4}{3},\\ f_{\\min}=-\\frac{500}{27}","x_max = −2, f_max = 0; x_min = 4/3, f_min = −500/27 ≈ −18,5","f''(x_0)>0\\Rightarrow\\min"),
            g("10","Пирамиданың диагональдық қимасы","Дұрыс төртбұрышты пирамиданың диагональдық қимасының ауданы табан ауданына тең. Табан ауданы 200. Табыңыз: a) пирамиданың биіктігін [3]; b) пирамиданың бүйір қырын.",listOf("S_табан = 200","S_диаг = S_табан"),"h, бүйір қыр l",listOf(
                s(1,"Табан — квадрат: a² = 200.","a=10\\sqrt{2}"),
                s(2,"Табан диагоналі d = a√2.","d=10\\sqrt{2}\\cdot\\sqrt{2}=20"),
                s(3,"Диагональдық қима — үшбұрыш SAC, табаны d, биіктігі h.","S_{\\text{диаг}}=\\frac{1}{2}d\\cdot h=10h=200\\Rightarrow h=20"),
                s(4,"Бүйір қыр: SOA тік бұрышты үшбұрышынан, OA = d/2 = 10.","l=\\sqrt{h^2+10^2}=\\sqrt{500}=10\\sqrt{5}")),
                "h=20,\\ l=10\\sqrt{5}","h = 20, l = 10√5, S_diag = 200","S_{\\text{диаг}}=\\frac{1}{2}dh","regular_pyramid","sides" to "4","base_side" to "10√2","height" to "20","diagonal_section" to "true")
        ).map{q->q.copy(checks=q.checks+CalcCheck.run(calc[q.number].orEmpty()))})
    }

    /** Offline algebra sample (derivatives, integrals, limits); every result checked by hand. */
    val algebra by lazy {
        val w=listOf("Офлайн-пример — не ответ ИИ")
        fun s(id:Int,e:String,l:String)=MathStep(id,e,l,emptyList())
        fun q(n:String,topic:String,statement:String,find:String,steps:List<MathStep>,fl:String,ft:String,ess:String)=MathQuestion(n,"ru",topic,statement,emptyList(),find,steps,fl,ft,ess,null,w,"readable")
        MathDocument(listOf(
            q("1","Производная произведения","Найдите производную функции y = x²·sin x.","y'",listOf(
                s(1,"Правило производной произведения: (uv)' = u'v + uv'.","y'=(x^2)'\\sin x+x^2(\\sin x)'"),
                s(2,"Табличные производные: (x²)' = 2x, (sin x)' = cos x.","y'=2x\\sin x+x^2\\cos x")),
                "y'=2x\\sin x+x^2\\cos x","y' = 2x·sin x + x²·cos x","(uv)'=u'v+uv'"),
            q("2","Производная частного","Найдите производную функции y = (x + 1)/(x − 2).","y'",listOf(
                s(1,"Правило производной частного.","y'=\\frac{(x+1)'(x-2)-(x+1)(x-2)'}{(x-2)^2}"),
                s(2,"Производные числителя и знаменателя равны 1.","y'=\\frac{x-2-x-1}{(x-2)^2}"),
                s(3,"Упрощаем числитель.","y'=-\\frac{3}{(x-2)^2}")),
                "y'=-\\frac{3}{(x-2)^2}","y' = −3/(x − 2)²","\\left(\\frac{u}{v}\\right)'=\\frac{u'v-uv'}{v^2}"),
            q("3","Сложная функция","Найдите производную функции y = tg(2x) + (3x − 1)⁵.","y'",listOf(
                s(1,"Производная сложной функции: внешняя производная умножается на производную внутренней.","(\\tg 2x)'=\\frac{1}{\\cos^2 2x}\\cdot 2"),
                s(2,"То же для степени: (u⁵)' = 5u⁴·u'.","((3x-1)^5)'=5(3x-1)^4\\cdot 3"),
                s(3,"Складываем.","y'=\\frac{2}{\\cos^2 2x}+15(3x-1)^4")),
                "y'=\\frac{2}{\\cos^2 2x}+15(3x-1)^4","y' = 2/cos²(2x) + 15(3x − 1)⁴","(f(g(x)))'=f'(g)\\cdot g'"),
            q("4","Касательная","Составьте уравнение касательной к графику f(x) = x³ − 3x в точке x₀ = 2.","y = kx + b",listOf(
                s(1,"Значение функции в точке.","f(2)=2^3-3\\cdot 2=2"),
                s(2,"Производная.","f'(x)=3x^2-3"),
                s(3,"Угловой коэффициент.","f'(2)=3\\cdot 4-3=9"),
                s(4,"Уравнение касательной y = f(x₀) + f'(x₀)(x − x₀).","y=2+9(x-2)"),
                s(5,"Раскрываем скобки.","y=9x-16")),
                "y=9x-16","y = 9x − 16","y=f(x_0)+f'(x_0)(x-x_0)"),
            q("5","Экстремумы","Найдите точки экстремума функции f(x) = x³ − 3x² + 1.","x_max, x_min",listOf(
                s(1,"Производная.","f'(x)=3x^2-6x=3x(x-2)"),
                s(2,"Критические точки: f'(x) = 0.","x=0,\\quad x=2"),
                s(3,"Знаки f': на (−∞; 0) f' > 0 — возрастает, на (0; 2) f' < 0 — убывает, на (2; +∞) f' > 0 — возрастает.","f':\\ +\\ \\Big|_{0}\\ -\\ \\Big|_{2}\\ +"),
                s(4,"Знак меняется с + на − в x = 0: максимум.","f(0)=1"),
                s(5,"Знак меняется с − на + в x = 2: минимум.","f(2)=8-12+1=-3")),
                "x_{max}=0,\\ x_{min}=2","x max = 0 (f = 1), x min = 2 (f = −3)","f'(x_0)=0"),
            q("6","Неопределённый интеграл","Найдите ∫(3x² − 4x + 5)dx.","F(x)",listOf(
                s(1,"Интеграл суммы равен сумме интегралов.","\\int(3x^2-4x+5)\\,dx"),
                s(2,"Табличный интеграл ∫xⁿdx = xⁿ⁺¹/(n + 1).","=x^3-2x^2+5x+C"),
                s(3,"Проверка: производная первообразной равна подынтегральной функции.","(x^3-2x^2+5x)'=3x^2-4x+5")),
                "x^3-2x^2+5x+C","x³ − 2x² + 5x + C","\\int x^n\\,dx=\\frac{x^{n+1}}{n+1}+C"),
            q("7","Определённый интеграл","Вычислите ∫ от 0 до 2 (3x² + 2x)dx.","I",listOf(
                s(1,"Первообразная.","F(x)=x^3+x^2"),
                s(2,"Формула Ньютона–Лейбница.","\\int_0^2(3x^2+2x)\\,dx=(x^3+x^2)\\Big|_0^2"),
                s(3,"Подставляем пределы.","=(8+4)-0=12")),
                "\\int_0^2(3x^2+2x)\\,dx=12","12","\\int_a^b f(x)\\,dx=F(b)-F(a)"),
            q("8","Замена переменной","Найдите ∫2x·cos(x²)dx.","F(x)",listOf(
                s(1,"Замена t = x², тогда dt = 2x dx.","t=x^2,\\quad dt=2x\\,dx"),
                s(2,"Интеграл в новой переменной.","\\int\\cos t\\,dt=\\sin t+C"),
                s(3,"Возвращаемся к x.","=\\sin(x^2)+C")),
                "\\sin(x^2)+C","sin(x²) + C","\\int f(g(x))g'(x)\\,dx=\\int f(t)\\,dt"),
            q("9","Интегрирование по частям","Найдите ∫x·eˣdx.","F(x)",listOf(
                s(1,"Интегрирование по частям: u = x, dv = eˣdx, du = dx, v = eˣ.","\\int u\\,dv=uv-\\int v\\,du"),
                s(2,"Подставляем.","\\int xe^x\\,dx=xe^x-\\int e^x\\,dx"),
                s(3,"Берём оставшийся интеграл.","=xe^x-e^x+C=e^x(x-1)+C")),
                "e^x(x-1)+C","eˣ(x − 1) + C","\\int u\\,dv=uv-\\int v\\,du"),
            q("10","Площадь фигуры","Найдите площадь фигуры, ограниченной линиями y = x² и y = 2x.","S",listOf(
                s(1,"Точки пересечения: x² = 2x.","x^2-2x=0\\Rightarrow x=0,\\ x=2"),
                s(2,"На (0; 2) прямая выше параболы.","S=\\int_0^2(2x-x^2)\\,dx"),
                s(3,"Первообразная и пределы.","=\\left(x^2-\\frac{x^3}{3}\\right)\\Big|_0^2"),
                s(4,"Вычисляем.","=4-\\frac{8}{3}=\\frac{4}{3}")),
                "S=\\frac{4}{3}","S = 4/3","S=\\int_a^b(f(x)-g(x))\\,dx"),
            q("11","Предел","Вычислите предел sin 3x / x при x → 0.","lim",listOf(
                s(1,"Первый замечательный предел: sin t / t → 1 при t → 0.","\\lim_{x\\to0}\\frac{\\sin 3x}{x}=\\lim_{x\\to0}\\frac{\\sin 3x}{3x}\\cdot3"),
                s(2,"Получаем.","=1\\cdot3=3")),
                "3","3","\\lim_{t\\to0}\\frac{\\sin t}{t}=1")
        ))
    }
}
