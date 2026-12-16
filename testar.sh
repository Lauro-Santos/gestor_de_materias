#!/bin/sh
# Console de testes do Gestor de Matérias (provisório; NÃO é a interface definitiva).
set -e
cd "$(dirname "$0")"
./gradlew -q --console=plain prepararConsole
exec build/console/iniciar.sh
