package com.visionnative.glasses.math

import java.net.URI
object MathAssetPolicy {
    fun allowed(url:String,method:String):String? = try {
        val uri=URI(url)
        if(method!="GET"||uri.scheme!="https"||uri.host!="math.visionnative.invalid"||uri.port !in setOf(-1,443)||uri.rawUserInfo!=null||uri.rawQuery!=null||uri.rawFragment!=null||uri.rawPath.contains('%'))null
        else uri.path.removePrefix("/").takeIf { it in setOf("index.html","renderer.js","render.css","vendor/katex.min.js","vendor/katex.min.css")||it.matches(Regex("vendor/fonts/[A-Za-z0-9_-]+\\.(woff2?|ttf)")) }
    } catch(_:Exception){null}
}
