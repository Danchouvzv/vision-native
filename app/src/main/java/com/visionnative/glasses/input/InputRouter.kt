package com.visionnative.glasses.input

enum class InputAction { NEXT, PREVIOUS, ACTIVATE, BACK }

/** A key produces one action on release; repeats and unrelated releases have no effect. */
class InputRouter {
    private val pressed = mutableSetOf<Int>()
    val mappings = mutableMapOf(20 to InputAction.NEXT, 22 to InputAction.NEXT,
        19 to InputAction.PREVIOUS, 21 to InputAction.PREVIOUS,
        23 to InputAction.ACTIVATE, 66 to InputAction.ACTIVATE, 4 to InputAction.BACK)
    fun key(code: Int, down: Boolean, repeat: Int = 0, canceled: Boolean = false): InputAction? {
        if (down) { if (repeat == 0) pressed.add(code); return null }
        val wasPressed = pressed.remove(code)
        return if (wasPressed && !canceled) mappings[code] else null
    }
    fun reset() = pressed.clear()
    fun bind(code: Int, action: InputAction) { mappings.entries.removeAll { it.value == action }; mappings[code] = action }
}

/** Fold a firmware navigation burst into one step, across key and touch delivery paths.
 * The quiet interval is configurable on-device; taps/back are never throttled.
 * Each suppressed navigation event extends the burst instead of periodically advancing.
 */
class NavigationGate {
    private var lastDirection: InputAction? = null
    private var lastEventTime = Long.MIN_VALUE
    fun accept(action: InputAction, eventTime: Long, quietIntervalMs: Int = 180): Boolean {
        require(quietIntervalMs in 0..1000)
        if (action != InputAction.NEXT && action != InputAction.PREVIOUS) return true
        val duplicate = quietIntervalMs > 0 && action == lastDirection &&
            eventTime >= lastEventTime && eventTime - lastEventTime < quietIntervalMs
        lastDirection = action
        lastEventTime = eventTime
        return !duplicate
    }
    fun reset() { lastDirection = null; lastEventTime = Long.MIN_VALUE }
}

class Selection(private var count: Int = 0) {
    var index = 0
        private set
    fun resize(size: Int) { count = size.coerceAtLeast(0); index = index.coerceIn(0, (count - 1).coerceAtLeast(0)) }
    fun move(delta: Int): Int { if (count > 0) index = ((index + delta) % count + count) % count; return index }
    fun reset() { index = 0 }
}
