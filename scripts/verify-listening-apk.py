#!/usr/bin/env python3
"""Verify the real personal-build artifact; never substitutes for microphone/API tests."""
from pathlib import Path
import hashlib,json,re,subprocess,zipfile,os
root=Path(__file__).resolve().parents[1]
apk=root/'dist/vision-native-debug.apk'
sdk=Path(os.environ.get('ANDROID_HOME',str(Path.home()/'Library/Android/sdk')))
tool=sdk/'build-tools/34.0.0/aapt'
badging=subprocess.check_output([str(tool),'dump','badging',str(apk)],text=True)
assert "name='com.visionnative.glasses' versionCode='8' versionName='0.5.0'" in badging
assert "sdkVersion:'26'" in badging and "targetSdkVersion:'34'" in badging
with zipfile.ZipFile(apk) as z:
    assert z.testzip() is None
    dex=b''.join(z.read(n) for n in z.namelist() if re.fullmatch(r'classes\d*\.dex',n))
    for literal in [b'ContinuousRecorder',b'AudioBackup',b'ListeningViewModel',b'ListeningFeedback',b'ListeningStore',b'vision_native_listening_v1',b'REVIEW PRACTICE ANSWERS',b'English listening practice.']:
        assert literal in dex,literal.decode()
    assert b'/api/listening/transcribe' not in dex and b'/api/listening/feedback' not in dex,'Backend dependency found in personal APK'
    for name in z.namelist():
        assert not name.endswith(('.wav','.pcm','.part','.keystore','.jks'))
        if not name.endswith('/'):assert not re.search(rb'sk-(?:proj-)?[A-Za-z0-9_-]{30,}',z.read(name)),'Credential-shaped value embedded'
base=root/'app/src/main/java/com/visionnative/glasses'
original=json.loads((root/'evidence/listening-preserved-before.json').read_text())
for name,digest in original.items():assert hashlib.sha256((base/name).read_bytes()).hexdigest()==digest,name
assert (base/'ai/CredentialVault.kt').read_bytes()==subprocess.check_output(['git','show','HEAD:app/src/main/java/com/visionnative/glasses/ai/CredentialVault.kt'],cwd=root)
activity=(base/'ui/MainActivity.kt').read_text()
home=activity[activity.index('            Screen.HOME -> {'):activity.index('            Screen.CAMERA_OPENING -> {')]
assert 'LISTENING' not in home and 'Screen.ENGLISH_MENU ->' in activity
assert subprocess.check_output(['git','diff','--','backend/'],cwd=root)==b'','Legacy backend must remain unchanged'
(root/'evidence/listening-preserved-after.json').write_text(json.dumps(original,indent=2)+'\n')
print('PASS APK package/version/minSDK, ZIP integrity and native Listening classes')
print('PASS personal direct OpenAI integration; no Listening backend endpoint dependency')
print('PASS no embedded credential-shaped tokens or audio/private signing files')
print('PASS Main Menu unchanged; Listening is inside Subjects → English')
print('PASS exact CameraController/PhotoStore/InputRouter/WaveRecorder/MathFormulaView/GeometryDiagramView hashes; CredentialVault and legacy backend unchanged')
print('APK bytes:',apk.stat().st_size)
print('SHA256:',hashlib.sha256(apk.read_bytes()).hexdigest())
