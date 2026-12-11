package com.visionnative.glasses.math

object TexSafety {
    private val allowed = ("frac dfrac tfrac sqrt binom dbinom tbinom left right middle lvert rvert lVert rVert " +
        "sin cos tan cot sec csc arcsin arccos arctan sinh cosh tanh ln log exp lim min max sup inf det gcd " +
        "sum prod int iint iiint oint limits nolimits infty partial nabla vec overrightarrow overleftarrow overline underline hat widehat bar dot ddot " +
        "text textrm textnormal mathrm mathbf mathit mathbb mathcal mathsf mathtt boldsymbol operatorname " +
        "alpha beta gamma delta epsilon varepsilon zeta eta theta vartheta iota kappa lambda mu nu xi pi varpi rho varrho sigma varsigma tau upsilon phi varphi chi psi omega " +
        "Gamma Delta Theta Lambda Xi Pi Sigma Upsilon Phi Psi Omega " +
        "pm mp times cdot div circ degree angle measuredangle triangle perp parallel le leq ge geq ne neq approx equiv sim simeq propto " +
        "in notin subset subseteq supset supseteq cup cap emptyset varnothing forall exists neg land lor to mapsto implies iff Rightarrow Leftrightarrow " +
        "big Big bigg Bigg bigl bigr Bigl Bigr biggl biggr Biggl Biggr boxed cancel rightarrow leftarrow longrightarrow Longrightarrow Leftarrow mid vert Vert dots prime leqslant geqslant setminus colon cfrac " +
        // Calculus / school notation; KaTeX renders the Russian-style functions natively.
        "lg tg ctg cotg arctg arcctg ch sh th cth cosec arg deg dim " +
        // Monotonicity arrows used in derivative sign analysis.
        "nearrow searrow swarrow nwarrow uparrow downarrow updownarrow Uparrow Downarrow nobreak " +
        "quad qquad thinspace enspace displaystyle textstyle scriptstyle scriptscriptstyle begin end hline ldots cdots vdots ddots underbrace overbrace overset underset cases tag substack bmod mod pmod").split(' ').toSet()
    private val environments=setOf("aligned","alignedat","gathered","cases","matrix","pmatrix","bmatrix","vmatrix","Vmatrix","array","smallmatrix")
    private val forbidden=Regex("\\\\(?:html[A-Za-z]*|href|url|includegraphics|def|gdef|edef|xdef|newcommand|renewcommand|let|csname|input|write|require|class|style|color|textcolor)\\b")
    private val repairable=setOf("rangle","langle","tilde","textbf","nexists","ni","newline","rbrace","rfloor","rceil","bigr","Bigr","nmid")
    /** Command names used to recognise single-backslash LaTeX that JSON decoded into control characters. */
    fun isCommand(name: String) = name in allowed || name in repairable
    fun dangerous(tex: String) = forbidden.containsMatchIn(tex) || Regex("(?i)<script|javascript:|data:text/html").containsMatchIn(tex)
    fun supported(tex: String): Boolean {
        if(tex.length>4000 || dangerous(tex) || tex.any { it.code<32 && it !in "\n\t\r" }) return false
        var depth=0; var i=0; var commands=0
        while(i<tex.length) {
            when(tex[i]) {
                '\\' -> { i++; if(i>=tex.length)return false; if(tex[i].isLetter()) { val start=i; while(i<tex.length && tex[i].isLetter())i++; if(tex.substring(start,i) !in allowed || ++commands>512)return false; continue } else if(tex[i] !in "\\{}_%$&#,;!: |")return false }
                '{' -> { depth++; if(depth>32)return false }
                '}' -> { depth--; if(depth<0)return false }
            }; i++
        }
        if(depth!=0)return false
        val stack=ArrayDeque<String>()
        Regex("\\\\(begin|end)\\{([A-Za-z]+)\\}").findAll(tex).forEach { match ->
            val env=match.groupValues[2]; if(env !in environments)return false
            if(match.groupValues[1]=="begin") { if(stack.size>=8)return false; stack.addLast(env) }
            else if(stack.isEmpty() || stack.removeLast()!=env)return false
        }
        return stack.isEmpty()
    }
    /** Every brace is escaped: Android ICU (unlike the JVM) rejects a bare "}" and threw PatternSyntaxException on the glasses. */
    fun readable(tex: String): String {
        var result=tex.take(4000)
        // Spacing commands and wrappers first, so they cannot block the brace patterns below.
        result=result.replace(Regex("\\\\(?:qquad|quad)(?![A-Za-z])|\\\\[,;:! ]")," ")
        repeat(4) { result=result.replace(Regex("\\\\(?:text|mathrm|mathbf|operatorname|boxed)\\{([^\\{\\}]*)\\}")) { it.groupValues[1] } }
        result=result.replace(Regex("\\\\left|\\\\right"),"")
        // Innermost-first: \sqrt{..} then \frac{..}{..}, repeated so nesting like \frac{6\sqrt{2}}{2} resolves.
        fun group(x:String)=if(Regex("[A-Za-z0-9.,√π]+").matches(x)) x else "($x)"
        repeat(8) {
            result=result.replace(Regex("\\\\sqrt\\{([^\\{\\}]*)\\}")) { "√"+group(it.groupValues[1]) }
            result=result.replace(Regex("\\\\(?:dfrac|tfrac|frac)\\{([^\\{\\}]*)\\}\\{([^\\{\\}]*)\\}")) { group(it.groupValues[1])+"/"+group(it.groupValues[2]) }
        }
        result=result.replace(Regex("\\\\(?:dfrac|tfrac|frac)\\s*([0-9A-Za-z])\\s*([0-9A-Za-z])")) { "${it.groupValues[1]}/${it.groupValues[2]}" }
        result=result.replace(Regex("\\^\\{([^\\{\\}]*)\\}")) { "^"+group(it.groupValues[1]) }.replace(Regex("_\\{([^\\{\\}]*)\\}")) { "_"+it.groupValues[1] }
        // Function names stay readable ("\\lim_{x\\to0}" -> "lim_x→0", "\\sin x" -> "sin x") instead of being stripped below.
        val functions="lim|ln|lg|log|exp|sin|cos|tan|cot|tg|ctg|arcsin|arccos|arctan|arctg|arcctg|sinh|cosh|tanh|max|min"
        result=result.replace(Regex("\\\\($functions)(?![A-Za-z])(?=\\s*[_^(|\\\\\\{])\\s*")) { it.groupValues[1] }
        result=result.replace(Regex("\\\\($functions)(?![A-Za-z])\\s*")) { it.groupValues[1]+" " }
        val symbols=mapOf("to" to "→","Rightarrow" to "⇒","rightarrow" to "→","Leftrightarrow" to "⇔","partial" to "∂","approx" to "≈","in" to "∈","pi" to "π","alpha" to "α","beta" to "β","theta" to "θ","Delta" to "Δ","pm" to "±","times" to "×","cdot" to "·","sqrt" to "√","int" to "∫","sum" to "Σ","leq" to "≤","geq" to "≥","le" to "≤","ge" to "≥","neq" to "≠","angle" to "∠","circ" to "°","infty" to "∞","perp" to "⟂","parallel" to "∥","triangle" to "△")
        symbols.forEach { (a,b)->result=result.replace(Regex("\\\\$a(?![A-Za-z])"),b) }
        return result.replace(Regex("\\\\[A-Za-z]+"),"").replace("{","(").replace("}",")").replace("\\","").replace(Regex(" {2,}")," ").trim().take(2000)
    }
}
