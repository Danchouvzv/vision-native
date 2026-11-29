# Personal direct OpenAI milestone

The required native-network gate is complete: the user confirmed a real RG-glasses/API32/WIFI request to api.openai.com with DNS/TLS successful, HTTP401 without credentials, 872ms. See DEVICE_COMPATIBILITY.md and the explicitly user-reported evidence JSON.

Version 0.2.1 (5) implements the direct personal architecture. The Android BackendClient, backend URL build configuration, pairing and backend health workflow were removed. All analysis is a manual-confirmed HTTPS POST to the official Responses endpoint; 1–6 saved JPEGs are sent as documented input_image Base64 data URLs alongside input_text. The selected model is configurable, default gpt-6.2-astra. The actual REST output is parsed, not an SDK-only convenience field. Errors preserve photos.

One-time fresh-key provisioning uses the temporary device-local USB window and hidden-input Mac helper; ciphertext lives in app noBackup storage with an Android Keystore AES-GCM key. Add/replace/delete, protected settings screen and a separate authenticated text-only connection test are implemented. No previously disclosed key is included in source or artifacts. No running Mac/custom backend is needed for daily use.

Executed: 68 Kotlin and 8 mocked USB helper cases, production/instrumentation compilation, actual SDK APK build and signature validation. Physical provisioning, authenticated Responses and Capture → Analyze → Answer remain pending the user's requested acceptance test. No live AI success is inferred from the earlier 401 connectivity result.

Run the installation and key instructions in README.md. The old AI_SETUP_RU.md server/tunnel guide and backend helpers are historical only and superseded for this release.
