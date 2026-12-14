#!/usr/bin/env python3
"""Compile actual Kotlin against cached SDK/AARs. This is NOT an APK build or Android test."""
from pathlib import Path
import os
import subprocess
import sys
import shutil
import zipfile

root = Path(__file__).resolve().parents[1]
cache = Path.home() / '.gradle/caches/modules-2/files-2.1'
work = root / '.checks'
work.mkdir(exist_ok=True)
java_home = os.environ.get('JAVA_HOME')
if not java_home:
    detected = subprocess.run(['/usr/libexec/java_home', '-v', '17'], capture_output=True, text=True)
    if detected.returncode == 0:
        java_home = detected.stdout.strip()
java = str(Path(java_home) / 'bin/java') if java_home else '/Applications/NCALayer.app/Contents/Resources/bin/java'
bytecode_target = '17' if java_home else '1.8'
if not Path(java).is_file():
    sys.exit('Set JAVA_HOME to a local Java runtime (8+ for this isolated check, 17+ for APK build).')
def artifact(group, name, version):
    return list((cache / group / name / version).glob('*/*.jar'))
compiler = []
for coordinates in [('org.jetbrains.kotlin', 'kotlin-compiler-embeddable', '1.9.24'), ('org.jetbrains.kotlin', 'kotlin-stdlib', '1.9.24'), ('org.jetbrains.kotlin', 'kotlin-script-runtime', '1.9.24'), ('org.jetbrains.kotlin', 'kotlin-reflect', '1.6.10'), ('org.jetbrains.intellij.deps', 'trove4j', '1.0.20200330'), ('org.jetbrains', 'annotations', '13.0')]:
    compiler += artifact(*coordinates)
