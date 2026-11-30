"""Genera los anexos del informe que salen de otros archivos del repo, para que no se desincronicen.

- anexo-endpoints.tex: desde docs/pruebas-de-api.md (que a su vez genera tests/api/verificar-cobertura.mjs).
- anexo-defectos.tex: desde la tabla de la parte 5 de docs/entrega-final/testing.md.

Uso (desde la raíz del repo): python docs/entrega-final/latex/generar-anexos.py
"""
import io
import re
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[3]
SALIDA = Path(__file__).resolve().parent / "informe" / "secciones"
BS = chr(92)  # barra invertida


def tex(s: str) -> str:
    s = s.replace(BS, BS + "textbackslash{}")
    for a, b in [("&", BS + "&"), ("%", BS + "%"), ("#", BS + "#"), ("_", BS + "_"),
                 ("{", BS + "{"), ("}", BS + "}"), ("$", BS + "$"),
                 ("~", BS + "textasciitilde{}"), ("^", BS + "textasciicircum{}")]:
        s = s.replace(a, b)
    return s


def md(s: str) -> str:
    s = s.replace("<br>", "; ")
    salida = ""
    for parte in re.split(r"(`[^`]*`)", s):
        if len(parte) > 1 and parte.startswith("`") and parte.endswith("`"):
            salida += BS + "cod{" + tex(parte[1:-1]) + "}"
        else:
            q = tex(parte)
            q = re.sub(r"\*\*([^*]+)\*\*", lambda m: BS + "textbf{" + m.group(1) + "}", q)
            salida += q
    return salida


FILA = BS * 2  # fin de fila de LaTeX


def endpoints() -> int:
    filas = []
    for linea in io.open(RAIZ / "docs" / "pruebas-de-api.md", encoding="utf-8"):
        if linea.startswith("| `"):
            celdas = [c.strip() for c in linea.strip().strip("|").split("|")]
            filas.append(celdas[:3])
    l = [
        BS + "section{Endpoints de la API y sus casos}" + BS + "label{anx:endpoints}",
        "Cada endpoint tiene al menos un caso de éxito y uno de error en la colección de Postman, que corre con "
        "Newman en el CI. La tabla se genera desde los controllers (" + BS + "cod{tests/api/verificar-cobertura.mjs}): "
        "un endpoint nuevo sin sus dos casos rompe el build.",
        "{" + BS + "footnotesize" + BS + "setlength{" + BS + "tabcolsep}{4pt}",
        BS + "begin{longtable}{@{}>{" + BS + "raggedright" + BS + "arraybackslash}p{6.1cm}>{" + BS + "raggedright"
        + BS + "arraybackslash}p{3.9cm}>{" + BS + "raggedright" + BS + "arraybackslash}p{5.6cm}@{}}" + BS + "toprule",
        BS + "cab{Endpoint} & " + BS + "cab{Éxito} & " + BS + "cab{Error} " + FILA + BS + "midrule" + BS + "endhead",
    ]
    for a, b, c in filas:
        l.append(f"{md(a)} & {md(b)} & {md(c)} {FILA}")
    l.append(BS + "bottomrule" + BS + "end{longtable}}")
    (SALIDA / "anexo-endpoints.tex").write_text("\n".join(l) + "\n", encoding="utf-8")
    return len(filas)


def defectos() -> int:
    patron = re.compile(r"\| (DEF-\d+) \| \[(PAS-\d+)\][^|]*\| (\w+) \| (P\d) \| ([^|]*) \| ([^|]*) \|.*"
                        r"\| (Cerrado[^|]*|Abierto[^|]*|Corregido[^|]*) \|")
    filas = []
    for linea in io.open(RAIZ / "docs" / "entrega-final" / "testing.md", encoding="utf-8"):
        m = patron.match(linea)
        if m:
            filas.append((m.group(1), m.group(2), m.group(3), m.group(5).strip(), m.group(6).strip(),
                          m.group(7).strip()))
    l = [
        BS + "section{Registro de defectos}" + BS + "label{anx:defectos}",
        "El detalle (pasos, esperado y obtenido, evidencia y causa raíz) está en " + BS + "cod{docs/defectos.md} y en "
        "cada issue " + BS + "cod{Bug} de Linear. Escala de severidad: Bloqueante, Crítica, Mayor y Menor.",
        "{" + BS + "footnotesize" + BS + "setlength{" + BS + "tabcolsep}{4pt}",
        BS + "begin{longtable}{@{}p{1.3cm}p{1.2cm}p{1.2cm}p{1.8cm}>{" + BS + "raggedright" + BS
        + "arraybackslash}p{7.2cm}p{1.9cm}@{}}" + BS + "toprule",
        BS + "cab{Id} & " + BS + "cab{Linear} & " + BS + "cab{Sev.} & " + BS + "cab{HU} & " + BS + "cab{Defecto} & "
        + BS + "cab{Estado} " + FILA + BS + "midrule" + BS + "endhead",
    ]
    for d in filas:
        l.append(" & ".join([d[0], d[1], md(d[2]), md(d[3]), md(d[4]), md(d[5])]) + " " + FILA)
    l.append(BS + "bottomrule" + BS + "end{longtable}}")
    (SALIDA / "anexo-defectos.tex").write_text("\n".join(l) + "\n", encoding="utf-8")
    return len(filas)


if __name__ == "__main__":
    print(endpoints(), "endpoints;", defectos(), "defectos")
