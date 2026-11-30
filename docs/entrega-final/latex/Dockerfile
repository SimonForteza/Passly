# Imagen para compilar el informe y el manual (docs/entrega-final/latex/compilar.sh).
# Parte de la distribución "medium" de TeX Live y suma los pocos paquetes que usan los documentos,
# más poppler para revisar los PDF (pdfinfo, pdftoppm). Compila con un usuario sin privilegios.
FROM texlive/texlive:latest-medium
RUN tlmgr install tcolorbox environ trimspaces tikzfill pdfcol multirow needspace \
        sourcesans fontaxes mweights sourcecodepro \
    && apt-get update && apt-get install -y --no-install-recommends poppler-utils \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --create-home latex
USER latex