stdlib = artifact('org.jetbrains.kotlin', 'kotlin-stdlib', '1.9.24')
gson = artifact('com.google.code.gson', 'gson', '2.10.1')
assert gson, 'Cached Gson 2.10.1 required for isolated protocol tests'
def compile(files, dependencies, output):
    if output.exists():
        shutil.rmtree(output)
    output.mkdir(exist_ok=True)
    command = [java, '-Xmx1024m', '-cp', os.pathsep.join(map(str, compiler)), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect', '-jvm-target', bytecode_target, '-classpath', os.pathsep.join(map(str, dependencies)), '-d', str(output), *map(str, files)]
    result = subprocess.run(command, cwd=root)
    if result.returncode:
        sys.exit(result.returncode)

main = root / 'app/src/main/java/com/visionnative/glasses'
tests = root / 'app/src/test/java/com/visionnative/glasses'
core = work / 'core'
pure_math = [p for p in (main / 'math').glob('*.kt') if p.name not in {'MathFormulaView.kt', 'MathResultPanel.kt'}]
pure_geometry = [main / 'geometry/GeometryScene.kt', main / 'geometry/GeometryExamples.kt', main / 'geometry/GeometryConstructions.kt', main / 'geometry/SolidSchematics.kt', main / 'geometry/SolidsAndNets.kt', main / 'geometry/FunctionGraph.kt']
compile([main / 'model/StateMachine.kt', main / 'photos/PhotoExport.kt', main / 'model/OpenAiProbeReport.kt', main / 'input/InputRouter.kt', main / 'ai/ResponsesProtocol.kt', main / 'ai/WritingKit.kt', main / 'ai/AnalysisRecovery.kt', main / 'ai/MathReceipt.kt', main / 'ai/CredentialRules.kt', main / 'network/ServiceFailure.kt', tests / 'CoreChecks.kt', tests / 'ResponsesChecks.kt', tests / 'MathChecks.kt', tests / 'GeometryRecoveryChecks.kt', tests / 'GeometryConstructionChecks.kt', tests / 'StereometryChecks.kt', tests / 'PhotoExportChecks.kt', tests / 'VoiceChecks.kt', tests / 'ListeningChecks.kt', tests / 'CsChecks.kt', tests / 'Grade11MathChecks.kt', main / 'ai/CsContract.kt', main / 'ai/CsSample.kt', *pure_math, *pure_geometry, main / 'voice/Conversation.kt', main / 'voice/FollowUpProtocol.kt', main / 'voice/AudioProtocol.kt', main / 'voice/AudioFiles.kt', *[main / ('listening/' + n) for n in ['ListeningSession.kt','ListeningFeedback.kt','AudioBackup.kt']]], [*stdlib, *gson], core)
subprocess.run([java, '-cp', os.pathsep.join(map(str, [core, *stdlib, *gson])), 'com.visionnative.glasses.CoreChecks'], check=True)
subprocess.run([java, '-cp', os.pathsep.join(map(str, [core, *stdlib, *gson])), 'com.visionnative.glasses.ResponsesChecks'], check=True)
subprocess.run([java, '-cp', os.pathsep.join(map(str, [core, *stdlib, *gson])), 'com.visionnative.glasses.MathChecks'], check=True)
subprocess.run([java, '-cp', os.pathsep.join(map(str, [core, *stdlib, *gson])), 'com.visionnative.glasses.VoiceChecks'], check=True)
subprocess.run([java, '-cp', os.pathsep.join(map(str, [core, *stdlib, *gson])), 'com.visionnative.glasses.ListeningChecks'], check=True)
subprocess.run([java, '-cp', os.pathsep.join(map(str, [core, *stdlib, *gson])), 'com.visionnative.glasses.CsChecks'], check=True)
subprocess.run([java, '-cp', os.pathsep.join(map(str, [core, *stdlib, *gson])), 'com.visionnative.glasses.GeometryRecoveryChecks'], check=True)
subprocess.run([java, '-cp', os.pathsep.join(map(str, [core, *stdlib, *gson])), 'com.visionnative.glasses.GeometryConstructionChecks'], check=True)
subprocess.run([java, '-cp', os.pathsep.join(map(str, [core, *stdlib, *gson])), 'com.visionnative.glasses.StereometryChecks'], check=True)
subprocess.run([java, '-cp', os.pathsep.join(map(str, [core, *stdlib, *gson])), 'com.visionnative.glasses.PhotoExportChecks'], check=True)
subprocess.run([java, '-cp', os.pathsep.join(map(str, [core, *stdlib, *gson])), 'com.visionnative.glasses.Grade11MathChecks'], check=True)
if '--core-only' in sys.argv:
    sys.exit(0)
dependencies = [*stdlib, *gson]
sdk = Path(os.environ.get('ANDROID_HOME', str(Path.home() / 'Library/Android/sdk')))
dependencies.append(sdk / 'platforms/android-34/android.jar')
lib = work / 'lib'
lib.mkdir(exist_ok=True)
for group in cache.iterdir():
    if not group.name.startswith(('androidx.', 'org.jetbrains.kotlinx', 'com.squareup.', 'org.jetbrains.annotations', 'org.jetbrains')):
        continue
    # Only runtime dependencies; never add Gradle/compiler jars to app classpath.
    for package in group.iterdir():
        if group.name == 'org.jetbrains.kotlin' and package.name not in ('kotlin-stdlib', 'kotlin-stdlib-jdk7', 'kotlin-stdlib-jdk8'):
            continue
        versions = sorted((v for v in package.iterdir() if v.is_dir()), key=lambda p: tuple(int(n) if n.isdigit() else 0 for n in p.name.split('.')))
        if not versions:
            continue
        for archive in versions[-1].glob('*/*'):
            if archive.suffix == '.jar' and not archive.name.endswith(('-sources.jar', '-javadoc.jar')):
                dependencies.append(archive)
            elif archive.suffix == '.aar':
                with zipfile.ZipFile(archive) as z:
                    if 'classes.jar' in z.namelist():
                        target = lib / (group.name + '-' + package.name + '.jar')
                        target.write_bytes(z.read('classes.jar'))
                        dependencies.append(target)
stub = work / 'BuildConfig.kt'
stub.write_text('package com.visionnative.glasses\nobject BuildConfig { const val MAX_PHOTOS = 6 }\n')
compile([*main.rglob('*.kt'), stub], dependencies, work / 'android-syntax')
print(f'PASS Android Kotlin source compilation against cached SDK/AARs (JVM {bytecode_target} check only, NOT APK/AGP validation)')
optional = sdk / 'platforms/android-34/optional'
compile([*(root / 'app/src/androidTest').rglob('*.kt')], [*dependencies, work / 'android-syntax', optional / 'android.test.base.jar', optional / 'android.test.runner.jar'], work / 'instrumentation-syntax')
print('PASS Android instrumentation test source compilation (NOT instrumentation execution)')
