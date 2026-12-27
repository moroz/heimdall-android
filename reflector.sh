#!/bin/bash
# ART does not expose JDK 9's Method.canAccess. Compile the exact matching
# Clojure source with its existing pre-modules access check selected.
set -euo pipefail
cd "$(dirname "$0")/build/runtime"
version=1.12.6
src=../clojure-source.jar
if [[ ! -f $src ]]; then
 curl -fsSL "https://repo.maven.apache.org/maven2/org/clojure/clojure/$version/clojure-$version-sources.jar" -o "$src"
fi
echo "6fd9498b435f3fd6717be0b997f433351cb58e8ff49d36a71d2d7604957070c0  $src" | shasum -a 256 -c -
mkdir -p reflector
unzip -p "$src" clojure/lang/Reflector.java | sed '/return System.getProperty("java.vm.specification.version")/c\
    return true;
' > reflector/Reflector.java
javac --release 17 -cp "clojure-$version.jar" -d reflector reflector/Reflector.java
jar uf "clojure-$version.jar" -C reflector clojure/lang/Reflector.class -C reflector Reflector.java
