#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p target/classes
javac --release 25 -d target/classes src/main/java/pi/*.java
cp -R src/main/resources/. target/classes/
jar --create --file target/bluetooth-manager-1.0.0.jar --main-class pi.Main -C target/classes .
