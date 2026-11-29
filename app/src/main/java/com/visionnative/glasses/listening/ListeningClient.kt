package com.visionnative.glasses.listening

import android.content.Context
import com.visionnative.glasses.ai.CredentialVault
import com.visionnative.glasses.network.OpenAiClient
import com.visionnative.glasses.photos.PhotoStore
import java.io.File

/** Personal build: reuses the fixed OpenAI HTTPS client and existing encrypted credential. */
class ListeningClient(context:Context,private val credential:CredentialVault){
    private val openai=OpenAiClient(context,credential)
    fun configured()=credential.hasKey()
    fun connected()=openai.connected()
    suspend fun transcribe(file:File)=openai.transcribe(file,listening=true)
    suspend fun feedback(session:ListeningSession,prompt:String,model:String,photos:PhotoStore,viewedFeedback:Int)=openai.listeningFeedback(session,prompt,model,photos,viewedFeedback)
}
