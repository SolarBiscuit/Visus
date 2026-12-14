#!/usr/bin/env bash
# T0 on Java 17, 21 and 25 (docs/VISUS-ARCHITECTURE.md A§6, scenario 12's unit half).
# Builds once on JDK 17, then runs the test task with each JDK as the test JVM (gradlew test -PtestJdk=N).
# JDKs are found by Gradle's toolchain detection (~/.jdks, /usr/lib/jvm, JAVA_HOME) or downloaded (foojay).
#
#   tools/jdk-matrix.sh            # 17 21 25
#   tools/jdk-matrix.sh 21 25
set -uo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "$HERE/.." && pwd)"
versions=("$@")
[ ${#versions[@]} -eq 0 ] && versions=(17 21 25)

# On a path containing ':' (SMB/GVFS mounts) Gradle cannot run in place; use the local mirror.
case "$ROOT" in
	*:*) runner=(bash "$HERE/linux-build.sh") ;;
	*) runner=(sh "$ROOT/gradlew" --no-daemon -p "$ROOT") ;;
esac

fail=0
summary=()
for v in "${versions[@]}"; do
	echo "=== T0 on JDK $v"
	if "${runner[@]}" cleanTest test -PtestJdk="$v" -x javadoc; then
		results="$ROOT/build/test-results/test"
		counts=$(python3 -I - "$results" <<'EOF'
import glob, re, sys
t = s = f = 0
for p in glob.glob(glob.escape(sys.argv[1]) + '/*.xml'):
    m = re.search(r'tests="(\d+)" skipped="(\d+)" failures="(\d+)" errors="(\d+)"', open(p, encoding='utf-8').read(4000))
    t += int(m[1]); s += int(m[2]); f += int(m[3]) + int(m[4])
print('%d tests, %d skipped, %d failed' % (t, s, f))
EOF
)
		summary+=("JDK $v: PASS ($counts)")
		manifest="$results/../determinism/manifest-$v.sha256"
		[ -f "$manifest" ] && cp "$manifest" "$ROOT/build/determinism-$v.sha256"
	else
		summary+=("JDK $v: FAIL")
		fail=1
	fi
done
printf '%s\n' "${summary[@]}"
# The transform must give the same bytes on every JDK (TransformDeterminismTest also checks the checked-in manifest).
first=""
for v in "${versions[@]}"; do
	f="$ROOT/build/determinism-$v.sha256"
	[ -f "$f" ] || continue
	if [ -z "$first" ]; then first="$f"; elif ! cmp -s "$first" "$f"; then echo "Determinism: JDK $v differs from $(basename "$first")"; fail=1; fi
done
[ -n "$first" ] && [ $fail -eq 0 ] && echo "Determinism: transformed GLSL identical on JDK ${versions[*]}"
exit $fail
