#!/usr/bin/env bash
# Compila el informe final y el manual de usuario de Passly. Solo necesita Docker.
#
#   bash docs/entrega-final/latex/compilar.sh            # todo
#   bash docs/entrega-final/latex/compilar.sh informe    # solo el informe
#   bash docs/entrega-final/latex/compilar.sh manual     # solo el manual
#
# Salidas: docs/entrega-final/Passly_Informe_Final_Grupo2.pdf y Passly_Manual_de_Usuario_Grupo2.pdf
set -euo pipefail
export MSYS_NO_PATHCONV=1
AQUI="$(cd "$(dirname "$0")" && pwd)"
RAIZ="$(cd "$AQUI/../../.." && pwd)"
# En Git Bash (Windows) Docker necesita la ruta con letra de unidad.
MONTAR="$( (cd "$AQUI" && pwd -W 2>/dev/null) || echo "$AQUI")"
QUE="${1:-todo}"

echo "== Imagen de LaTeX"
docker image inspect passly-latex:2 >/dev/null 2>&1 || docker build -q -t passly-latex:2 "$MONTAR"

echo "== Diagramas (PlantUML)"
docker run --rm -v "$MONTAR:/w" -w /w/diagramas plantuml/plantuml:1.2025.4 \
  -tpng -charset UTF-8 -o /w/figuras ./*.puml
cp "$RAIZ/docs/diagramas/casos-de-uso.png" "$RAIZ/docs/diagramas/integracion-soa.png" "$AQUI/figuras/"

echo "== Anexos generados desde el repo"
(cd "$RAIZ" && python docs/entrega-final/latex/generar-anexos.py)

compilar() { # $1 = carpeta, $2 = archivo .tex, $3 = PDF de salida
  docker run --rm -v "$MONTAR:/w" -w "/w/$1" passly-latex:2 \
    latexmk -pdf -interaction=nonstopmode -halt-on-error -file-line-error "$2" >/dev/null
  cp "$AQUI/$1/${2%.tex}.pdf" "$RAIZ/docs/entrega-final/$3"
  echo "   $3: $(docker run --rm -v "$MONTAR:/w" passly-latex:2 pdfinfo "/w/$1/${2%.tex}.pdf" | grep Pages)"
}

if [[ "$QUE" == todo || "$QUE" == informe ]]; then
  echo "== Informe final"; compilar informe informe.tex Passly_Informe_Final_Grupo2.pdf
fi
if [[ "$QUE" == todo || "$QUE" == manual ]]; then
  echo "== Manual de usuario"; compilar manual manual.tex Passly_Manual_de_Usuario_Grupo2.pdf
fi
