#!/usr/bin/env python3
"""Artifact verification only. No microphone, speech service, API or device claims."""
from pathlib import Path
import hashlib,json,os,re,subprocess,zipfile
root=Path(__file__).resolve().parents[1]
apk=root/'dist/vision-native-debug.apk'
sdk=Path(os.environ.get('ANDROID_HOME',str(Path.home()/'Library/Android/sdk')))
tool=sdk/'build-tools/34.0.0/aapt'
badging=subprocess.check_output([str(tool),'dump','badging',str(apk)],text=True)
config=(root/'app/build.gradle.kts').read_text()
version_code=re.search(r'versionCode\s*=\s*(\d+)',config).group(1)
version_name=re.search(r'versionName\s*=\s*"([0-9.]+)"',config).group(1)
assert f"name='com.visionnative.glasses' versionCode='{version_code}' versionName='{version_name}'" in badging
assert "sdkVersion:'26'" in badging and "targetSdkVersion:'34'" in badging
permissions=set(re.findall(r"uses-permission: name='([^']+)'",badging))
assert permissions=={'android.permission.CAMERA','android.permission.INTERNET','android.permission.ACCESS_NETWORK_STATE','android.permission.RECORD_AUDIO'}
xml=subprocess.check_output([str(tool),'dump','xmltree',str(apk),'AndroidManifest.xml'],text=True)
assert 'E: queries' in xml and 'android.speech.RecognitionService' in xml
assert 'E: service' not in xml,'Background recording service not expected'
(root/'evidence/voice-packaged-manifest.txt').write_text(xml)
java_home=subprocess.check_output(['/usr/libexec/java_home','-v','17'],text=True).strip()
signature=subprocess.check_output([str(sdk/'build-tools/34.0.0/apksigner'),'verify','--verbose','--print-certs',str(apk)],env={**os.environ,'JAVA_HOME':java_home},text=True)
assert '6547dfa3f6b89a381cb94ee8bbc2690ab316da2d618a6dbc393248bcfa0a1dfc' in signature
with zipfile.ZipFile(apk) as z:
    assert z.testzip() is None
    assert not any(n.endswith('.wav') for n in z.namelist())
    for name in z.namelist():
        if name.endswith('/'):continue
        assert not re.search(rb'sk-(?:proj-)?[A-Za-z0-9_-]{30,}',z.read(name)),'Embedded credential-shaped value in '+name
    dex=b''.join(z.read(n) for n in z.namelist() if re.fullmatch(r'classes\d*\.dex',n))
    for text in [b'VoiceCapture',b'WaveRecorder',b'FollowUpProtocol',b'ConversationStore',b'gpt-transcribe',b'voice-tmp',b'ASK BY VOICE',b'Landroid/media/AudioRecord;',b'Landroid/speech/SpeechRecognizer;']:
        assert text in dex,text.decode()
    for asset in (root/'app/src/main/assets/math').rglob('*'):
        if asset.is_file():assert z.read('assets/math/'+str(asset.relative_to(root/'app/src/main/assets/math')))==asset.read_bytes()
original=json.loads((root/'evidence/voice-preserved-before.json').read_text())
# Exclude intentional 0.5.1 renderer fix; do not replace the historical baseline.
# GeometryDiagramView intentionally changes in 0.5.3: 3D-aware labels/layout; Camera2, photos, touchpad, credentials stay pinned.
preserved={name:digest for name,digest in original.items() if name not in {'math/MathFormulaView.kt','geometry/GeometryDiagramView.kt'}}
for name,digest in preserved.items():
    assert hashlib.sha256((root/'app/src/main/java/com/visionnative/glasses'/name).read_bytes()).hexdigest()==digest,name
(root/'evidence/geometry-voice-preserved.json').write_text(json.dumps(preserved,indent=2)+'\n')
print(f'PASS real APK CRC / package / {version_name} versionCode{version_code} / minSDK26 targetSDK34')
print('PASS original signing certificate; signature schemes verified by apksigner')
print('PASS RECORD_AUDIO declaration, speech-service visibility query, no background service')
print('PASS native voice/context classes and documented transcription model packaged')
print('PASS offline math assets match current source; no embedded audio or credential-shaped token')
print('PASS exact source hashes: CameraController, PhotoStore, InputRouter/NavigationGate, CredentialVault (MathFormulaView 0.5.1 and GeometryDiagramView 0.5.3 intentionally updated)')
print('APK bytes:',apk.stat().st_size)
print('SHA256:',hashlib.sha256(apk.read_bytes()).hexdigest())
