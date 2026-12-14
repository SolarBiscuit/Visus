#!/usr/bin/env bash
# Build Visus from a local mirror (Linux/macOS).
#
# Why: when the project sits on a GVFS/SMB mount, its path contains ':' (".../smb-share:server=host,share=forge/...").
# ':' is the classpath separator on Linux and macOS, so gradlew cannot even find its own wrapper jar there, and javac
# and Loom classpaths break the same way. A symlink does not help (Gradle resolves it back to the real path).
#
# What it does: rsync the sources to a local directory (one way, build outputs excluded), run gradlew there with the
# given arguments, then copy build/libs and build/reports back into the project.
#
#   tools/linux-build.sh build                       # T0 + T2 + mixinTargetCheck
#   tools/linux-build.sh mixinTargetCheck -PsodiumJars=/path/xenon.jar
#   VISUS_BUILD_DIR=/fast/disk/visus JAVA_HOME=~/.jdks/jdk-17 tools/linux-build.sh test
set -euo pipefail

SRC="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DST="${VISUS_BUILD_DIR:-${XDG_CACHE_HOME:-$HOME/.cache}/visus-build}"
mkdir -p "$DST"

rsync -a --delete \
	--exclude '/build/' --exclude '/.gradle/' --exclude '/*/build/' --exclude '/logs/' --exclude '/docs/' \
	--exclude '/run/' --exclude '/.idea/' \
	"$SRC/" "$DST/"
# A Windows checkout can leave gradlew with CRLF endings, which sh cannot run.
sed -i 's/\r$//' "$DST/gradlew"

if [ -z "${JAVA_HOME:-}" ]; then
	for j in /usr/lib/jvm/temurin-17-jdk-amd64 "$HOME"/.jdks/jdk-17* /usr/lib/jvm/java-17-openjdk*; do
		if [ -x "$j/bin/java" ]; then export JAVA_HOME="$j"; break; fi
	done
fi

status=0
(cd "$DST" && sh ./gradlew --no-daemon "$@") || status=$?

for d in build/libs build/reports build/test-results; do
	if [ -d "$DST/$d" ]; then
		mkdir -p "$SRC/$d"
		# SMB/GVFS refuses temp-file renames, chmod and utimes (rsync and cp both try): copy bytes only.
		python3 -I - "$DST/$d" "$SRC/$d" <<'PY'
import os, shutil, sys
src, dst = sys.argv[1], sys.argv[2]
for root, dirs, files in os.walk(src):
    out = os.path.join(dst, os.path.relpath(root, src))
    os.makedirs(out, exist_ok=True)
    for f in files:
        # Only the final jar goes back to the project (intermediate shadow/sources jars stay in the mirror).
        if f.endswith(("-shadow.jar", "-sources.jar", "-javadoc.jar", "-dev.jar")):
            continue
        shutil.copyfile(os.path.join(root, f), os.path.join(out, f))
PY
	fi
done
exit $status
