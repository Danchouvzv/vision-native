package com.visionnative.glasses.math

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.webkit.*
import android.widget.FrameLayout
import android.widget.TextView
import com.google.gson.Gson
import java.io.ByteArrayInputStream

/** A formula card only. Origin/assets are fixed, networking/bridges/file/content access are disabled. */
@SuppressLint("SetJavaScriptEnabled")
class MathFormulaView(context: Context) : FrameLayout(context) {
    private val fallback=TextView(context).apply { setTextColor(Color.GREEN);textSize=21f;setPadding(8,8,8,8) }
    private var web: WebView?=null
    private var ready=false
    private var alive=true
    private var pending: Map<String,String>?=null
    private var lastPayload=""
    init {
        setBackgroundColor(Color.BLACK);addView(fallback,LayoutParams(-1,-1))
        try {
            val view=WebView(context);web=view;addView(view,LayoutParams(-1,-1));view.setBackgroundColor(Color.BLACK);view.visibility=INVISIBLE
            CookieManager.getInstance().setAcceptCookie(false);CookieManager.getInstance().setAcceptThirdPartyCookies(view,false)
            with(view.settings) {
                javaScriptEnabled=true;javaScriptCanOpenWindowsAutomatically=false;setSupportMultipleWindows(false)
                allowFileAccess=false;allowContentAccess=false
                @Suppress("DEPRECATION") allowFileAccessFromFileURLs=false
                @Suppress("DEPRECATION") allowUniversalAccessFromFileURLs=false
                domStorageEnabled=false;databaseEnabled=false;blockNetworkLoads=true;blockNetworkImage=true
                mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW;setGeolocationEnabled(false)
                safeBrowsingEnabled=true;cacheMode=WebSettings.LOAD_NO_CACHE
            }
            listOf("searchBoxJavaBridge_","accessibility","accessibilityTraversal").forEach(view::removeJavascriptInterface)
            view.webChromeClient=object:WebChromeClient(){ override fun onPermissionRequest(request: PermissionRequest){request.deny()}; override fun onConsoleMessage(message:ConsoleMessage)=true }
            view.webViewClient=object:WebViewClient(){
                override fun shouldOverrideUrlLoading(v: WebView,r: WebResourceRequest)=true
                override fun onReceivedSslError(v: WebView,h: SslErrorHandler,e: SslError){h.cancel()}
                override fun shouldInterceptRequest(v: WebView,r: WebResourceRequest):WebResourceResponse {
                    val path=allowedAsset(r.url,r.method)
                    if(path==null)return blocked()
                    return try { val mime=when { path.endsWith(".js")->"application/javascript";path.endsWith(".css")->"text/css";path.endsWith(".woff2")->"font/woff2";path.endsWith(".woff")->"font/woff";path.endsWith(".ttf")->"font/ttf";else->"text/html" }
                        WebResourceResponse(mime,if(mime.startsWith("font/"))null else "UTF-8",context.assets.open("math/$path"))
                    } catch(_:Exception){blocked()}
                }
                override fun onPageFinished(v: WebView,url: String){ if(url==ORIGIN+"index.html"&&alive){ready=true;pending?.let { draw(it) }} }
                override fun onRenderProcessGone(v:WebView,detail:RenderProcessGoneDetail):Boolean{ready=false;v.visibility=INVISIBLE;fallback.visibility=VISIBLE;removeView(v);v.destroy();web=null;return true}
            }
            view.loadUrl(ORIGIN+"index.html")
            postDelayed({if(alive&&!ready){fallback.visibility=VISIBLE;view.visibility=INVISIBLE}},3000)
        } catch(_:Exception){web=null;fallback.text="Local math renderer unavailable. Readable text remains available."}
    }
    fun render(explanation: String,latex: String,readable: String,secondary:String="") {
        val safeLatex=latex.takeIf(TexSafety::supported).orEmpty()
        fallback.text=explanation+"\n"+readable+if(safeLatex!=latex)"\nFormula format unavailable." else ""
        pending=mapOf("explanation" to (explanation+if(safeLatex!=latex)"\n"+readable+"\nFormula format unavailable." else "").take(8000),"latex" to safeLatex,"fallback" to readable.take(4000),"secondary" to secondary.takeIf(TexSafety::supported).orEmpty(),"secondaryFallback" to TexSafety.readable(secondary))
        if(ready)draw(pending!!)
    }
    private fun draw(data:Map<String,String>){
        val json=Gson().toJson(data)
        if(json==lastPayload && web?.visibility==VISIBLE)return
        lastPayload=json
        web?.evaluateJavascript("typeof window.visionMathRender==='function' ? window.visionMathRender($json) : null") { result->
            if(alive&&result.contains("\"ready\":true")){web?.visibility=VISIBLE;fallback.visibility=INVISIBLE}
            else{web?.visibility=INVISIBLE;fallback.visibility=VISIBLE;lastPayload=""}
        }
    }
    fun pan(direction:Int){web?.evaluateJavascript("window.visionMathPan(${direction*160})",null)}
    fun scroll(direction:Int){web?.evaluateJavascript("window.visionMathScroll(${direction*100})",null)}
    fun dispose(){alive=false;pending=null;web?.stopLoading();web?.loadUrl("about:blank");web?.let { removeView(it);it.destroy() };web=null;removeAllViews()}
    companion object {
        const val ORIGIN="https://math.visionnative.invalid/"
        fun allowedAsset(uri:Uri,method:String):String? = MathAssetPolicy.allowed(uri.toString(),method)
        private fun blocked()=WebResourceResponse("text/plain","UTF-8",403,"Blocked",mapOf("Cache-Control" to "no-store"),ByteArrayInputStream(ByteArray(0)))
    }
}
