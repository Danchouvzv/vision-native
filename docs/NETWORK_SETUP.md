# Native network — no external backend

The personal build sends directly from the glasses to api.openai.com. Do not configure localhost, Railway, Cloudflare, a tunnel, backendUrl, .env or a running Mac for daily use.

User-provided physical evidence: RG-glasses, Android API 32, Wi-Fi, INTERNET=true, VALIDATED=true, DNS=true, TLS=true, HTTP401 without credentials, 872ms. This satisfies the prerequisite that the native APK can reach OpenAI. It does not prove authentication, billing, model access or actual photo analysis.

Settings has two distinct tests:

* Network Test — No Key: unauthenticated GET /v1/models, no photos/credential, DNS/TLS/HTTP evidence. HTTP401 is expected and only proves connectivity when DNS/TLS passed.
* AI Connection Test — With Key: explicit Run sends a small text-only POST /v1/responses with the stored key and chosen model. It uses API quota and displays actual returned text or the categorized error. It sends no photos and does not replace the session's existing answer.

After key setup, capture a real scene, choose Analyze All, then Confirm / Send to OpenAI. Only this path uploads photos. Client authentication, 403 access, 429 rate limits, quota/billing, model, DNS, TLS, timeout and invalid-output errors are distinct and preserve photos. Retry requires manual confirmation.

Use the iPhone/Wi-Fi route that passed the real native test. Ordinary Hi Rokid Bluetooth pairing alone is not evidence of an IP route. Network type does not identify the phone/SSID. Re-run the native probe if the connection changes. No iOS companion or undocumented relay is implemented.

Credentials are provisioned once via the short USB setup window described in README; that optional development connection is not an AI backend and is closed after provisioning. HTTPS requests go directly to the fixed official API host. TLS bypasses, cleartext and redirects are not enabled.
