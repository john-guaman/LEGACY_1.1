#!/bin/sh
# Compila y prueba el core bancario.
#   ./build.sh          compila a out/classes y corre las pruebas
#   ./build.sh run [puerto]   levanta el servidor web en http://localhost:8080
#
# Con un JDK 1.1 real (javac 1.1.x) los flags -source/-target no existen:
# se usa JAVAC_FLAGS="" . Con un JDK moderno se compila para el minimo
# que soporte (8) y el chequeador garantiza que el codigo es 1.1-compatible.
set -e
cd "$(dirname "$0")"
JAVAC_FLAGS=${JAVAC_FLAGS-"-source 8 -target 8 -Xlint:-options -Xlint:-removal"}
rm -rf out && mkdir -p out/classes
find src test -name '*.java' > out/sources.txt
javac $JAVAC_FLAGS -d out/classes @out/sources.txt
if [ "$1" = "run" ]; then
    shift
    exec java -cp out/classes com.corebank.CoreMain "$@"
fi
sh tools/check-jdk11.sh
java -cp out/classes com.corebank.BankTest
java -cp out/classes com.corebank.ModulesTest
