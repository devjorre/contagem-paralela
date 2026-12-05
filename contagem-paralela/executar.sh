#!/bin/sh
# Uso: ./executar.sh [benchmark [opcoes] | contar <arquivo> <palavra> | gui]
set -e
cd "$(dirname "$0")"
rm -rf out && mkdir out
javac -encoding UTF-8 --release 11 -cp lib/jocl-2.0.4.jar -d out src/paralelismo/*.java
exec java -cp "out:lib/jocl-2.0.4.jar" paralelismo.Main "$@"
