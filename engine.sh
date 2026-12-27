#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
R=${NETRUNNER_ROOT:-"$HOME/working/netrunner/netrunner-jinteki"}
out="$PWD/build/runtime"
if [[ -d "$out/classes" ]]; then mv "$out/classes" "$out/classes-old-$$"; fi
mkdir -p "$out"/{src,assets,classes}
cp "$R/practice/input.json" "$out/assets/"
cp "$R/src/main/resources/inventory.tsv" "$out/assets/"
cp "$R/.run/data.edn" "$out/assets/"
cp "$R"/.run/upstream/LICENSE* "$out/assets/"
java -cp "$R/headless/lib/*" clojure.main genesis.clj "$out/assets/data.edn" "$out/assets/inventory.tsv"
python3 assemble.py "$R" "$out"
cd "$R/.run/upstream"
export root="$out/assets"
java -Xmx4g -Dheimdall.inventory="$root/inventory.tsv" -Dheimdall.data="$root/data.edn" -Dclojure.compile.path="$out/classes" \
 -cp "$out/classes:$out/src:$R/headless/lib/*:resources:src/clj:src/cljc" clojure.lang.Compile arena
cd "$out"
jar cf engine.jar -C classes . -C "$R/.run/upstream/resources" public/i18n/en
for lib in "$R"/headless/lib/*.jar; do
 case "$lib" in *postgresql*|*checker-qual*) continue;; esac
 cp "$lib" .
done
"$out/../../reflector.sh"
