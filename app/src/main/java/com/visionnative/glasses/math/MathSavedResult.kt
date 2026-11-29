package com.visionnative.glasses.math

object MathSavedResult {
    const val PREFIX="VN_MATH_V1\n"
    fun encode(json:String):String { MathContract.parse(json);return PREFIX+json }
    fun decode(saved:String):MathDocument?=if(saved.startsWith(PREFIX))MathContract.parse(saved.removePrefix(PREFIX))else null
}
