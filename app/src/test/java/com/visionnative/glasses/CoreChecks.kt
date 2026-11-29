package com.visionnative.glasses

import com.visionnative.glasses.model.*
import com.visionnative.glasses.input.*

/** Also executable without JUnit using scripts/test-core.sh and a local Java runtime. */
object CoreChecks {
    fun run(): Int {
        var passed = 0
        fun test(name: String, body: () -> Unit) { body(); passed++; println("PASS $name") }
        test("capture cannot jump directly to analyzing") { check(!StateMachine(Screen.CAPTURING).move(Screen.ANALYZING)) }
        test("camera explicit ready/capture/success path") { val m = StateMachine(); listOf(Screen.CAMERA_OPENING, Screen.CAMERA_READY, Screen.CAPTURING, Screen.CAPTURE_SUCCESS, Screen.HOME).forEach { check(m.move(it)) } }
        test("analysis requires preflight") { val m = StateMachine(); check(!m.move(Screen.ANALYZING)); check(m.move(Screen.ANALYSIS_CONFIRMATION)); check(m.move(Screen.NETWORK_CHECK)); check(m.move(Screen.ANALYZING)); check(m.move(Screen.RESULT)) }
        test("capture and analysis errors recover") { check(StateMachine(Screen.CAPTURING).move(Screen.CAPTURE_ERROR)); check(StateMachine(Screen.CAPTURE_ERROR).move(Screen.CAMERA_OPENING)); check(StateMachine(Screen.ANALYZING).move(Screen.ANALYSIS_ERROR)); check(StateMachine(Screen.ANALYSIS_ERROR).move(Screen.ANALYSIS_CONFIRMATION)) }
        test("all in-flight states can cancel home") { listOf(Screen.CAMERA_OPENING, Screen.CAMERA_READY, Screen.CAPTURING, Screen.NETWORK_CHECK, Screen.ANALYZING).forEach { check(StateMachine(it).move(Screen.HOME)) } }
        test("one key press emits once on up") { val r = InputRouter(); check(r.key(66, true) == null); check(r.key(66, false) == InputAction.ACTIVATE); check(r.key(66, false) == null) }
        test("long press repeat suppressed") { val r = InputRouter(); r.key(20, true); repeat(10) { check(r.key(20, true, it + 1) == null) }; check(r.key(20, false) == InputAction.NEXT) }
        test("successive legitimate taps preserved") { val r = InputRouter(); repeat(5) { r.key(66, true); check(r.key(66, false) == InputAction.ACTIVATE) } }
        test("canceled and orphan releases ignored") { val r = InputRouter(); check(r.key(66, false) == null); r.key(66, true); check(r.key(66, false, canceled = true) == null) }
        test("unknown vendor codes require mapping") { val r = InputRouter(); r.key(999, true); check(r.key(999, false) == null); r.bind(999, InputAction.NEXT); r.key(999, true); check(r.key(999, false) == InputAction.NEXT) }
        test("selection wraps and clamps") { val s = Selection(); s.resize(6); check(s.move(-1) == 5); check(s.move(1) == 0); s.move(4); s.resize(2); check(s.index == 1); s.resize(0); check(s.move(1) == 0) }
        val old = Photo("a", "a.jpg", "a.thumb.jpg", 640, 480, 100)
        val new = old.copy(id = "b", file = "b.jpg")
        test("retake replaces intended item without duplication") { val list = SessionRules.replaceOrAppend(listOf(old), new, "a", 6); check(list == listOf(new)) }
        test("missing retake target rejected") { check(runCatching { SessionRules.replaceOrAppend(listOf(old), new, "missing", 6) }.isFailure) }
        test("limit enforced on append but not replacement") { check(runCatching { SessionRules.replaceOrAppend(listOf(old), new, null, 1) }.isFailure); check(SessionRules.replaceOrAppend(listOf(old), new, "a", 1).size == 1) }
        test("key/touch navigation duplicates form one step") { val gate = NavigationGate(); check(gate.accept(InputAction.NEXT, 1000)); check(!gate.accept(InputAction.NEXT, 1010)); check(!gate.accept(InputAction.NEXT, 1040)) }
        test("long repeat burst never periodically advances") { val gate = NavigationGate(); check(gate.accept(InputAction.NEXT, 1000)); repeat(20) { check(!gate.accept(InputAction.NEXT, 1080L + it * 80)) } }
        test("opposite navigation direction responds immediately") { val gate = NavigationGate(); check(gate.accept(InputAction.NEXT, 1000)); check(gate.accept(InputAction.PREVIOUS, 1010)); check(gate.accept(InputAction.NEXT, 1020)) }
        test("navigation filter preserves rapid taps and back") { val gate = NavigationGate(); gate.accept(InputAction.NEXT, 1000); repeat(5) { check(gate.accept(InputAction.ACTIVATE, 1001L + it)); check(gate.accept(InputAction.BACK, 1001L + it)) } }
        test("a distinct swipe after the quiet interval advances once") { val gate = NavigationGate(); check(gate.accept(InputAction.NEXT, 1000)); check(!gate.accept(InputAction.NEXT, 1020)); check(gate.accept(InputAction.NEXT, 1200)); check(!gate.accept(InputAction.NEXT, 1210)) }
        test("filter can be disabled or calibrated for fast swipes") { val gate = NavigationGate(); check(gate.accept(InputAction.NEXT, 1000, 0)); check(gate.accept(InputAction.NEXT, 1010, 0)); check(gate.accept(InputAction.NEXT, 1150, 100)) }
        test("pause reset preserves first navigation after resume") { val gate = NavigationGate(); gate.accept(InputAction.NEXT, 1000); gate.reset(); check(gate.accept(InputAction.NEXT, 1010)) }
        test("reported skipped adjacent menu item regression") { val gate = NavigationGate(); val menu = Selection(6); listOf(1000L, 1015L).forEach { if (gate.accept(InputAction.NEXT, it)) menu.move(1) }; check(menu.index == 1); check(gate.accept(InputAction.NEXT, 1300)); check(menu.move(1) == 2) }
        test("unauthenticated 401 proves DNS TLS HTTPS only") { val r = OpenAiProbeReport(ProbeOutcome.HTTP_RESPONSE, "WIFI", true, true, true, true, 401); check(r.connectivityProven); check("401 EXPECTED: NO KEY SENT" in r.display()); check("not AI analysis" in r.display()) }
        test("probe cannot pass without DNS evidence") { check(!OpenAiProbeReport(ProbeOutcome.HTTP_RESPONSE, "WIFI", true, true, false, true, 401).connectivityProven) }
        test("probe cannot pass without TLS evidence") { check(!OpenAiProbeReport(ProbeOutcome.HTTP_RESPONSE, "WIFI", true, true, true, false, 401).connectivityProven) }
        test("denied HTTP access is not an operational API") { check(OpenAiProbeReport.httpOutcome(403) == ProbeOutcome.ACCESS_DENIED); check(!OpenAiProbeReport(ProbeOutcome.ACCESS_DENIED, "WIFI", true, true, true, true, 403).connectivityProven) }
        test("HTTP rate limit stays distinct") { check(OpenAiProbeReport.httpOutcome(429) == ProbeOutcome.RATE_LIMITED); check(!OpenAiProbeReport(ProbeOutcome.RATE_LIMITED, "WIFI", true, true, true, true, 429).connectivityProven) }
        test("redirects are not accepted as API connectivity proof") { check(OpenAiProbeReport.httpOutcome(302) == ProbeOutcome.REDIRECT); check(!OpenAiProbeReport(ProbeOutcome.REDIRECT, "WIFI", true, true, true, true, 302).connectivityProven) }
        test("HTTP response needs no fabricated credential or photo") { val r = OpenAiProbeReport(ProbeOutcome.HTTP_RESPONSE, "WIFI", true, false, true, true, 200); check(r.connectivityProven); check("NO PHOTOS OR CREDENTIALS SENT" in r.display()) }
        test("DNS TLS timeout and no route remain distinct results") { val results = listOf(ProbeOutcome.DNS_FAILURE, ProbeOutcome.TLS_FAILURE, ProbeOutcome.TIMEOUT, ProbeOutcome.NO_NETWORK).map { OpenAiProbeReport(it, "NONE", false, false, false, false) }; check(results.all { !it.connectivityProven }); check(results.map { it.display() }.distinct().size == 4) }
        test("probe is an explicitly opened diagnostic screen") { val m = StateMachine(); check(!m.move(Screen.OPENAI_DIAGNOSTICS)); check(m.move(Screen.SETTINGS)); check(m.move(Screen.OPENAI_DIAGNOSTICS)); check(m.move(Screen.HOME)) }
        test("connection test cannot transition to capture or analysis") { val m = StateMachine(Screen.OPENAI_DIAGNOSTICS); check(!m.move(Screen.ANALYZING)); check(!m.move(Screen.CAPTURING)) }
        println("$passed core checks passed")
        return passed
    }
    @JvmStatic fun main(args: Array<String>) { run() }
}
