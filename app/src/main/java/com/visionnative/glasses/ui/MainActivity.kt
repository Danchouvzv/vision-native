package com.visionnative.glasses.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModelProvider
import com.visionnative.glasses.BuildConfig
import com.visionnative.glasses.camera.CameraController
import com.visionnative.glasses.input.*
import com.visionnative.glasses.model.*
import com.visionnative.glasses.math.*
import com.visionnative.glasses.photos.PhotoStore
import com.visionnative.glasses.session.SessionViewModel
import com.visionnative.glasses.util.Diagnostics
import kotlinx.coroutines.*
import com.visionnative.glasses.voice.*
import com.visionnative.glasses.listening.*

/** Native Views, one explicit selectable list. No focus depends on vendor key assumptions. */
class MainActivity : ComponentActivity() {
    private lateinit var vm: SessionViewModel
    private lateinit var listening:ListeningViewModel
    private var listeningActions=false
    private val listeningScreens=setOf(Screen.LISTENING_HOME,Screen.LISTENING_RECORDING,Screen.LISTENING_STATUS,Screen.LISTENING_TRANSCRIPT,Screen.LISTENING_REVIEW,Screen.LISTENING_FEEDBACK_CONFIRM,Screen.LISTENING_FEEDBACK,Screen.LISTENING_SESSIONS,Screen.LISTENING_DELETE,Screen.LISTENING_VOICE,Screen.LISTENING_SETTINGS)
    private val listeningReadScreens=setOf(Screen.LISTENING_TRANSCRIPT,Screen.LISTENING_REVIEW,Screen.LISTENING_FEEDBACK)
    private lateinit var root: LinearLayout
    private lateinit var content: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var header: TextView
    private lateinit var footer: TextView
    private val router = InputRouter()
    private val navigationGate = NavigationGate()
    private val selection = Selection()
    private val buttons = mutableListOf<Pair<TextView, () -> Unit>>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var camera: CameraController? = null
    private var cameraJob: Job? = null
    private var preview: Surface? = null
    private var previewTexture: TextureView? = null
    private var lastScreen: Screen? = null
    private var thumbnailJob: Job? = null
    private var bitmap: Bitmap? = null
    private var learn: InputAction? = null
    private var mathPanel: MathResultPanel? = null
    private var mathPanelDocument: MathDocument? = null
    private var mathPanelKey=""
    private val voice by lazy { VoiceCapture(this,scope) }
    private val voiceScreens=setOf(Screen.VOICE_READY,Screen.VOICE_LISTENING,Screen.VOICE_PROCESSING,Screen.VOICE_CONFIRMATION,Screen.VOICE_THINKING,Screen.VOICE_ERROR)
    private var resultY = 0
    private var resultActions = false
    private var transcriptActions=false
    private var lastResultKey=""
    private var resumed = false
    private val green = Color.rgb(0, 255, 102)
    private val prefs by lazy { getSharedPreferences("input", MODE_PRIVATE) }
    private val cameraStates = setOf(Screen.CAMERA_OPENING, Screen.CAMERA_READY, Screen.CAPTURING)
    private val gestures by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent): Boolean { route(InputAction.ACTIVATE); return true }
            override fun onFling(first: MotionEvent?, last: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (first == null) return false
                val delta = if (kotlin.math.abs(last.x - first.x) > kotlin.math.abs(last.y - first.y)) last.x - first.x else last.y - first.y
                if (kotlin.math.abs(delta) < dp(24)) return false
                val reverse = prefs.getBoolean("reverse", false)
                route(if ((delta < 0) xor reverse) InputAction.NEXT else InputAction.PREVIOUS, last.eventTime)
                return true
            }
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vm = ViewModelProvider(this)[SessionViewModel::class.java]
        listening=ViewModelProvider(this)[ListeningViewModel::class.java]
        InputAction.values().forEach { action -> if (prefs.contains("key_${action.name}")) router.bind(prefs.getInt("key_${action.name}", 0), action) }
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK) }
        header = text("VISION NATIVE", 19f)
        root.addView(header, LinearLayout.LayoutParams(-1, -2))
        scroll = ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = true; setBackgroundColor(Color.BLACK) }
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content, FrameLayout.LayoutParams(-1, -2))
        scroll.setOnScrollChangeListener { _, _, y, _, _ ->
            if (lastScreen == Screen.RESULT && !resultActions) {
                val percent = (y * 100 / (content.height - scroll.height).coerceAtLeast(1)).coerceIn(0, 100)
                footer.text = "SCROLL $percent% | TAP: ACTIONS | BACK: PHOTOS"
            }
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        footer = text("SWIPE: SELECT | TAP: OPEN | BACK: RETURN", 12f)
        root.addView(footer, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
        root.post { applyViewport(); Diagnostics.event("VIEWPORT", "widthPx=${root.width} heightPx=${root.height} density=${resources.displayMetrics.density}") }
        vm.ui.observe(this) { render(it) }
        listening.ui.observe(this){l->
            if(vm.state.screen==Screen.LISTENING_RECORDING&&!l.recording){vm.move(Screen.LISTENING_HOME);return@observe}
            if(vm.state.screen in listeningScreens)render(vm.state)
        }
        Diagnostics.event("APP_STARTED", "sdk=${android.os.Build.VERSION.SDK_INT} model=${android.os.Build.MODEL}")
    }
    private fun applyViewport() {
        val margin = prefs.getInt("inset", 5)
        root.setPadding((root.width * margin / 100).coerceAtLeast(dp(4)), (root.height * margin / 100).coerceAtLeast(dp(4)), (root.width * margin / 100).coerceAtLeast(dp(4)), (root.height * margin / 100).coerceAtLeast(dp(4)))
    }
    private fun text(value: String, size: Float = 18f) = TextView(this).apply {
        text = value; setTextColor(green); textSize = size; typeface = Typeface.MONOSPACE
        setPadding(dp(4), dp(3), dp(4), dp(3)); setLineSpacing(dp(2).toFloat(), 1.05f)
        setHorizontallyScrolling(false)
    }
    private fun line(value: String, size: Float = 18f) { content.addView(text(value, size), LinearLayout.LayoutParams(-1, -2)) }
    private fun button(label: String, enabled: Boolean = true, action: () -> Unit) {
        val view = text(label).apply { minHeight = dp(40); gravity = Gravity.CENTER_VERTICAL; tag = label; alpha = if (enabled) 1f else .5f }
        content.addView(view, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(2), 0, dp(2)) })
        // Disabled actions explain their prerequisite without hiding the selected label.
        buttons.add(view to if (enabled) action else { { vm.message("Capture a photo first") } })
    }
    private fun render(state: UiState) {
        if (isFinishing || isDestroyed) return
        if (state.screen == Screen.API_KEY_SETTINGS || state.screen == Screen.KEY_DELETE_CONFIRMATION || state.screen==Screen.LISTENING_SETTINGS) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val changed = lastScreen != state.screen
        val answerKey="${vm.conversation?.id}/${vm.activeTurnId}/${vm.mathDemo}"
        val resultContentChanged=state.screen==Screen.RESULT&&answerKey!=lastResultKey
        if(resultContentChanged){lastResultKey=answerKey;resultActions=false;resultY=0;selection.reset()}
        if (changed) {
            if (lastScreen == Screen.RESULT) resultY = scroll.scrollY
            if (lastScreen in cameraStates && state.screen !in cameraStates) closeCamera()
            if(lastScreen in listeningScreens&&state.screen !in listeningScreens&&!vm.externalCapture)listening.pause()
            lastScreen = state.screen
            selection.reset()
            if (state.screen == Screen.RESULT) resultActions = false
            if(state.screen==Screen.VOICE_CONFIRMATION)transcriptActions=false
            if(state.screen in listeningReadScreens)listeningActions=false
        }
        if(!changed&&state.screen==Screen.LISTENING_RECORDING){
            header.text="● ENGLISH LISTENING — RECORDING"
            content.findViewWithTag<TextView>("listening-meter")?.text=listeningMeter()
            return
        }
        // Keep the live TextureView/session intact when READY changes to CAPTURING.
        if (!changed && state.screen in cameraStates) { header.text = "VISION NATIVE | ${state.photos.size} PHOTOS"; return }
        if (state.screen == Screen.CAMERA_READY || state.screen == Screen.CAPTURING) {
            header.text = if (state.screen == Screen.CAPTURING) "CAPTURING — PLEASE WAIT" else "READY TO CAPTURE"
            footer.text = if (state.screen == Screen.CAPTURING) "BACK: CANCEL" else "TAP: CAPTURE | BACK: CANCEL"
            if (state.screen == Screen.CAMERA_READY) {
                val opening = content.findViewWithTag<TextView>("camera-status")
                opening?.text = state.message
            }
            return
        }
        thumbnailJob?.cancel(); thumbnailJob = null
        content.removeAllViews()
        bitmap?.recycle(); bitmap = null
        buttons.clear()
        header.text = "VISION NATIVE | ${state.photos.size} PHOTO${if (state.photos.size == 1) "" else "S"}"
        footer.text = "SWIPE: SELECT | TAP: OPEN | BACK: RETURN"
        if (state.message.isNotEmpty() && state.screen != Screen.MATH_RESULT&&state.screen !in listeningScreens) line(state.message, 16f)
        when (state.screen) {
            Screen.HOME -> {
                if (!state.loaded) line("Storage must load before capture.")
                else {
                    button("CAPTURE PHOTO") { openCameraScreen() }
                    button("VIEW PHOTOS", state.photos.isNotEmpty()) { vm.move(Screen.PHOTO_GALLERY) }
                    button("RETAKE LAST", state.photos.isNotEmpty()) { openCameraScreen(state.photos.last().id) }
                    button("ANALYZE ALL", state.photos.isNotEmpty()) { vm.analyze() }
                    button("SUBJECTS") { vm.move(Screen.SUBJECTS,"CHOOSE SUBJECT") }
                    button("RESTART SESSION") { vm.move(Screen.RESTART_CONFIRMATION, "DELETE ALL PHOTOS AND RESULT?") }
                }
                button("SETTINGS / EXIT") { vm.move(Screen.SETTINGS) }
            }
            Screen.CAMERA_OPENING -> {
                val status = text("OPENING CAMERA…").apply { tag = "camera-status" }
                content.addView(status)
                val texture = TextureView(this)
                previewTexture = texture
                content.addView(texture, LinearLayout.LayoutParams(-1, dp(140)))
                texture.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(t: SurfaceTexture, width: Int, height: Int) {
                        if (cameraJob?.isActive != true && camera == null && resumed) startCamera(t)
                    }
                    override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) = Unit
                    override fun onSurfaceTextureUpdated(t: SurfaceTexture) = Unit
                    override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean { if (vm.state.screen in cameraStates) { closeCamera(); vm.cameraError("Preview surface lost — retry") }; return true }
                }
                if (resumed) scheduleNoPreviewFallback()
                line("TAP WHEN READY TO CAPTURE\nBACK: CANCEL", 17f)
            }
            Screen.CAPTURE_ERROR -> { button("RETRY CAPTURE") { openCameraScreen(vm.replacement,vm.externalCapture) }; button("BACK TO MENU") { if(vm.externalCapture)vm.cancelExternalCapture()else vm.back() } }
            Screen.PHOTO_GALLERY -> {
                if (state.photos.isEmpty()) line("0 PHOTOS")
                state.photos.forEachIndexed { i, p -> button("PHOTO ${i + 1} — ${p.width}×${p.height}") { vm.selectPhoto(i) } }
                button("CAPTURE ANOTHER") { openCameraScreen() }
                button("ANALYZE ALL", state.photos.isNotEmpty()) { vm.analyze() }
                button("BACK TO MENU") { vm.back() }
            }
            Screen.PHOTO_DETAIL -> {
                val p = state.photos.getOrNull(state.selectedPhoto)
                if (p == null) { line("0 PHOTOS"); button("BACK") { vm.back() } }
                else {
                    line("PHOTO ${state.selectedPhoto + 1} / ${state.photos.size}")
                    val image = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = "Saved photo ${state.selectedPhoto + 1}" }
                    content.addView(image, LinearLayout.LayoutParams(-1, dp(130)))
                    thumbnailJob = scope.launch {
                        var decoded: Bitmap? = null
                        try { withContext(Dispatchers.IO) { decoded = PhotoStore.decodeSampled(vm.store.file(p), 640) }; ensureActive(); bitmap = decoded; image.setImageBitmap(decoded); decoded = null }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { image.contentDescription = "Photo read error" }
                        finally { decoded?.recycle() }
                    }
                    button("PREVIOUS PHOTO") { vm.selectPhoto((state.selectedPhoto - 1 + state.photos.size) % state.photos.size) }
                    button("NEXT PHOTO") { vm.selectPhoto((state.selectedPhoto + 1) % state.photos.size) }
                    button("RETAKE THIS PHOTO") { openCameraScreen(p.id) }
                    button("DELETE THIS PHOTO") { vm.deleteSelected() }
                    button("BACK TO PHOTOS") { vm.move(Screen.PHOTO_GALLERY) }
                }
            }
            Screen.NETWORK_CHECK, Screen.ANALYZING -> { button("CANCEL / BACK") { vm.back() } }
            Screen.ANALYSIS_ERROR -> { button("RETRY ANALYSIS") { vm.analyze() }; button("BACK TO PHOTOS") { vm.move(Screen.PHOTO_GALLERY) }; button("SETTINGS") { vm.back(); vm.move(Screen.SETTINGS) } }
            Screen.ANALYSIS_CONFIRMATION -> {
                button("CANCEL — KEEP PHOTOS") { vm.back() }
                button("CONFIRM / SEND TO OPENAI") { vm.confirmAnalysis() }
            }
            Screen.RESULT -> {
                line(vm.answerLabel,16f)
                line(vm.displayedText, 19f)
                button("READ ANSWER / SCROLL") { resultActions=false;scroll.smoothScrollTo(0,0);footer.text="SWIPE: SCROLL | TAP: ACTIONS | BACK: PHOTOS" }
                if(!vm.mathDemo){button("ASK BY VOICE") { vm.openVoice() };button("SESSION HISTORY") { vm.history() };button("ORIGINAL ANSWER / DIAGRAM") { vm.showTurn(null) };button("PREVIOUS ANSWER") { vm.navigateAnswer(-1) };button("NEXT ANSWER") { vm.navigateAnswer(1) }}
                if(vm.displayedMath!=null)button("FORMATTED MATHEMATICS") { vm.move(Screen.MATH_RESULT) }
                button("BACK TO PHOTOS") { vm.move(Screen.PHOTO_GALLERY) }
                button("ANALYZE AGAIN") { vm.analyze() }
                button("NEW SESSION") { vm.move(Screen.RESTART_CONFIRMATION, "DELETE ALL PHOTOS AND RESULT?") }
                Diagnostics.event("RESULT_RENDERED", "characters=${state.result.length}")
                footer.text = "SWIPE: SCROLL | TAP: ACTIONS | BACK: PHOTOS"
            }
            Screen.SUBJECTS -> {
                LearningSubject.values().forEach { subject -> button(subject.title) { vm.setSubject(subject);if(subject==LearningSubject.ENGLISH)vm.move(Screen.ENGLISH_MENU)else vm.move(Screen.HOME,"SUBJECT: ${subject.title}") } }
                button("BACK") { vm.back() }
            }
            Screen.MATH_RESULT -> {
                val document=vm.displayedMath
                if(document==null){line("NO VALID MATHEMATICAL RESULT");button("BACK") { vm.back() }}
                else {
                    val key="${vm.conversation?.id}/${vm.activeTurnId}/${vm.selectedQuestion}/${vm.mathDemo}"
                    if(mathPanelDocument!==document||mathPanelKey!=key){
                        mathPanel?.dispose();mathPanelDocument=document;mathPanelKey=key
                        val follow=vm.currentFollowUp
                        val explanation=if(follow==null)"" else buildString {
                            append(follow.kind.uppercase());append(": ");append(follow.explanation)
                            if(follow.requiresVisualReview)append("\nREATTACH PHOTO TO CHECK: ${follow.visualReason}")
                        }
                        mathPanel=MathResultPanel(
                            this,document,
                            if(vm.mathDemo)"LOCAL DEMO — NO API CALL / NO TOKEN USAGE" else vm.displayedUsage,
                            if(vm.activeTurnId==null&&!vm.mathDemo)vm.selectedQuestion.coerceIn(0,document.questions.lastIndex)else 0,
                            explanation,{vm.selectQuestion(it)},
                            if(vm.activeTurnId!=null)vm.viewedDiagram else null,
                            if(vm.mathDemo)"LOCAL DIAGRAM FIXTURE" else vm.diagramVersionLabel
                        ){action->when(action){
                            MathAction.ASK_VOICE->vm.openVoice()
                            MathAction.HISTORY->vm.history()
                            MathAction.ORIGINAL->vm.showTurn(null)
                            MathAction.PREVIOUS_ANSWER->vm.navigateAnswer(-1)
                            MathAction.NEXT_ANSWER->vm.navigateAnswer(1)
                            MathAction.TEXT->vm.move(Screen.RESULT,if(vm.mathDemo)"LOCAL DEMO — NOT AI" else "READABLE MATHEMATICS")
                            MathAction.PHOTOS->vm.move(Screen.PHOTO_GALLERY)
                            MathAction.RETAKE->{val photo=vm.state.photos.lastOrNull();if(photo!=null)openCameraScreen(photo.id)else{vm.back();vm.message("CAPTURE A PHOTO FIRST")}}
                            else->Unit
                        }}
                    }
                    header.text=if(vm.mathDemo)"LOCAL MATH DEMO — NOT AI" else vm.answerLabel
                    content.addView(mathPanel,LinearLayout.LayoutParams(-1,scroll.height.coerceAtLeast(dp(220))))
                    scroll.post { mathPanel?.layoutParams=LinearLayout.LayoutParams(-1,scroll.height.coerceAtLeast(dp(120))) }
                    footer.text="SWIPE: SELECT | TAP: OPEN | BACK: PHOTOS"
                }
            }
            Screen.ENGLISH_MENU -> {
                button("PHOTO PRACTICE — EXISTING FLOW") { vm.setSubject(LearningSubject.ENGLISH);vm.move(Screen.HOME,"ENGLISH PHOTO PRACTICE") }
                button("LISTENING") { listening.open();vm.move(Screen.LISTENING_HOME) }
                button("BACK TO SUBJECTS") { vm.move(Screen.SUBJECTS) }
            }
            Screen.LISTENING_HOME -> {
                val l=listening.state;val s=l.session
                line("ENGLISH / LISTENING",18f);line(l.message,15f)
                if(s==null)button("LOAD / RETRY") { listening.open() }
                else{
                    line("AUDIO ${l.durationMs/60000}:${(l.durationMs/1000%60).toString().padStart(2,'0')} | ${s.segments.size} WAV FILES\n${s.photos.size} QUESTION PHOTOS | ${listening.pending} SEGMENTS PENDING",15f)
                    button("START / CONTINUE RECORDING") { startListeningRecording() }
                    button("TRANSCRIPTION STATUS") { vm.move(Screen.LISTENING_STATUS) }
                    button("TRANSCRIBE SAVED AUDIO / RETRY") { listening.retryTranscription();vm.move(Screen.LISTENING_STATUS) }
                    button("CAPTURE QUESTIONS (${s.photos.size}/6)") { if(s.photos.size>=6)listening.status("SIX QUESTION PHOTOS MAXIMUM")else openCameraScreen(listeningTarget=true) }
                    if(s.photos.isNotEmpty())button("DELETE LAST QUESTION PHOTO") { listening.deleteLastQuestion() }
                    button("REVIEW PRACTICE ANSWERS") { vm.move(Screen.LISTENING_REVIEW) }
                    button("VIEW TRANSCRIPT") { vm.move(Screen.LISTENING_TRANSCRIPT) }
                    button("VIEW FEEDBACK") { vm.move(Screen.LISTENING_FEEDBACK) }
                    button("NEW SESSION — KEEP THIS ONE") { listening.newSession() }
                    button("SAVED LISTENING SESSIONS") { vm.move(Screen.LISTENING_SESSIONS) }
                    button("CLEAR / DELETE THIS SESSION") { vm.move(Screen.LISTENING_DELETE) }
                }
                button("OPENAI SETTINGS — EXISTING KEY") { vm.move(Screen.LISTENING_SETTINGS) }
                button("MICROPHONE DIAGNOSTICS") { listening.status(VoiceCapture.report(this)) }
                button("TEST MICROPHONE — 2 SECONDS / DELETE") { if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),42)else{listening.status("● MICROPHONE ON — LOCAL TEST / NO UPLOAD");voice.testMicrophone{listening.status(it)}} }
                button("BACK TO ENGLISH") { voice.cancel();listening.pause();vm.move(Screen.ENGLISH_MENU) }
            }
            Screen.LISTENING_RECORDING -> {
                header.text="● ENGLISH LISTENING — RECORDING"
                content.addView(text(listeningMeter(),18f).apply{tag="listening-meter"})
                button("STOP RECORDING / FINALIZE") { listening.stopRecording() }
                footer.text="MICROPHONE ON | TAP: STOP | BACK: STOP"
            }
            Screen.LISTENING_STATUS -> {
                val l=listening.state;line(l.message,16f);line("${listening.pending} PENDING / ${l.session?.segments?.size ?: 0} SAVED\n${listening.connectionStatus()}\nAudio backup is kept. Empty recognition is marked uncertain.",15f)
                l.session?.segments?.filter{it.status!="DONE"}?.take(12)?.forEach{line("SEGMENT ${it.index+1}: ${it.status} / TRY ${it.attempts} / ${it.error}",13f)}
                button("RETRY SAVED AUDIO") { listening.retryTranscription() }
                button("BACK") { vm.move(Screen.LISTENING_HOME) }
            }
            Screen.LISTENING_TRANSCRIPT -> {
                line(listening.transcriptText(),19f)
                button("READ / SCROLL") { listeningActions=false;scroll.smoothScrollTo(0,0) }
                button("PREVIOUS FIVE SEGMENTS") { listeningActions=false;listening.transcriptPage(-1);scroll.post{scroll.scrollTo(0,0)} }
                button("NEXT FIVE SEGMENTS") { listeningActions=false;listening.transcriptPage(1);scroll.post{scroll.scrollTo(0,0)} }
                button("BACK") { vm.move(Screen.LISTENING_HOME) }
            }
            Screen.LISTENING_REVIEW -> {
                line("YOUR PRACTICE ATTEMPTS\n"+(listening.state.session?.attemptedAnswers?.ifBlank{"NONE YET"} ?: "NO SESSION"),19f)
                line(listening.state.message,15f)
                button("ADD ATTEMPT BY VOICE") { listening.prepareVoice("ATTEMPT");vm.move(Screen.LISTENING_VOICE) }
                button("GET FEEDBACK — CONFIRM FIRST") { vm.move(Screen.LISTENING_FEEDBACK_CONFIRM) }
                button("CLEAR MY ATTEMPTS") { listening.clearAttempts() }
                button("READ / SCROLL") { listeningActions=false;scroll.smoothScrollTo(0,0) }
                button("BACK") { vm.move(Screen.LISTENING_HOME) }
            }
            Screen.LISTENING_FEEDBACK_CONFIRM -> {
                line("SEND COMPLETE TRANSCRIPT, ${listening.state.session?.photos?.size ?: 0} QUESTION PHOTOS, ATTEMPTED ANSWERS AND HISTORY DIRECTLY TO OPENAI?\nUses your existing OpenAI API quota.",17f)
                line(listening.state.message,15f)
                button("CANCEL") { vm.move(Screen.LISTENING_REVIEW) }
                button("CONFIRM / GET FEEDBACK") { listening.getFeedback(vm.aiSettings.currentModel);vm.move(Screen.LISTENING_FEEDBACK) }
            }
            Screen.LISTENING_FEEDBACK -> {
                line(listening.state.message,15f);line(listening.feedbackText(),19f)
                if(listening.state.feedbackBusy)button("CANCEL FEEDBACK REQUEST") { listening.cancelFeedback() }
                else{
                    button("READ / SCROLL") { listeningActions=false;scroll.smoothScrollTo(0,0) }
                    button("PREVIOUS FEEDBACK") { listeningActions=false;listening.feedback(-1);scroll.post{scroll.scrollTo(0,0)} }
                    button("NEXT FEEDBACK") { listeningActions=false;listening.feedback(1);scroll.post{scroll.scrollTo(0,0)} }
                    button("ASK FOLLOW-UP BY VOICE") { listening.prepareVoice("FOLLOWUP");vm.move(Screen.LISTENING_VOICE) }
                    button("REVIEW ATTEMPTS / RETRY") { vm.move(Screen.LISTENING_REVIEW) }
                }
                button("BACK") { listening.cancelFeedback();vm.move(Screen.LISTENING_HOME) }
            }
            Screen.LISTENING_VOICE -> {
                val l=listening.state;line(l.message,18f)
                if(l.voicePhase=="CONFIRM"&&l.voicePurpose=="FOLLOWUP")line("Confirm sends the complete transcript, saved question photos and prior feedback directly to OpenAI.",14f)
                when(l.voicePhase){
                    "LISTENING"->button("STOP / TRANSCRIBE") { voice.stop() }
                    "PROCESSING"->line("PROCESSING AUDIO — UP TO 65 SECONDS",15f)
                    "CONFIRM"->{button("CANCEL — DO NOT SEND") { voice.cancel();vm.move(Screen.LISTENING_REVIEW) };button(if(l.voicePurpose=="ATTEMPT")"CONFIRM / SAVE MY ATTEMPT" else "CONFIRM / ASK FOLLOW-UP") { if(l.voicePurpose=="ATTEMPT"){listening.saveAttempt();vm.move(Screen.LISTENING_REVIEW)}else{listening.getFeedback(vm.aiSettings.currentModel,true);vm.move(Screen.LISTENING_FEEDBACK)} };button("RETRY VOICE") { listening.prepareVoice(l.voicePurpose) }}
                    else->button("TAP TO SPEAK") { startListeningVoice() }
                }
                button("CANCEL / BACK") { voice.cancel();vm.move(Screen.LISTENING_REVIEW) }
            }
            Screen.LISTENING_SESSIONS -> {
                listening.state.sessions.forEach{s->button("${java.text.SimpleDateFormat("MMM d HH:mm",java.util.Locale.US).format(java.util.Date(s.createdAt))} / ${s.segments.size} WAV / ${s.photos.size} PHOTOS") { listening.choose(s.id);vm.move(Screen.LISTENING_HOME) }}
                button("BACK") { vm.move(Screen.LISTENING_HOME) }
            }
            Screen.LISTENING_DELETE -> { line("DELETE THIS SESSION'S AUDIO, TRANSCRIPT, QUESTION PHOTOS AND FEEDBACK?\nOther subjects and sessions stay.",18f);button("CANCEL") { vm.move(Screen.LISTENING_HOME) };button("CONFIRM DELETE") { listening.deleteSession();vm.move(Screen.LISTENING_HOME) } }
            Screen.LISTENING_SETTINGS -> {
                line("${listening.connectionStatus()}\n${listening.state.message}",17f)
                button("ADD / REPLACE OPENAI KEY — USB") { listening.setup() }
                button("STOP USB SETUP") { listening.closeSetup() }
                button("BACK") { listening.closeSetup();listening.retryTranscription();vm.move(Screen.LISTENING_HOME) }
            }
            Screen.VOICE_READY -> {
                button("TAP TO SPEAK") { startVoice() }
                button("LANGUAGE: ${if(vm.voiceLanguage=="auto")"AUTO / SYSTEM LOCALE" else vm.voiceLanguage}") { vm.setVoiceLanguage() }
                button("OPENAI AUDIO: ${vm.voiceForceAudio}") { vm.toggleVoiceAudio() }
                button("CANCEL — BACK TO ANSWER") { voice.cancel();vm.cancelVoice() }
            }
            Screen.VOICE_LISTENING -> {
                header.text="● LISTENING — MICROPHONE ON"
                button("STOP / TRANSCRIBE") { voice.stop() }
                button("CANCEL RECORDING") { voice.cancel();vm.cancelVoice() }
            }
            Screen.VOICE_PROCESSING -> { header.text="PROCESSING AUDIO";button("CANCEL") { voice.cancel();vm.cancelVoice() } }
            Screen.VOICE_CONFIRMATION -> {
                header.text="TRANSCRIPT — REVIEW BEFORE SEND"
                button("CANCEL — DO NOT SEND") { voice.cancel();vm.cancelVoice() }
                button("SEND — ASK AI") { vm.sendFollowUp() }
                button("RETRY VOICE") { voice.cancel();vm.retryVoice() }
                button("READ TRANSCRIPT / SCROLL") { transcriptActions=false;scroll.smoothScrollTo(0,0);footer.text="SWIPE: READ | TAP: ACTIONS | BACK: CANCEL" }
                button("ATTACH ALL ${state.photos.size} ORIGINAL PHOTOS: ${vm.attachVoicePhotos}") { vm.toggleVoicePhotos() }
                footer.text=if(transcriptActions)"SWIPE: SELECT | TAP: OPEN | BACK: CANCEL" else "SWIPE: READ | TAP: ACTIONS | BACK: CANCEL"
                line(vm.transcriptionUsage ?: "Transcription usage unavailable / system recognition.",12f)
                button("CANCEL") { voice.cancel();vm.cancelVoice() }
            }
            Screen.VOICE_THINKING -> { header.text="AI THINKING — FOLLOW-UP";button("CANCEL REQUEST") { vm.cancelVoice() } }
            Screen.VOICE_ERROR -> {
                if(TranscriptRules.valid(vm.transcript))button("REVIEW TRANSCRIPT / RETRY SEND") { vm.retryConfirmedTranscript() }
                button("RETRY VOICE") { voice.cancel();vm.retryVoice() }
                button("BACK TO ANSWER") { voice.cancel();vm.cancelVoice() }
            }
            Screen.CONVERSATION_HISTORY -> {
                val c=vm.conversation
                if(c==null)line("NO SAVED CONVERSATION")
                else{
                    button("Q${ConversationRules.questionNumber(c,vm.selectedQuestion)} — ORIGINAL ANSWER / DIAGRAM") { vm.showTurn(null) }
                    c.turns.forEachIndexed{i,t->button("Q${ConversationRules.questionNumber(c,t.questionIndex)} — FOLLOW-UP ${i+1}${if(vm.activeTurnId==t.id)" ◀" else ""}") { vm.showTurn(t.id) }}
                    if(c.turns.isEmpty())line("NO FOLLOW-UPS YET")
                }
                button("DELETE CONVERSATION / AUDIO") { vm.move(Screen.CONVERSATION_DELETE_CONFIRMATION,"DELETE FOLLOW-UP HISTORY AND TEMPORARY AUDIO?\nOriginal answer, photos and API key stay.") }
                button("BACK") { vm.showTurn(vm.activeTurnId) }
            }
            Screen.CONVERSATION_DELETE_CONFIRMATION -> { button("CANCEL") { vm.history() };button("CONFIRM DELETE CONVERSATION") { voice.cancel();vm.deleteConversation() } }
            Screen.MIC_DIAGNOSTICS -> {
                button("REFRESH CAPABILITIES") { voice.cancel();vm.message(VoiceCapture.report(this)) }
                button("TEST MICROPHONE — 2 SECONDS / DELETE") {
                    if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),41)
                    else{vm.message("● MICROPHONE ON — LOCAL 2-SECOND TEST\nNo audio upload.");voice.testMicrophone{vm.message(it)}}
                }
                button("DELETE TEMPORARY AUDIO") { voice.cancel();vm.clearAudioFiles() }
                button("BACK") { voice.cancel();vm.move(Screen.SETTINGS) }
            }
            Screen.RESTART_CONFIRMATION -> { button("CANCEL") { vm.back() }; button("CONFIRM DELETE SESSION") { resultY = 0; vm.restart() } }
            Screen.SETTINGS -> {
                line("DIRECT OPENAI\nModel: ${vm.aiSettings.currentModel}\nAPI key: ${if (vm.vault.hasKey()) "STORED" else "NOT SET"}", 15f)
                button("SUBJECTS") { vm.move(Screen.SUBJECTS,"CHOOSE SUBJECT") }
                button("MICROPHONE DIAGNOSTICS") { vm.move(Screen.MIC_DIAGNOSTICS,VoiceCapture.report(this)) }
                button("SESSION HISTORY") { vm.history() }
                button("LOCAL MATH DEMO — OFFLINE") { vm.showMathDemo() }
                button("API KEY SETTINGS") { vm.openKeySettings() }
                button("AI MODEL") { vm.move(Screen.AI_MODEL_SETTINGS, "CHOOSE IMAGE MODEL\nCurrent: ${vm.aiSettings.currentModel}") }
                button("AI CONNECTION TEST — WITH KEY") { vm.openAiConnectionTest() }
                button("NETWORK TEST — NO KEY") { vm.checkOpenAi() }
                button("INPUT DIAGNOSTICS") { vm.move(Screen.INPUT_DIAGNOSTICS) }
                button("REVERSE SWIPE: ${prefs.getBoolean("reverse", false)}") { prefs.edit().putBoolean("reverse", !prefs.getBoolean("reverse", false)).apply(); render(vm.state) }
                button("SWIPE FILTER: ${prefs.getInt("swipeQuietMs", 180)} MS") {
                    val intervals = listOf(0, 100, 180, 250, 350)
                    val next = (intervals.indexOf(prefs.getInt("swipeQuietMs", 180)) + 1) % intervals.size
                    prefs.edit().putInt("swipeQuietMs", intervals[next]).apply()
                    navigationGate.reset()
                    render(vm.state)
                }
                button("OPTICAL INSET: ${prefs.getInt("inset", 5)}%") { prefs.edit().putInt("inset", (prefs.getInt("inset", 5) + 5) % 25).apply(); applyViewport(); render(vm.state) }
                if (state.result.isNotBlank()) button("LAST RESULT") { vm.showSavedResult() }
                button("EXIT") { finish() }
                button("BACK") { vm.back() }
            }
            Screen.INPUT_DIAGNOSTICS -> {
                line("Standard DPAD/Enter defaults are provisional. Vendor mappings require physical calibration.\n${android.os.Build.MODEL} / API ${android.os.Build.VERSION.SDK_INT}\n${Diagnostics.tail()}", 13f)
                InputAction.values().forEach { action -> button("LEARN ${action.name}") { learn = action; vm.message("Perform ${action.name} physical key action now. Key is recorded on release.") } }
                button("REFRESH INPUT LOG") { render(vm.state) }
                button("BACK") { learn = null; vm.back() }
            }
            Screen.API_KEY_SETTINGS -> {
                button("USB: ADD / REPLACE KEY") { vm.startProvisioning() }
                button("STOP USB SETUP") { vm.stopProvisioning() }
                button("DELETE SAVED KEY") { vm.move(Screen.KEY_DELETE_CONFIRMATION, "DELETE API KEY?\nPhotos and results will be kept.") }
                button("BACK") { vm.move(Screen.SETTINGS) }
            }
            Screen.KEY_DELETE_CONFIRMATION -> {
                button("CANCEL") { vm.openKeySettings() }
                button("CONFIRM DELETE KEY") { vm.deleteCredential() }
            }
            Screen.AI_MODEL_SETTINGS -> {
                com.visionnative.glasses.ai.ResponsesProtocol.selectableModels.forEach { model -> button(model.uppercase()) { vm.setModel(model) } }
                button("BACK") { vm.move(Screen.SETTINGS) }
            }
            Screen.AI_CONNECTION_TEST -> { button("RUN TEXT-ONLY AI TEST") { vm.runAiConnectionTest() }; button("BACK / CANCEL") { vm.back() } }
            Screen.OPENAI_DIAGNOSTICS -> {
                line("Test while connected through your iPhone. HTTP 401 is expected without a key.", 15f)
                button("TEST AGAIN") { vm.checkOpenAi() }
                button("BACK") { vm.back() }
            }
            else -> Unit
        }
        if(state.screen in listeningReadScreens)footer.text=if(listeningActions)"SWIPE: SELECT | TAP: OPEN | BACK: RETURN" else "SWIPE: READ | TAP: ACTIONS | BACK: RETURN"
        selection.resize(buttons.size)
        highlight(false)
        if (changed||resultContentChanged) scroll.post { scroll.scrollTo(0, if (state.screen == Screen.RESULT) resultY else 0) }
    }
    private fun highlight(reveal: Boolean = true) {
        buttons.forEachIndexed { i, pair ->
            pair.first.text = (if (i == selection.index) "▶ " else "  ") + pair.first.tag
            pair.first.background = GradientDrawable().apply { setColor(if (i == selection.index) Color.rgb(0, 48, 10) else Color.BLACK); setStroke(dp(if (i == selection.index) 2 else 1), green) }
        }
        if (reveal) buttons.getOrNull(selection.index)?.first?.let { view -> scroll.post { scroll.smoothScrollTo(0, view.top.coerceAtMost((content.height - scroll.height).coerceAtLeast(0))) } }
    }
    private fun route(action: InputAction, eventTime: Long = android.os.SystemClock.uptimeMillis()) {
        val quietMs = prefs.getInt("swipeQuietMs", 180)
        if (!navigationGate.accept(action, eventTime, quietMs)) {
            Diagnostics.event("NAVIGATION_REPEAT_IGNORED", "action=$action time=$eventTime quietMs=$quietMs")
            return
        }
        Diagnostics.event("ACTION_TRIGGERED", "action=$action screen=${vm.state.screen}")
        if (action == InputAction.BACK) {
            learn = null
            if(vm.state.screen in listeningScreens){
                voice.cancel();listening.closeSetup()
                if(listening.state.recording){listening.stopRecording();return}
                if(vm.state.screen==Screen.LISTENING_HOME){listening.pause();vm.move(Screen.ENGLISH_MENU)}else{listening.cancelFeedback();vm.move(Screen.LISTENING_HOME)}
                return
            }
            if(vm.state.screen==Screen.ENGLISH_MENU){vm.move(Screen.SUBJECTS);return}
            if(vm.externalCapture&&vm.state.screen in cameraStates+Screen.CAPTURE_ERROR){closeCamera();vm.cancelExternalCapture();return}
            if(vm.state.screen in voiceScreens){voice.cancel();vm.cancelVoice();return}
            if(vm.state.screen==Screen.CONVERSATION_HISTORY){vm.showTurn(vm.activeTurnId);return}
            if(vm.state.screen==Screen.MIC_DIAGNOSTICS)voice.cancel()
            if (vm.state.screen in cameraStates) closeCamera()
            if (vm.state.screen in setOf(Screen.RESULT,Screen.MATH_RESULT)) vm.move(Screen.PHOTO_GALLERY) else vm.back()
            return
        }
        if(vm.state.screen in listeningReadScreens&&!listeningActions){
            when(action){InputAction.NEXT->scroll.smoothScrollBy(0,scroll.height*2/3);InputAction.PREVIOUS->scroll.smoothScrollBy(0,-scroll.height*2/3);InputAction.ACTIVATE->{listeningActions=true;selection.reset();highlight();footer.text="SWIPE: SELECT | TAP: OPEN | BACK: RETURN"};else->Unit};return
        }
        if(vm.state.screen==Screen.VOICE_CONFIRMATION&&!transcriptActions){
            when(action){
                InputAction.NEXT->scroll.smoothScrollBy(0,scroll.height*2/3)
                InputAction.PREVIOUS->scroll.smoothScrollBy(0,-scroll.height*2/3)
                InputAction.ACTIVATE->{transcriptActions=true;selection.reset();highlight();footer.text="SWIPE: SELECT | TAP: OPEN | BACK: CANCEL"}
                else->Unit
            };return
        }
        if (vm.state.screen == Screen.MATH_RESULT) { mathPanel?.input(action);return }
        if (vm.state.screen == Screen.CAMERA_READY && action == InputAction.ACTIVATE) { capture(); return }
        if (vm.state.screen in cameraStates) return
        if (vm.state.screen == Screen.RESULT) {
            if (resultActions) {
                if (action == InputAction.ACTIVATE) buttons.getOrNull(selection.index)?.second?.invoke()
                else { selection.move(if (action == InputAction.NEXT) 1 else -1); highlight() }
                return
            }
            when (action) {
                InputAction.NEXT -> scroll.smoothScrollBy(0, scroll.height * 2 / 3)
                InputAction.PREVIOUS -> scroll.smoothScrollBy(0, -scroll.height * 2 / 3)
                InputAction.ACTIVATE -> {
                    resultActions = true
                    selection.reset()
                    highlight()
                    footer.text = "SWIPE: SELECT | TAP: OPEN | BACK: PHOTOS"
                }
                else -> Unit
            }
            return
        }
        if (action == InputAction.ACTIVATE) buttons.getOrNull(selection.index)?.second?.invoke()
        else { selection.move(if (action == InputAction.NEXT) 1 else -1); highlight(); Diagnostics.event("MENU_SELECTION_CHANGED", "index=${selection.index}") }
    }
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        Diagnostics.event("INPUT_EVENT", "kind=key code=${event.keyCode} action=${event.action} downTime=${event.downTime} time=${event.eventTime} repeat=${event.repeatCount} source=${event.source} device=${event.deviceId}")
        if (event.action == KeyEvent.ACTION_UP && learn != null) {
            val target = learn!!; learn = null; router.bind(event.keyCode, target); router.reset()
            prefs.edit().putInt("key_${target.name}", event.keyCode).apply()
            vm.message("Mapped ${target.name} to ${event.keyCode}. Verify one action per physical gesture.")
            return true
        }
        if (event.action == KeyEvent.ACTION_DOWN || event.action == KeyEvent.ACTION_UP) {
            val action = router.key(event.keyCode, event.action == KeyEvent.ACTION_DOWN, event.repeatCount, event.isCanceled)
            action?.let { route(it, event.eventTime) }
            if (router.mappings.containsKey(event.keyCode) || learn != null) return true
        }
        return super.dispatchKeyEvent(event)
    }
    override fun onKeyDown(code: Int, event: KeyEvent): Boolean { Diagnostics.event("INPUT_KEY_DOWN", "code=$code time=${event.eventTime}"); return super.onKeyDown(code, event) }
    override fun onKeyUp(code: Int, event: KeyEvent): Boolean { Diagnostics.event("INPUT_KEY_UP", "code=$code time=${event.eventTime}"); return super.onKeyUp(code, event) }
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_MOVE) Diagnostics.event("INPUT_EVENT", "kind=touch action=${event.actionMasked} time=${event.eventTime} source=${event.source}")
        gestures.onTouchEvent(event)
        return true
    }
    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        val v = event.getAxisValue(MotionEvent.AXIS_VSCROLL); val h = event.getAxisValue(MotionEvent.AXIS_HSCROLL)
        Diagnostics.event("INPUT_EVENT", "kind=motion action=${event.action} time=${event.eventTime} source=${event.source} v=$v h=$h x=${event.x} y=${event.y}")
        // Scroll axes are logged only until measured on the glasses; key/gesture navigation remains available.
        return super.onGenericMotionEvent(event)
    }
    @Deprecated("Legacy Android back dispatch") override fun onBackPressed() { route(InputAction.BACK) }

    private fun openCameraScreen(id: String? = null,listeningTarget:Boolean=false) {
        if(listeningTarget&&(listening.state.recording||listening.state.session==null)){listening.status("STOP RECORDING FIRST");return}
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            pendingReplacement = id;pendingExternal=listeningTarget
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 40)
        } else vm.beginCamera(id,listeningTarget)
    }
    private fun startVoice(){
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),41);return}
        if(!vm.voiceListening())return
        voice.start(vm.voiceLanguage,vm.voiceForceAudio,{vm.voiceProcessing()},{vm.voiceTranscript(it)},{vm.transcribeClip(it)},{vm.voiceError(it)})
    }
    private fun listeningMeter():String {val l=listening.state;return "DURATION ${l.durationMs/60000}:${(l.durationMs/1000%60).toString().padStart(2,'0')}\nMIC SIGNAL ${l.peak} / 32768\n${l.session?.segments?.size ?: 0} SAVED WAV / ${listening.pending} PENDING\n${l.message}\nKeep this screen active. Leaving stops and preserves audio."}
    private fun startListeningRecording(){if(voice.active){listening.status("FINISH THE MICROPHONE TEST / VOICE INPUT FIRST");return};if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),42);return};listening.startRecording();if(listening.state.recording)vm.move(Screen.LISTENING_RECORDING)}
    private fun startListeningVoice(){if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),42);return};listening.voiceStart();voice.start("en-US",false,{listening.voiceProcessing()},{listening.transcript(it)},{listening.transcribeVoice(it)},{listening.voiceError(it)})}
    private var pendingExternal=false
    private var pendingReplacement: String? = null
    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, grants: IntArray) {
        super.onRequestPermissionsResult(code, permissions, grants)
        if(code==42){listening.status(if(grants.firstOrNull()==PackageManager.PERMISSION_GRANTED)"MICROPHONE PERMISSION GRANTED — TAP TO START" else "MICROPHONE PERMISSION DENIED");return}
        if(code==41){vm.message(if(grants.firstOrNull()==PackageManager.PERMISSION_GRANTED)"MICROPHONE PERMISSION GRANTED — TAP TO START" else "MICROPHONE PERMISSION DENIED — ENABLE IN SYSTEM APP PERMISSIONS");return}
        if (code == 40) { if (grants.firstOrNull() == PackageManager.PERMISSION_GRANTED) vm.beginCamera(pendingReplacement,pendingExternal) else vm.message("CAMERA PERMISSION REQUIRED — enable in system app permissions"); pendingReplacement = null }
    }
    private fun scheduleNoPreviewFallback() {
        scope.launch { delay(800); if (resumed && vm.state.screen == Screen.CAMERA_OPENING && camera == null && cameraJob?.isActive != true) startCamera(null) }
    }
    private fun startCamera(texture: SurfaceTexture?) {
        if (camera != null || !resumed || vm.state.screen != Screen.CAMERA_OPENING) return
        texture?.setDefaultBufferSize(640, 480)
        preview = texture?.let { Surface(it) }
        cameraJob = scope.launch {
            var controller = CameraController(this@MainActivity) { error -> runOnUiThread { closeCamera(); vm.cameraError(error) } }
            camera = controller
            try {
                Diagnostics.event("CAMERA_CAPABILITIES", controller.capabilities())
                val rotation = @Suppress("DEPRECATION") windowManager.defaultDisplay.rotation
                val degrees = when(rotation) { Surface.ROTATION_90 -> 90; Surface.ROTATION_180 -> 180; Surface.ROTATION_270 -> 270; else -> 0 }
                val ready = try { controller.open(preview, degrees) }
                catch (e: Exception) {
                    if (e is CancellationException && e !is TimeoutCancellationException) throw e
                    if (preview == null) throw e
                    Diagnostics.event("CAMERA_PREVIEW_FALLBACK", e.javaClass.simpleName)
                    controller.close(); preview?.release(); preview = null
                    controller = CameraController(this@MainActivity) { error -> runOnUiThread { closeCamera(); vm.cameraError(error) } }; camera = controller
                    controller.open(null, degrees)
                }
                vm.cameraReady(ready)
            } catch (e: TimeoutCancellationException) { camera?.close(); camera = null; vm.cameraError("CAMERA OPEN TIMEOUT — RETRY / BACK") }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { camera?.close(); camera = null; vm.cameraError("CAMERA ERROR — ${e.message?.take(120)}") }
        }
    }
    private fun capture() {
        val current = camera ?: return
        if (!vm.captureStarted()) return
        cameraJob = scope.launch {
            try { val jpeg = current.capture(); current.close(); camera = null; if(vm.externalCapture){if(listening.saveQuestion(jpeg))vm.externalCaptureSaved()else vm.cameraError("LISTENING QUESTION SAVE FAILED — TRANSCRIPT KEPT")}else vm.saveCapture(jpeg) }
            catch (e: TimeoutCancellationException) { current.close(); camera = null; vm.cameraError("CAPTURE TIMEOUT — RETRY / BACK") }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { current.close(); camera = null; vm.cameraError("CAPTURE FAILED — ${e.javaClass.simpleName}") }
        }
    }
    private fun closeCamera() {
        cameraJob?.cancel(); cameraJob = null
        camera?.close(); camera = null
        preview?.release(); preview = null
        previewTexture?.surfaceTextureListener = null; previewTexture = null
    }
    override fun onResume() {
        super.onResume(); resumed = true
        if(vm.state.screen in listeningScreens||vm.externalCapture)listening.activate()
        if (vm.state.screen == Screen.CAMERA_OPENING) {
            val texture = previewTexture
            if (texture?.isAvailable == true) startCamera(texture.surfaceTexture) else scheduleNoPreviewFallback()
        }
    }
    override fun onPause() {
        resumed = false; router.reset(); navigationGate.reset()
        voice.cancel();vm.interruptVoice();listening.pause()
        if(vm.state.screen==Screen.LISTENING_VOICE&&listening.state.voicePhase in setOf("LISTENING","PROCESSING"))listening.voiceError("VOICE INTERRUPTED — RETRY")
        if(vm.state.screen==Screen.MIC_DIAGNOSTICS)vm.message("MIC TEST STOPPED — RETRY WHEN ACTIVE")
        if (vm.state.screen == Screen.API_KEY_SETTINGS) vm.stopProvisioning()
        if (vm.state.screen in cameraStates) { closeCamera(); vm.cameraError("CAMERA PAUSED — retry when ready") }
        super.onPause()
    }
    override fun onDestroy() { voice.cancel(); mathPanel?.dispose(); closeCamera(); thumbnailJob?.cancel(); scope.cancel(); bitmap?.recycle(); bitmap = null; super.onDestroy() }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
