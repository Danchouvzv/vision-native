#!/usr/bin/env python3
"""Package reviewable source/evidence only; never disguise this archive as an APK."""
from pathlib import Path
import hashlib
import zipfile

root = Path(__file__).resolve().parents[1]
dist = root / 'dist'
dist.mkdir(exist_ok=True)
archive = dist / 'vision-native-source.zip'
excluded = {'.gradle', '.gradle-home', '.checks', '.npm-cache', 'node_modules', 'build', 'dist', 'private', '__pycache__', '.git'}
with zipfile.ZipFile(archive, 'w', zipfile.ZIP_DEFLATED) as output:
    for path in sorted(root.rglob('*')):
        rel = path.relative_to(root)
        if not path.is_file() or any(part in excluded for part in rel.parts) or path.name in {'.env', 'local.properties', '.DS_Store'} or path.suffix in {'.jks', '.keystore'}:
            continue
        output.write(path, str(Path('vision-native-apk') / rel))
with zipfile.ZipFile(archive) as output:
    assert output.testzip() is None
digest = hashlib.sha256(archive.read_bytes()).hexdigest()
(dist / 'SOURCE_SHA256SUMS').write_text(digest + '  vision-native-source.zip\n')
print(f'{archive}\n{archive.stat().st_size} bytes\nSHA256 {digest}')
