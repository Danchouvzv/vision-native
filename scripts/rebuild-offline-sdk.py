#!/usr/bin/env python3
"""Incremental Kotlin-only debug update using real Android SDK tools, without Gradle sockets.

Requires the original Gradle APK, merged manifest, R.jar and external-library DEX.
Rebuild the entire app with scripts/build.sh when Gradle is available. It preserves
original resources and merged application attributes, synchronizes declared voice permission/features/queries, and may add the declared pure-Java Gson runtime JAR.
Other Android library resource/manifest changes require the full Gradle pipeline.
"""
from pathlib import Path
import hashlib
import copy
import os
import re
import shutil
import subprocess
import zipfile
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
os.chdir(root)
gradle_config = (root / 'app/build.gradle.kts').read_text()
version_code = re.search(r'versionCode\s*=\s*(\d+)', gradle_config).group(1)
version_name = re.search(r'versionName\s*=\s*"([0-9.]+)"', gradle_config).group(1)
java_home = Path(os.environ.get('JAVA_HOME') or subprocess.check_output(['/usr/libexec/java_home', '-v', '17'], text=True).strip())
sdk = Path(os.environ.get('ANDROID_HOME', str(Path.home() / 'Library/Android/sdk')))
tools = sdk / 'build-tools/34.0.0'
env = {**os.environ, 'JAVA_HOME': str(java_home)}
def run(*args):
    subprocess.run(list(map(str, args)), env=env, check=True)

baseline = root / 'app/build/outputs/apk/debug/app-debug.apk'
assert hashlib.sha256(baseline.read_bytes()).hexdigest() == '8bda7251cf562a4d86818a3b8abe3365a2949312f452011ebd966f6704566337', 'Expected original qualified Gradle baseline; use normal build for a different baseline.'
work = root / '.checks/offline-sdk'
work.mkdir(parents=True, exist_ok=True)
run('python3', root / 'scripts/check-kotlin.py')

# Use the exact original resource IDs and external dependencies. Kotlin app classes are new.
r_jar = root / 'app/build/intermediates/compile_and_runtime_not_namespaced_r_class_jar/debug/processDebugResources/R.jar'
external_dex = root / 'app/build/intermediates/dex/debug/mergeExtDexDebug/classes.dex'
assert r_jar.is_file() and external_dex.is_file()
build_config = root / 'app/build/generated/source/buildConfig/debug/com/visionnative/glasses/BuildConfig.java'
config_dir = work / 'generated'
config_dir.mkdir(exist_ok=True)
config = config_dir / 'BuildConfig.java'
config_source = re.sub(r'VERSION_CODE = \d+;', 'VERSION_CODE = ' + version_code + ';', build_config.read_text())
config_source = re.sub(r'VERSION_NAME = "[^"]*";', 'VERSION_NAME = "' + version_name + '";', config_source)
config_source = re.sub(r'^.*BACKEND_URL.*\n', '', config_source, flags=re.MULTILINE)
config.write_text(config_source)
run(java_home / 'bin/javac', '-source', '17', '-target', '17', '-d', config_dir, config)
compiled = root / '.checks/android-syntax'
program = work / 'app-classes.jar'
with zipfile.ZipFile(program, 'w', zipfile.ZIP_DEFLATED) as output:
    for path in sorted(compiled.rglob('*.class')):
        if path.name == 'BuildConfig.class':
            continue
        output.write(path, str(path.relative_to(compiled)))
    for path in sorted(config_dir.rglob('*.class')):
        output.write(path, str(path.relative_to(config_dir)))
dex_dir = work / 'dex'
if dex_dir.exists():
    shutil.rmtree(dex_dir)
dex_dir.mkdir()
extra_programs = []
if 'com.google.code.gson:gson:2.10.1' in gradle_config:
    gson = list((Path.home() / '.gradle/caches/modules-2/files-2.1/com.google.code.gson/gson/2.10.1').glob('*/*.jar'))
    assert len(gson) == 1, 'Expected cached Gson 2.10.1 runtime'
    extra_programs += gson
run(tools / 'd8', '--debug', '--min-api', '26', '--lib', sdk / 'platforms/android-34/android.jar', '--output', dex_dir, program, r_jar, external_dex, *extra_programs)

