#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$(readlink -f "$0")")"
JDK="${JAVA_HOME:-$HOME/.jdks/liberica-full-25.0.4}"
if [[ ! -x "$JDK/bin/java" || ! -x "$JDK/bin/javac" ]]; then
    JDK="$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")"
fi
if [[ ! -x "$JDK/bin/java" || ! -x "$JDK/bin/javac" ]]; then
    echo "JDK 25 is required. Set JAVA_HOME to your Liberica JDK 25 directory."
    exit 1
fi
JAVAC_VERSION=$("$JDK/bin/javac" -version 2>&1 | awk '{print $2}' | cut -d. -f1)
if [[ ! "$JAVAC_VERSION" =~ ^[0-9]+$ ]] || (( JAVAC_VERSION < 25 )); then
    echo "Found JDK $JAVAC_VERSION; this project is configured for JDK 25. Set JAVA_HOME to Liberica JDK 25."
    exit 1
fi
mkdir -p build
"$JDK/bin/javac" -encoding UTF-8 -cp "libs/L2ClientDat.jar" -d build src/*.java
exec "$JDK/bin/java" -Dfile.encoding=UTF-8 -cp "libs/L2ClientDat.jar:build" L2SpreadsheetEditor
