# Device compatibility

Target serial supplied by user: `1906092626100848`.

## Measured physical result supplied by the user

* Model: RG-glasses.
* Android API: 32.
* Native network transport: WIFI.
* Internet capability and validated network: true.
* DNS resolution and TLS: true.
* Actual unauthenticated GET https://api.openai.com/v1/models: HTTP401, 872ms.
* Credentials sent: false. Connectivity proven: true.

This satisfies the explicitly requested pre-migration network gate. It does not identify a Bluetooth PAN, SSID or phone network implementation, and does not establish API-key/model/billing success. The companion remains the user's iPhone; no Android-phone dependency or iOS companion was introduced.

The agent's sandbox still blocks ADB USB/socket access. No repeated prohibited device probes were attempted; the above is clearly user-reported real-device evidence. Previous menu/camera use was reported generally by the user, but the complete formal capture/regression checklist was not supplied.

## Implementation compatibility

App minSdk26/target34 runs within the reported API32 floor. Camera2, normal CAMERA permission, native Views, ConnectivityManager, Android Keystore AES-GCM and device-local USB setup IPC are standard Android APIs. No manufacturer SDK signature is invented or used. Actual Keystore provider/IPC peer behavior and capture regression need new-build qualification.

Unmeasured: exact OS release, ABI, optical viewport/density/clipping, camera IDs/JPEG sizes/hardware level, full physical key trace, installation restriction policy and preview/EXIF/autofocus behavior. The app logs camera characteristics and viewport on actual use. Settings retains input calibration, SWIPE FILTER and optical inset.

Official references reviewed: [Rokid portal](https://developerdoc.rokid.com/sdk?lang=en), [Glass3 demo](https://github.com/RokidSupport/glass3_sdk_demo), [glasses SDK demo](https://github.com/RokidSupport/glass3_sdk_demo/blob/main/glassdemo/README.en.md), [Enterprise docs](https://x-docs.rokid.com/). Their Glass3/Enterprise targeting was not assumed compatible with this device. Standard Android implementations remain the selected route.
