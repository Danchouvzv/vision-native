package com.visionnative.glasses.math

import com.visionnative.glasses.ai.ApiUsage
import java.util.Locale

/** Standard token-only estimate. Unknown models/pricing/context return no invented cost. */
object MathUsage {
    private data class Rate(val input:Double,val cached:Double,val output:Double)
    // USD per million tokens; official model documentation checked 2026-11-27.
    private val rates=mapOf("gpt-6.2-sol" to Rate(2.0,.10,10.0),"gpt-6.2-astra" to Rate(8.0,.40,40.0),"gpt-5.4" to Rate(2.5,.25,15.0))
    fun estimate(usage:ApiUsage):Double? {
        val rate=rates[usage.model] ?: return null
        val cached=usage.cachedInput ?: return null
        if(usage.input !in 0..272000 || usage.output<0 || cached !in 0..usage.input || usage.total!=usage.input+usage.output)return null
        return ((usage.input-cached)*rate.input+cached*rate.cached+usage.output*rate.output)/1000000
    }
    fun display(usage:ApiUsage?):String {
        if(usage==null)return "API usage unavailable for this saved answer."
        val cost=estimate(usage)
        return "API tokens: input ${usage.input}, output ${usage.output}, total ${usage.total}.\n"+
            if(cost==null)"Cost estimate unavailable." else String.format(Locale.US,"Token-cost estimate: USD %.5f (rates 2026-11-27; not a billing statement).",cost)
    }
}