# AAPT2 links a new binary manifest against the unchanged original resource table.
android = '{http://schemas.android.com/apk/res/android}'
ET.register_namespace('android', 'http://schemas.android.com/apk/res/android')
manifest = ET.parse(root / 'app/build/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml')
manifest.getroot().set(android + 'versionCode', version_code)
manifest.getroot().set(android + 'versionName', version_name)
# Explicit voice manifest additions, linked by AAPT2 against unchanged resource IDs.
# Keep merged debug application/library attributes; sync only the declared public APIs.
source_manifest = ET.parse(root / 'app/src/main/AndroidManifest.xml').getroot()
old_permissions = {e.get(android + 'name') for e in manifest.getroot().findall('uses-permission')}
new_permissions = {e.get(android + 'name') for e in source_manifest.findall('uses-permission')}
assert old_permissions <= new_permissions
assert new_permissions - old_permissions <= {'android.permission.RECORD_AUDIO'}, 'Use the full Gradle pipeline for unrelated manifest changes.'
for tag in ('uses-permission', 'uses-feature', 'queries'):
    for element in list(manifest.getroot().findall(tag)):
        manifest.getroot().remove(element)
    for element in source_manifest.findall(tag):
        manifest.getroot().insert(0, copy.deepcopy(element))
xml = work / 'AndroidManifest.xml'
manifest.write(xml, encoding='utf-8', xml_declaration=True)
linked = work / 'manifest.apk'
run(tools / 'aapt2', 'link', '-o', linked, '--manifest', xml, '-I', sdk / 'platforms/android-34/android.jar', '-I', baseline)
unsigned = work / 'unsigned.apk'
with zipfile.ZipFile(baseline) as old, zipfile.ZipFile(linked) as new, zipfile.ZipFile(unsigned, 'w', zipfile.ZIP_DEFLATED) as output:
    for info in old.infolist():
        if info.filename.startswith('assets/math/'):
            continue
        if info.filename == 'AndroidManifest.xml' or re.fullmatch(r'classes\d*\.dex', info.filename):
            continue
        if info.filename == 'META-INF/MANIFEST.MF' or re.match(r'META-INF/[^/]+\.(SF|RSA|DSA|EC)$', info.filename):
            continue
        output.writestr(info, old.read(info.filename))
    for asset in sorted((root / 'app/src/main/assets').rglob('*')):
        if asset.is_file():
            output.write(asset, 'assets/' + str(asset.relative_to(root / 'app/src/main/assets')))
    output.writestr('AndroidManifest.xml', new.read('AndroidManifest.xml'))
    for dex in sorted(dex_dir.glob('*.dex')):
        output.write(dex, dex.name)
aligned = work / 'aligned.apk'
signed = work / 'vision-native-debug.apk'
run(tools / 'zipalign', '-f', '4', unsigned, aligned)
run(tools / 'apksigner', 'sign', '--ks', Path.home() / '.android/debug.keystore', '--ks-key-alias', 'androiddebugkey', '--ks-pass', 'pass:android', '--key-pass', 'pass:android', '--out', signed, aligned)
signature = subprocess.check_output([str(tools / 'apksigner'), 'verify', '--verbose', '--print-certs', str(signed)], env=env, text=True)
assert '6547dfa3f6b89a381cb94ee8bbc2690ab316da2d618a6dbc393248bcfa0a1dfc' in signature, 'Debug signer differs; do not replace installed app.'
badging = subprocess.check_output([str(tools / 'aapt'), 'dump', 'badging', str(signed)], env=env, text=True)
assert "name='com.visionnative.glasses' versionCode='" + version_code + "' versionName='" + version_name + "'" in badging
with zipfile.ZipFile(signed) as apk:
    assert apk.testzip() is None
    dex = b''.join(apk.read(name) for name in apk.namelist() if name.endswith('.dex'))
    assert b'NAVIGATION_REPEAT_IGNORED' in dex and b'SWIPE FILTER:' in dex
    assert b'Landroidx/activity/ComponentActivity;' in dex
    assert b'Landroidx/lifecycle/runtime/R$id;' in dex or b'Landroidx/lifecycle/R$id;' in dex
dist = root / 'dist'
backup = dist / 'vision-native-debug-0.1.0.apk'
if not backup.exists():
    shutil.copy2(baseline, backup)
shutil.copy2(signed, dist / 'vision-native-debug.apk')
(dist / 'apk-badging.txt').write_text(badging)
(dist / 'apk-signature.txt').write_text(signature)
digest = hashlib.sha256(signed.read_bytes()).hexdigest()
(dist / 'SHA256SUMS').write_text(digest + '  dist/vision-native-debug.apk\n')
print(f'PASS real SDK debug update: version {version_name} ({version_code}), {signed.stat().st_size} bytes, SHA256 {digest}')
print('Built with Kotlin compiler, D8, AAPT2, zipalign and apksigner; Gradle invocation remains sandbox-blocked. Hardware test pending.')
