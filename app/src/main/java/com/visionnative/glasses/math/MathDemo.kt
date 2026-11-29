package com.visionnative.glasses.math

import com.visionnative.glasses.geometry.GeometryExamples

object MathDemo {
    val formulaExamples=listOf("x^2+y^2=r^2","\\sqrt{a^2+b^2}","\\frac{a+b}{c+d}","\\sin^2(x)+\\cos^2(x)=1","\\int_0^1 x^2\\,dx","S=\\pi r(r+l)","V=\\frac{1}{3}\\pi r^2h","\\angle ABC=60^\\circ","\\frac{-b\\pm\\sqrt{b^2-4ac}}{2a}","\\sqrt[3]{\\frac{1+\\sqrt{x}}{2}}","\\begin{aligned}x+2&=5\\\\x&=3\\end{aligned}","\\sum_{k=1}^n k=\\frac{n(n+1)}{2}")
    val document by lazy {
        MathDocument(listOf(
            MathQuestion("DEMO","en","typesetting","LOCAL RENDERER DEMO. Independent formula examples; not a photographed assignment or an AI answer.",emptyList(),"Preview offline typesetting",formulaExamples.mapIndexed { i,f->MathStep(i+1,"Local typesetting example ${i+1}",f,emptyList()) },formulaExamples[8],"Quadratic formula","",null,listOf("Local demo — not AI output"),"readable"),
            MathQuestion("1","kk","geometry","ABC тікбұрышты үшбұрышы: бұрыш B = 90°. AB = 6 см, BC = 8 см. AC табыңыз.",listOf("AB = 6 см","BC = 8 см","∠B = 90°"),"AC",listOf(MathStep(1,"Пифагор теоремасын қолданамыз.","AC^2=AB^2+BC^2",listOf("AB","BC","AC")),MathStep(2,"Мәндерді қойып, квадрат түбірін табамыз.","AC=\\sqrt{6^2+8^2}=10",listOf("AC"))),"AC=10\\text{ см}","AC = 10 см","c^2=a^2+b^2",GeometryExamples.triangle(),listOf("Local demo — not AI output"),"readable"),
            MathQuestion("2","en","geometry","Local rectangular-prism schematic; symbols are generic, no measurements were recognized.",emptyList(),"Volume formula",listOf(MathStep(1,"Base area times perpendicular height.","V=S_{base}h=abc",emptyList())),"V=abc","V = a × b × c","S_{base}=ab",GeometryExamples.prism(),listOf("Local demo — not AI output"),"readable"),
            MathQuestion("3","ru","geometry","Локальная схема пирамиды. Числовые размеры не заданы.",emptyList(),"Формула объема",listOf(MathStep(1,"Используем площадь основания и перпендикулярную высоту.","V=\\frac{1}{3}S_{base}h",emptyList())),"V=\\frac{1}{3}S_{base}h","V = S основания × h / 3","",GeometryExamples.pyramid(),listOf("Local demo — not AI output"),"readable"),
            MathQuestion("4","en","geometry","Local cylinder schematic. No numerical dimensions are given.",emptyList(),"Volume formula",listOf(MathStep(1,"Multiply the circular base area by height.","V=\\pi r^2h",emptyList())),"V=\\pi r^2h","V = πr²h","S_{base}=\\pi r^2",GeometryExamples.cylinder(),listOf("Local demo — not AI output"),"readable")
        ))
    }
}
