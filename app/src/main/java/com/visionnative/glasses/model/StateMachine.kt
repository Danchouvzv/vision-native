package com.visionnative.glasses.model

import com.visionnative.glasses.math.MathDocument

enum class Screen {
    HOME, CAMERA_OPENING, CAMERA_READY, CAPTURING, CAPTURE_SUCCESS, CAPTURE_ERROR,
    PHOTO_GALLERY, PHOTO_DETAIL, NETWORK_CHECK, ANALYZING, RESULT, ANALYSIS_ERROR,
    RESTART_CONFIRMATION, SETTINGS, INPUT_DIAGNOSTICS, OPENAI_DIAGNOSTICS,
    API_KEY_SETTINGS, KEY_DELETE_CONFIRMATION, AI_MODEL_SETTINGS, AI_CONNECTION_TEST, ANALYSIS_CONFIRMATION, SUBJECTS, MATH_RESULT, VOICE_READY, VOICE_LISTENING, VOICE_PROCESSING, VOICE_CONFIRMATION, VOICE_THINKING, VOICE_ERROR, CONVERSATION_HISTORY, CONVERSATION_DELETE_CONFIRMATION, MIC_DIAGNOSTICS, ENGLISH_MENU, LISTENING_HOME, LISTENING_RECORDING, LISTENING_STATUS, LISTENING_TRANSCRIPT, LISTENING_REVIEW, LISTENING_FEEDBACK_CONFIRM, LISTENING_FEEDBACK, LISTENING_SESSIONS, LISTENING_DELETE, LISTENING_VOICE, LISTENING_SETTINGS, LISTENING_MORE
}

