#!/usr/bin/env python3
"""Offline artifact assertions only: no hardware, network, or live-AI claims."""
from pathlib import Path
import hashlib,json,re,subprocess,zipfile,os
root=Path(__file__).resolve().parents[1]
apk=root/'dist/vision-native-debug.apk'
records=[]
with zipfile.ZipFile(apk) as z:
    assert z.testzip() is None
    for p in sorted((root/'app/src/main/assets/math').rglob('*')):
        if not p.is_file():continue
        entry='assets/math/'+str(p.relative_to(root/'app/src/main/assets/math'))
        assert z.read(entry)==p.read_bytes(),entry
        records.append({'path':entry,'sha256':hashlib.sha256(p.read_bytes()).hexdigest()})
    font_count=sum('/fonts/' in r['path'] for r in records)
    assert font_count==60
    # Never print potential secrets: only a failure file name.
    for name in z.namelist():
        if name.endswith('/') or name.startswith('META-INF/'):continue
        assert not re.search(rb'sk-(?:proj-)?[A-Za-z0-9_-]{30,}',z.read(name)), 'Credential-shaped token embedded: '+name
    dex=b''.join(z.read(n) for n in z.namelist() if n.endswith('.dex'))
    for literal in [b'GeometryDiagramView',b'MathFormulaView',b'vision_native_mathematics_v1',b'NAVIGATION_REPEAT_IGNORED',b'SWIPE FILTER:',b'CameraController',b'CredentialVault']:
        assert literal in dex,literal.decode()
original=(root/'evidence/preserved-components-before-direct.txt').read_text().splitlines()
for line in original:
    digest,relative=line.split(None,1)
    assert hashlib.sha256((root/relative).read_bytes()).hexdigest()==digest,relative
(root/'evidence/preserved-components-after-math.txt').write_text('\n'.join(original)+'\n')
(root/'evidence/math-asset-manifest.json').write_text(json.dumps(records,indent=2)+'\n')
print(f'PASS {len(records)} bundled math assets, including {font_count} font files, byte-for-byte source/APK identity')
print('PASS APK CRC, math/native class presence, no credential-shaped embedded token')
print('PASS exact CameraController, PhotoStore and InputRouter/NavigationGate source hashes')
print('APK bytes:',apk.stat().st_size)
print('SHA256:',hashlib.sha256(apk.read_bytes()).hexdigest())
