package com.visionnative.glasses
import org.junit.Test
class CoreTest { @Test fun domainAndInputChecks() { check(CoreChecks.run() == 32) }; @Test fun directProtocolChecks() { ResponsesChecks.run() }; @Test fun mathematicsChecks() { MathChecks.main(emptyArray()) }; @Test fun voiceChecks() { VoiceChecks.main(emptyArray()) }; @Test fun listeningChecks() { ListeningChecks.main(emptyArray()) } }
