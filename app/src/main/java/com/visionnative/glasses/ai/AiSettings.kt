package com.visionnative.glasses.ai

import android.content.Context
import com.visionnative.glasses.math.LearningSubject

class AiSettings(context: Context) {
    private val prefs = context.getSharedPreferences("direct-openai", Context.MODE_PRIVATE)
    var subject: LearningSubject
        get() = runCatching { LearningSubject.valueOf(prefs.getString("subject", "GENERAL")!!) }.getOrDefault(LearningSubject.GENERAL)
        set(value) { prefs.edit().putString("subject",value.name).apply() }
    var currentModel: String
        get() = if(subject==LearningSubject.GEOMETRY)ResponsesProtocol.resolveModel(prefs.getString("geometry-model","gpt-6.2-sol"))else model
        set(value) { require(ResponsesProtocol.validModel(value));if(subject==LearningSubject.GEOMETRY)prefs.edit().putString("geometry-model",value).apply()else model=value }
    var model: String
        get() = ResponsesProtocol.resolveModel(prefs.getString("model", null))
        set(value) { require(ResponsesProtocol.validModel(value)); check(prefs.edit().putString("model", value).commit()) }
}
