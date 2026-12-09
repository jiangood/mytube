#!/usr/bin/env bash
# AGP 9 uses built-in Kotlin support. A few older plugins still apply the
# Kotlin Gradle plugin explicitly or use the removed `android.kotlinOptions`
# block, which makes the Android build fail.
#
# This script patches the installed pub packages in place. It is idempotent:
# running it again only reports that the packages are already patched.
#
# Run it once after `flutter pub get`, before `flutter build apk`.
set -euo pipefail

PUB_CACHE_DIR="${PUB_CACHE:-$HOME/.pub-cache}"

if [ ! -d "$PUB_CACHE_DIR" ]; then
  echo "pub cache not found: $PUB_CACHE_DIR" >&2
  exit 1
fi

python3 - "$PUB_CACHE_DIR" <<'PY'
import re
import sys
from pathlib import Path

pub_cache = Path(sys.argv[1]) / 'hosted' / 'pub.dev'
if not pub_cache.is_dir():
    pub_cache = Path(sys.argv[1])
packages = [
    'android_path_provider-0.3.2',
    'device_info_plus-12.4.0',
    'network_info_plus-7.0.0',
    'package_info_plus-9.0.1',
    'pick_or_save-2.2.4',
    'sensors_plus-5.0.1',
    'share_plus-12.0.2',
    'wakelock_plus-1.5.2',
]

kgp_lines = {
    "apply plugin: 'kotlin-android'",
    'apply plugin: "kotlin-android"',
    "apply plugin: 'org.jetbrains.kotlin.android'",
    'apply plugin: "org.jetbrains.kotlin.android"',
    "id 'org.jetbrains.kotlin.android'",
    'id "org.jetbrains.kotlin.android"',
}

patched = 0
missing = 0
for package in packages:
    build_file = pub_cache / package / 'android' / 'build.gradle'
    if not build_file.exists():
        print(f'skip (not installed): {package}')
        missing += 1
        continue

    source = build_file.read_text()
    changed = False
    lines = []
    for line in source.splitlines():
        if line.strip() in kgp_lines:
            lines.append('// [AGP9 built-in Kotlin] ' + line)
            changed = True
        else:
            lines.append(line)
    text = '\n'.join(lines) + '\n'

    new_text, count = re.subn(
        r'\n[ \t]*kotlinOptions \{[^}]*\}\n',
        '\n',
        text,
    )
    if count:
        changed = True
        text = new_text

    if changed:
        build_file.write_text(text)
        print(f'patched: {package}')
        patched += 1
    else:
        print(f'already patched: {package}')

print(f'\n{patched} package(s) patched, {missing} missing.')
PY
