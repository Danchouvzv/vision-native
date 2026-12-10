package com.visionnative.glasses.math

object MathSavedResult {
    const val PREFIX="VN_MATH_V1\n"
    fun encode(json:String):String { MathContract.parse(json);return PREFIX+json }
    fun decode(saved:String):MathDocument?{
        if(!saved.startsWith(PREFIX))return null
        val json=saved.removePrefix(PREFIX)
        return try{MathContract.parse(json)}catch(e:Exception){
            if(e is InvalidMathOutput&&e.reason=="UNSAFE_CONTENT")throw e
            MathContract.lenient(json,(e as? InvalidMathOutput)?.reason ?: "INTERNAL") ?: throw e
        }
    }
}
