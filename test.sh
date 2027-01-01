#!/bin/sh
# Tests drop detection on this computer. No TV or Android SDK needed.
set -e
cd "$(dirname "$0")"
. ./env.sh
mkdir -p build/test
javac -d build/test src/com/tvvis/neon/DropDetector.java test/com/tvvis/neon/DropTest.java
java -cp build/test com.tvvis.neon.DropTest
