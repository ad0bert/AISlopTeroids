#!/bin/bash
# SessionStart hook for cloud sessions (does nothing on your own machine):
# 1. JDK 25 (cloud sessions ship Java 21).
# 2. The engine at the version pom.xml asks for, built from its public repository into ~/.m2, like CI does.
#    The clone stays at ~/engine-src so agents can read the engine's code, history and release notes.
[ "$CLAUDE_CODE_REMOTE" = "true" ] || exit 0
JDK=/usr/lib/jvm/java-25-openjdk-amd64
if [ ! -x "$JDK/bin/javac" ]; then
  (apt-get update -qq && DEBIAN_FRONTEND=noninteractive apt-get install -y -qq openjdk-25-jdk-headless) >/dev/null 2>&1 \
    || echo "Could not install JDK 25" >&2
fi
export JAVA_HOME=$JDK PATH=$JDK/bin:$PATH
if [ -n "$CLAUDE_ENV_FILE" ]; then
  echo "export JAVA_HOME=$JDK" >> "$CLAUDE_ENV_FILE"
  echo "export PATH=$JDK/bin:\$PATH" >> "$CLAUDE_ENV_FILE"
fi

cd "$CLAUDE_PROJECT_DIR" || exit 0
engine=$(sed -n 's:.*<engine.version>\(.*\)</engine.version>.*:\1:p' pom.xml | head -1)
[ -n "$engine" ] || exit 0
jar="$HOME/.m2/repository/io/github/ad0bert/engine-named-scratch/$engine/engine-named-scratch-$engine.jar"
src="$HOME/engine-src"
if [ ! -d "$src/.git" ]; then
  git clone -q --filter=blob:none https://github.com/ad0bert/EngineNamedScratch.git "$src" 2>/dev/null \
    || { echo "Could not clone the engine; build it as README.md 'Build and run' says" >&2; exit 0; }
else
  git -C "$src" fetch -q --tags origin 2>/dev/null
fi
if [ ! -f "$jar" ]; then
  ( cd "$src" && git checkout -q -f "v$engine" && \
    mvn -B -q versions:set -DnewVersion="$engine" -DgenerateBackupPoms=false && \
    mvn -B -q install -DskipTests -pl engine -am ) >/dev/null 2>&1 \
    || echo "Could not build engine $engine; see README.md 'Build and run'" >&2
fi
git -C "$src" checkout -q -f master 2>/dev/null; git -C "$src" pull -q --ff-only 2>/dev/null
exit 0
