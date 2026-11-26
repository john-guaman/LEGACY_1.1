#!/bin/sh
# Verifica que el codigo no use construcciones/APIs posteriores a JDK 1.1.
# Uso: tools/check-jdk11.sh   (devuelve 1 si encuentra algo)
cd "$(dirname "$0")/.." || exit 2
status=0
check() {
    # $1 = descripcion, $2 = regex extendida
    hits=$(grep -rnE "$2" src test --include=*.java | grep -vE '^\S+:[0-9]+:\s*(//|\*|/\*)' | grep -v 'Set-Cookie')
    if [ -n "$hits" ]; then
        echo "NO COMPATIBLE JDK 1.1 - $1:"
        echo "$hits"
        status=1
    fi
}
check "generics"                    '\b[A-Z][A-Za-z]*<[A-Z?][A-Za-z]*[,>]'
check "anotaciones"                 '^\s*@[A-Za-z]'
check "for-each"                    'for \([^;)]*:[^;)]*\)'
check "java.util.* de Collections"  '\b(ArrayList|HashMap|HashSet|LinkedList|TreeMap|Collections|Arrays|Iterator|List|Map|Set)\b'
check "StringBuilder"               '\bStringBuilder\b'
check "metodos String posteriores"  '(^|[^a-z])(isEmpty|contains|replaceAll|matches|split|join|repeat|strip)\(|String\.format\('
check "valueOf boxing (1.5)"        '\b(Long|Integer)\.valueOf\('
check "assert / enum / varargs"     '^\s*assert |\benum\b|\.\.\.\s*[a-z]'
check "try-with-resources"          'try \('
check "diamond / lambdas"           '<>|->'
check "NIO / java.time"             'java\.(nio|time)'
check "File.createTempFile (1.2)"   'createTempFile'
[ $status -eq 0 ] && echo "OK: sin construcciones posteriores a JDK 1.1"
exit $status
