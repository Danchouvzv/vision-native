package com.visionnative.glasses

import com.google.gson.JsonParser
import com.google.gson.JsonObject
import com.google.gson.JsonArray
import com.visionnative.glasses.ai.*
import com.visionnative.glasses.network.ServiceFailure
import java.util.Base64
import java.util.UUID

object ResponsesChecks {
    fun run(): Int {
        var passed = 0
        fun test(name: String, body: () -> Unit) { body(); passed++; println("PASS $name") }
        fun expect(code: String, body: () -> Unit) { val error = runCatching(body).exceptionOrNull(); check(error is ServiceFailure && error.code == code) { "Expected $code, got ${error?.javaClass?.simpleName}" } }
        fun response(texts: List<String> = listOf("actual fixture text")): JsonObject = JsonObject().apply {
            addProperty("id", "resp_fixture"); addProperty("object", "response"); addProperty("status", "completed")
            add("output", JsonArray().apply { texts.forEach { text -> add(JsonObject().apply {
                addProperty("type", "message"); addProperty("role", "assistant")
                add("content", JsonArray().apply { add(JsonObject().apply { addProperty("type", "output_text"); addProperty("text", text) }) })
            }) } })
        }
        fun jpeg(i: Int) = byteArrayOf(-1, -40, i.toByte(), -1, -39) // Structural fixture only; actual app decodes JPEGs before requests.
        test("Responses images use documented content and data URLs for all 1 to 6 photos") {
            for (n in 1..6) {
                val json = StringBuilder(); ResponsesProtocol.writeImages(ResponsesProtocol.DEFAULT_MODEL, n, ::jpeg) { json.append(it) }
                val root = JsonParser.parseString(json.toString()).asJsonObject
                check(!root["store"].asBoolean && !root["stream"].asBoolean)
                val content = root["input"].asJsonArray[1].asJsonObject["content"].asJsonArray
                check(content.size() == n + 1 && content[0].asJsonObject["type"].asString == "input_text")
                repeat(n) { i -> val image = content[i + 1].asJsonObject; check(image["type"].asString == "input_image"); check(image["detail"].asString == "high"); check(Base64.getDecoder().decode(image["image_url"].asString.removePrefix("data:image/jpeg;base64,")).contentEquals(jpeg(i))) }
            }
        }
        test("request prepares images sequentially in session order") { val seen = mutableListOf<Int>(); ResponsesProtocol.writeImages(ResponsesProtocol.DEFAULT_MODEL, 6, { seen.add(it); jpeg(it) }) { }; check(seen == (0..5).toList()) }
        test("zero and excessive image counts rejected") { listOf(0, 7).forEach { check(runCatching { ResponsesProtocol.writeImages(ResponsesProtocol.DEFAULT_MODEL, it, ::jpeg) { } }.isFailure) } }
        test("invalid JPEG markers rejected before serialization") { check(runCatching { ResponsesProtocol.writeImages(ResponsesProtocol.DEFAULT_MODEL, 1, { byteArrayOf(1,2,3,4) }) { } }.isFailure) }
        test("model injection rejected") { check(!ResponsesProtocol.validModel("model\nAuthorization: data")); check(runCatching { ResponsesProtocol.testRequest("bad\"model") }.isFailure) }
        test("JSON quoting preserves Unicode control characters and quotes") { val text = "Текст\n\t\"\\\u0001"; check(JsonParser.parseString(ResponsesProtocol.quote(text)).asString == text) }
        test("authenticated connection test includes no images") { val json = ResponsesProtocol.testRequest(ResponsesProtocol.DEFAULT_MODEL); val root = JsonParser.parseString(json).asJsonObject; check(root["max_output_tokens"].asInt == ResponsesProtocol.TEST_OUTPUT_TOKENS); check("input_image" !in json && "image_url" !in json) }
        test("REST response output messages parsed without SDK convenience fields") { check(ResponsesProtocol.parse(response().toString(), 200).answer == "actual fixture text") }
        test("multiple output messages preserve order and paragraphs") { check(ResponsesProtocol.parse(response(listOf("first", "second")).toString(), 200).answer == "first\n\nsecond") }
        test("reasoning output is not shown as invented answer") { val root = response(); root["output"].asJsonArray.add(JsonObject().apply { addProperty("type", "reasoning") }); check(ResponsesProtocol.parse(root.toString(), 200).answer == "actual fixture text") }
        test("empty output rejected") { expect("EMPTY_OUTPUT") { ResponsesProtocol.parse(response(emptyList()).toString(), 200) } }
        test("incomplete output rejected rather than accepted as success") { val root = response(); root.addProperty("status", "incomplete"); expect("INCOMPLETE_OUTPUT") { ResponsesProtocol.parse(root.toString(), 200) } }
        test("non-completed response rejected") { val root = response(); root.addProperty("status", "failed"); expect("INVALID_RESPONSE") { ResponsesProtocol.parse(root.toString(), 200) } }
        test("malformed JSON and HTML response rejected safely") { expect("INVALID_RESPONSE") { ResponsesProtocol.parse("<html>not JSON</html>", 200) } }
        test("HTTP401 remains authentication failure even with invalid body") { expect("AUTHENTICATION") { ResponsesProtocol.parse("not JSON", 401) } }
        test("upstream error message is never exposed") { val error = runCatching { ResponsesProtocol.parse("{\"error\":{\"message\":\"sensitive-upstream-fragment\"}}", 401) }.exceptionOrNull(); check(error is ServiceFailure && error.code == "AUTHENTICATION" && "sensitive-upstream-fragment" !in error.message.orEmpty()) }
        test("HTTP403 separated from authentication") { check(ResponsesProtocol.httpFailure(403, null, null).code == "ACCESS_DENIED") }
        test("HTTP429 rate limit separated from quota") { check(ResponsesProtocol.httpFailure(429, null, null).code == "RATE_LIMIT"); check(ResponsesProtocol.httpFailure(429, "insufficient_quota", null).code == "QUOTA_BILLING") }
        test("billing errors classified independently of HTTP429") { check(ResponsesProtocol.httpFailure(400, "billing_hard_limit_reached", null).code == "QUOTA_BILLING") }
        test("model and malformed request errors separated") { check(ResponsesProtocol.httpFailure(404, null, null).code == "MODEL_UNAVAILABLE"); check(ResponsesProtocol.httpFailure(400, "model_not_found", null).code == "MODEL_UNAVAILABLE"); check(ResponsesProtocol.httpFailure(400, null, null).code == "INVALID_REQUEST") }
        test("server errors and redirects are not successful responses") { check(ResponsesProtocol.httpFailure(503, null, null).code == "UPSTREAM"); check(ResponsesProtocol.httpFailure(302, null, null).code == "REDIRECT") }
        test("SDK-only output_text cannot masquerade as a REST response") { val root = response(); root.remove("output"); root.addProperty("output_text", "unsupported shortcut"); expect("INVALID_RESPONSE") { ResponsesProtocol.parse(root.toString(), 200) } }
        test("response ID and object are required") { val root = response(); root.remove("id"); expect("INVALID_RESPONSE") { ResponsesProtocol.parse(root.toString(), 200) }; val second = response(); second.addProperty("object", "other"); expect("INVALID_RESPONSE") { ResponsesProtocol.parse(second.toString(), 200) } }
        test("oversized answer rejected") { expect("INVALID_RESPONSE") { ResponsesProtocol.parse(response(listOf("x".repeat(60_001))).toString(), 200) } }
        test("non-text content does not become a fabricated answer") { val root = response(); root["output"].asJsonArray[0].asJsonObject["content"].asJsonArray[0].asJsonObject.addProperty("text", 123); expect("EMPTY_OUTPUT") { ResponsesProtocol.parse(root.toString(), 200) } }
        test("real refusal content remains actual API text") { val root = response(); val obj = root["output"].asJsonArray[0].asJsonObject["content"].asJsonArray[0].asJsonObject; obj.addProperty("type", "refusal"); obj.addProperty("refusal", "fixture model refusal"); check(ResponsesProtocol.parse(root.toString(), 200).answer == "fixture model refusal") }
        test("credential format tested using a generated non-live token") { val generated = "sk-" + UUID.randomUUID().toString().replace("-", ""); check(CredentialRules.validSecret(generated)); check(!CredentialRules.validSecret(generated + "\n")); check(!CredentialRules.validSecret("short")) }
        test("only shell or root adbd peers may provision") { check(CredentialRules.permittedPeer(2000)); check(CredentialRules.permittedPeer(0)); check(!CredentialRules.permittedPeer(10001)); check(!CredentialRules.permittedPeer(1000)) }
        test("PIN and packet bounds reject malformed provisioning") { check(CredentialRules.validPin("123456")); check(!CredentialRules.validPin("12345\n")); check(!CredentialRules.validPin("12345")); check(!CredentialRules.validFrameSize(0)); check(!CredentialRules.validFrameSize(1025)); check(CredentialRules.validFrameSize(1024)) }
        test("analysis requires explicit confirmation before any preflight") { val m = com.visionnative.glasses.model.StateMachine(); check(!m.move(com.visionnative.glasses.model.Screen.NETWORK_CHECK)); check(m.move(com.visionnative.glasses.model.Screen.ANALYSIS_CONFIRMATION)); check(m.move(com.visionnative.glasses.model.Screen.NETWORK_CHECK)) }
        test("only approved full flagship models at least GPT5 are selectable") {
            check(ResponsesProtocol.selectableModels == listOf("gpt-6.2-astra", "gpt-6.2-sol", "gpt-5.4"))
            listOf("gpt-4.1", "gpt-4.1-mini", "gpt-5-mini", "gpt-5-nano", "gpt-6-luna", "unknown-model").forEach { check(!ResponsesProtocol.validModel(it)) }
        }
        test("old weaker stored model migrates while current selection remains valid") {
            listOf(null, "gpt-4.1-mini", "gpt-4.1", "gpt-5-mini", "unknown-model").forEach { check(ResponsesProtocol.resolveModel(it) == ResponsesProtocol.DEFAULT_MODEL) }
            check(ResponsesProtocol.resolveModel("gpt-5.4") == "gpt-5.4")
            check(ResponsesProtocol.resolveModel("gpt-6.2-sol") == "gpt-6.2-sol")
        }
        test("all selectable image models request high reasoning with concise visible output") {
            ResponsesProtocol.selectableModels.forEach { model ->
                val json = StringBuilder(); ResponsesProtocol.writeImages(model, 1, ::jpeg) { json.append(it) }
                val root = JsonParser.parseString(json.toString()).asJsonObject
                check(root["model"].asString == model)
                check(root["reasoning"].asJsonObject["effort"].asString == "high")
                check(root["text"].asJsonObject["verbosity"].asString == "low")
                check(root["max_output_tokens"].asInt >= 16384)
                check(!root.has("temperature") && !root.has("top_p"))
            }
        }
        test("reusable developer instructions precede the photograph task") {
            val json = StringBuilder(); ResponsesProtocol.writeImages(ResponsesProtocol.DEFAULT_MODEL, 1, ::jpeg) { json.append(it) }
            val root = JsonParser.parseString(json.toString()).asJsonObject
            val input = root["input"].asJsonArray
            check(input[0].asJsonObject["role"].asString == "developer")
            check(input[1].asJsonObject["role"].asString == "user")
            check(input[0].asJsonObject["content"].asJsonArray[0].asJsonObject["type"].asString == "input_text")
            check(!root.has("instructions"))
        }
        test("reasoning models have a separate nonzero test reasoning budget") {
            ResponsesProtocol.selectableModels.forEach { model ->
                val root = JsonParser.parseString(ResponsesProtocol.testRequest(model)).asJsonObject
                check(root["reasoning"].asJsonObject["effort"].asString == "low")
                check(root["max_output_tokens"].asInt >= 2048)
                check(root["input"].asJsonArray.size() == 1)
            }
        }
        test("a legacy model cannot be submitted even by a stale caller") {
            check(runCatching { ResponsesProtocol.writeImages("gpt-4.1-mini", 1, ::jpeg) { } }.isFailure)
            check(runCatching { ResponsesProtocol.testRequest("gpt-4.1") }.isFailure)
        }
        println("$passed direct OpenAI protocol/security checks passed (fixtures, not live API)")
        return passed
    }
    @JvmStatic fun main(args: Array<String>) { run() }
}