/** Pure transition gate. Side effects are owned by the ViewModel/Activity, never this class. */
class StateMachine(initial: Screen = Screen.HOME) {
    var screen: Screen = initial
        private set
    fun move(next: Screen): Boolean {
        if (next == screen) return true
        if (next !in (edges[screen] ?: emptySet())) return false
        screen = next
        return true
    }
    companion object {
        val edges: Map<Screen, Set<Screen>> = Screen.values().associateWith { s ->
            when (s) {
                Screen.CAMERA_OPENING -> setOf(Screen.CAMERA_READY, Screen.CAPTURE_ERROR, Screen.HOME,Screen.LISTENING_HOME)
                Screen.CAMERA_READY -> setOf(Screen.CAPTURING, Screen.CAPTURE_ERROR, Screen.HOME,Screen.LISTENING_HOME)
                Screen.CAPTURING -> setOf(Screen.CAPTURE_SUCCESS, Screen.CAPTURE_ERROR, Screen.HOME,Screen.LISTENING_HOME)
                Screen.CAPTURE_SUCCESS -> setOf(Screen.HOME,Screen.LISTENING_HOME)
                Screen.CAPTURE_ERROR -> setOf(Screen.HOME, Screen.CAMERA_OPENING,Screen.LISTENING_HOME)
                Screen.NETWORK_CHECK -> setOf(Screen.ANALYZING, Screen.ANALYSIS_ERROR, Screen.HOME)
                Screen.ANALYZING -> setOf(Screen.RESULT, Screen.MATH_RESULT, Screen.ANALYSIS_ERROR, Screen.HOME)
                Screen.ANALYSIS_ERROR -> setOf(Screen.ANALYSIS_CONFIRMATION, Screen.HOME, Screen.PHOTO_GALLERY, Screen.RESULT, Screen.MATH_RESULT)
                Screen.HOME -> setOf(Screen.PHOTO_GALLERY, Screen.SETTINGS, Screen.SUBJECTS, Screen.RESTART_CONFIRMATION, Screen.CAMERA_OPENING, Screen.ANALYSIS_CONFIRMATION)
                Screen.PHOTO_GALLERY -> setOf(Screen.HOME, Screen.PHOTO_DETAIL, Screen.CAMERA_OPENING, Screen.ANALYSIS_CONFIRMATION)
                Screen.PHOTO_DETAIL -> setOf(Screen.HOME, Screen.PHOTO_GALLERY, Screen.CAMERA_OPENING, Screen.ANALYSIS_CONFIRMATION)
                Screen.SETTINGS -> setOf(Screen.HOME, Screen.INPUT_DIAGNOSTICS, Screen.RESULT, Screen.MATH_RESULT, Screen.SUBJECTS, Screen.MIC_DIAGNOSTICS, Screen.CONVERSATION_HISTORY, Screen.OPENAI_DIAGNOSTICS, Screen.API_KEY_SETTINGS, Screen.AI_MODEL_SETTINGS, Screen.AI_CONNECTION_TEST)
                Screen.SUBJECTS -> setOf(Screen.HOME,Screen.SETTINGS,Screen.ENGLISH_MENU)
                Screen.ENGLISH_MENU -> setOf(Screen.SUBJECTS,Screen.HOME,Screen.LISTENING_HOME)
                Screen.INPUT_DIAGNOSTICS, Screen.OPENAI_DIAGNOSTICS, Screen.AI_MODEL_SETTINGS, Screen.AI_CONNECTION_TEST -> setOf(Screen.HOME, Screen.SETTINGS)
                Screen.API_KEY_SETTINGS -> setOf(Screen.HOME, Screen.SETTINGS, Screen.KEY_DELETE_CONFIRMATION)
                Screen.KEY_DELETE_CONFIRMATION -> setOf(Screen.HOME, Screen.API_KEY_SETTINGS)
                Screen.ANALYSIS_CONFIRMATION -> setOf(Screen.HOME, Screen.NETWORK_CHECK)
                Screen.RESULT, Screen.MATH_RESULT -> setOf(Screen.HOME, Screen.PHOTO_GALLERY, Screen.MATH_RESULT, Screen.RESULT, Screen.CAMERA_OPENING, Screen.ANALYSIS_CONFIRMATION, Screen.RESTART_CONFIRMATION, Screen.VOICE_READY, Screen.CONVERSATION_HISTORY)
                Screen.VOICE_READY -> setOf(Screen.VOICE_LISTENING,Screen.VOICE_ERROR,Screen.RESULT,Screen.MATH_RESULT,Screen.HOME)
                Screen.VOICE_LISTENING -> setOf(Screen.VOICE_PROCESSING,Screen.VOICE_CONFIRMATION,Screen.VOICE_ERROR,Screen.RESULT,Screen.MATH_RESULT,Screen.HOME)
                Screen.VOICE_PROCESSING -> setOf(Screen.VOICE_CONFIRMATION,Screen.VOICE_ERROR,Screen.RESULT,Screen.MATH_RESULT,Screen.HOME)
                Screen.VOICE_CONFIRMATION -> setOf(Screen.VOICE_THINKING,Screen.VOICE_READY,Screen.VOICE_ERROR,Screen.RESULT,Screen.MATH_RESULT,Screen.HOME)
                Screen.VOICE_THINKING -> setOf(Screen.RESULT,Screen.MATH_RESULT,Screen.VOICE_ERROR,Screen.HOME)
                Screen.VOICE_ERROR -> setOf(Screen.VOICE_READY,Screen.VOICE_CONFIRMATION,Screen.RESULT,Screen.MATH_RESULT,Screen.HOME)
                Screen.CONVERSATION_HISTORY -> setOf(Screen.RESULT,Screen.MATH_RESULT,Screen.CONVERSATION_DELETE_CONFIRMATION,Screen.HOME,Screen.SETTINGS)
                Screen.CONVERSATION_DELETE_CONFIRMATION -> setOf(Screen.RESULT,Screen.MATH_RESULT,Screen.CONVERSATION_HISTORY,Screen.HOME)
                Screen.MIC_DIAGNOSTICS -> setOf(Screen.SETTINGS,Screen.HOME)
                Screen.LISTENING_HOME,Screen.LISTENING_RECORDING,Screen.LISTENING_STATUS,Screen.LISTENING_TRANSCRIPT,Screen.LISTENING_REVIEW,Screen.LISTENING_FEEDBACK_CONFIRM,Screen.LISTENING_FEEDBACK,Screen.LISTENING_SESSIONS,Screen.LISTENING_DELETE,Screen.LISTENING_VOICE,Screen.LISTENING_SETTINGS,Screen.LISTENING_MORE -> setOf(Screen.ENGLISH_MENU,Screen.CAMERA_OPENING,Screen.LISTENING_HOME,Screen.LISTENING_RECORDING,Screen.LISTENING_STATUS,Screen.LISTENING_TRANSCRIPT,Screen.LISTENING_REVIEW,Screen.LISTENING_FEEDBACK_CONFIRM,Screen.LISTENING_FEEDBACK,Screen.LISTENING_SESSIONS,Screen.LISTENING_DELETE,Screen.LISTENING_VOICE,Screen.LISTENING_SETTINGS,Screen.LISTENING_MORE)
                Screen.RESTART_CONFIRMATION -> setOf(Screen.HOME)
            }
        }
    }
}

data class Photo(val id: String, val file: String, val thumbnail: String, val width: Int, val height: Int, val bytes: Long)
data class UiState(
    val screen: Screen = Screen.HOME,
    val photos: List<Photo> = emptyList(),
    val selectedPhoto: Int = 0,
    val message: String = "Loading saved session…",
    val result: String = "",
    val loaded: Boolean = false,
    val mathematics: MathDocument? = null
)

object SessionRules {
    fun replaceOrAppend(photos: List<Photo>, photo: Photo, replacementId: String?, limit: Int): List<Photo> {
        val index = replacementId?.let { id -> photos.indexOfFirst { it.id == id }.also { require(it >= 0) { "Original photo no longer exists" } } }
        return if (index != null) photos.toMutableList().also { it[index] = photo }.toList()
        else { require(photos.size < limit) { "Photo limit reached" }; photos + photo }
    }
}
