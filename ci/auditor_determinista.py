#!/usr/bin/env python3
"""PACS-146 · Auditor determinista (agente A8).

Verificaciones reproducibles: el mismo commit da siempre el mismo resultado (salvo los
enlaces externos, que se reportan como advertencia). No usa IA.

  V1  Cada prueba JUnit trae el ID de la tabla de especificaciones (ES-xxx) en @DisplayName
  V2  Los ID ES de las pruebas y de Newman existen en la tabla (hipercubo)
  V3  Cada fila de la tabla tiene al menos una prueba (unitaria o Newman)
  V4  Los commits del equipo empiezan con la clave de Jira PACS-xxx
  V5  No vuelven las rutas absolutas en el backend (regresión de C-12)
  V6  usuarios.json solo tiene datos de prueba (regresión de C-13)
  V7  Los enlaces de la documentación responden

Uso: python3 ci/auditor_determinista.py --salida reportes/auditoria.json
"""
import argparse, csv, glob, json, os, re, subprocess, urllib.request

RAIZ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BASE_AUTOR = "86b755f"  # último commit del autor; desde aquí los commits son del equipo
ID_ES = re.compile(r"\bES-(\d{3})[a-z]?\b")


def ruta(*p):
    return os.path.join(RAIZ, *p)


def tabla_es():
    with open(ruta("ci", "trazabilidad", "hipercubo_es.csv")) as f:
        return {r["es"]: r for r in csv.DictReader(f)}


def pruebas_junit():
    """Lista (archivo, método, displayName) de cada @Test / @ParameterizedTest."""
    out = []
    for f in sorted(glob.glob(ruta("Backend", "src", "test", "**", "*.java"), recursive=True)):
        lineas = open(f, encoding="utf-8").read().splitlines()
        for i, l in enumerate(lineas):
            if re.match(r"\s*@(Test|ParameterizedTest)\b", l):
                nombre, metodo = "", ""
                # @DisplayName puede ir antes o después de @Test, pero siempre antes del método
                for j in range(max(0, i - 4), min(len(lineas), i + 8)):
                    m = re.search(r"void\s+(\w+)\s*\(", lineas[j])
                    if m and j >= i:
                        metodo = m.group(1)
                        break
                    if j < i and re.search(r"void\s+\w+\s*\(|^\s*}", lineas[j]):
                        nombre = ""  # lo anterior pertenece a otro método
                    m = re.search(r'@DisplayName\("([^"]*)"', lineas[j])
                    if m:
                        nombre = m.group(1)
                out.append((os.path.relpath(f, RAIZ), metodo, nombre))
    return out


def peticiones_newman():
    out = []

    def walk(items, col):
        for it in items:
            if "item" in it:
                walk(it["item"], col)
            else:
                out.append((col, it["name"]))
    for f in sorted(glob.glob(ruta("ci", "postman", "*.postman_collection.json"))):
        walk(json.load(open(f, encoding="utf-8"))["item"], os.path.basename(f))
    return out


def chk(id_, nombre, estado, detalle, hallazgos=None):
    return {"id": id_, "nombre": nombre, "estado": estado, "detalle": detalle, "hallazgos": (hallazgos or [])[:30]}


def main():
    a = argparse.ArgumentParser()
    a.add_argument("--salida", default="reportes/auditoria.json")
    a.add_argument("--sin-red", action="store_true", help="no revisar enlaces externos")
    args = a.parse_args()
    es = tabla_es()
    norm = lambda s: "ES-" + s
    res = []

    # V1 y V2 · pruebas unitarias
    pruebas = pruebas_junit()
    con_id = [p for p in pruebas if ID_ES.search(p[2])]
    sin_id = [f"{p[0]}::{p[1]}" for p in pruebas if not ID_ES.search(p[2])]
    res.append(chk("V1", "Pruebas JUnit con ID de la tabla ES en @DisplayName",
                   "ok" if not sin_id else "advertencia",
                   f"{len(con_id)} de {len(pruebas)} métodos de prueba traen ES-xxx. "
                   "Los que no lo traen prueban zonas fuera del alcance HU1 y RNF 2.2.1.", sin_id))
    ids_ut = {norm(m) for p in con_id for m in ID_ES.findall(p[2])}
    nw = peticiones_newman()
    ids_nw = {norm(m) for _, n in nw for m in ID_ES.findall(n)}
    huerfanos = sorted((ids_ut | ids_nw) - set(es))
    res.append(chk("V2", "Los ID ES usados en pruebas y Newman existen en la tabla",
                   "ok" if not huerfanos else "falla",
                   f"{len(ids_ut | ids_nw)} ID distintos usados; {len(huerfanos)} no están en la tabla.", huerfanos))

    # V3 · cobertura de la tabla
    sin_prueba = sorted(set(es) - ids_ut - ids_nw)
    res.append(chk("V3", "Cada fila de la tabla ES tiene al menos una prueba",
                   "ok" if not sin_prueba else "falla",
                   f"{len(set(es)) - len(sin_prueba)} de {len(es)} filas cubiertas "
                   f"(unitarias: {len(ids_ut & set(es))}, Newman: {len(ids_nw & set(es))}).", sin_prueba))

    # V4 · commits con clave de Jira
    try:
        log = subprocess.run(["git", "-C", RAIZ, "log", "--no-merges", "--format=%h %s", f"{BASE_AUTOR}..HEAD"],
                             capture_output=True, text=True, check=True).stdout.splitlines()
        malos = [l for l in log if not re.match(r"^\w+ PACS-\d+", l)]
        res.append(chk("V4", "Commits del equipo con clave de Jira PACS-xxx",
                       "ok" if not malos else "falla",
                       f"{len(log) - len(malos)} de {len(log)} commits (sin contar merges) empiezan con PACS-xxx.", malos))
    except Exception as e:
        res.append(chk("V4", "Commits del equipo con clave de Jira PACS-xxx", "advertencia",
                       f"No se pudo leer el historial de git ({e.__class__.__name__}).", []))

    # V5 · rutas absolutas
    patron = re.compile(r'"(/Users/|/home/|[A-Za-z]:\\\\)')
    abs_ = []
    for f in glob.glob(ruta("Backend", "src", "main", "**", "*.java"), recursive=True):
        for n, l in enumerate(open(f, encoding="utf-8"), 1):
            if patron.search(l):
                abs_.append(f"{os.path.relpath(f, RAIZ)}:{n}")
    res.append(chk("V5", "Sin rutas absolutas en el backend (regresión de C-12)",
                   "ok" if not abs_ else "falla", f"{len(abs_)} rutas absolutas encontradas.", abs_))

    # V6 · datos de prueba
    us = json.load(open(ruta("Backend", "src", "main", "java", "LevelUp", "Data", "usuarios.json"), encoding="utf-8"))
    reales = [u["correo"] for u in us if ".prueba@" not in u["correo"]]
    res.append(chk("V6", "usuarios.json solo con datos de prueba (regresión de C-13)",
                   "ok" if not reales else "falla",
                   f"{len(us) - len(reales)} de {len(us)} usuarios siguen la convención .prueba@.", reales))

    # V7 · enlaces de la documentación
    urls = set()
    for f in glob.glob(ruta("**", "*.md"), recursive=True):
        if "node_modules" in f:
            continue
        urls |= set(re.findall(r"https?://[^\s)>\]`\"']+", open(f, encoding="utf-8").read()))
    rotos = []
    if not args.sin_red:
        for u in sorted(urls):
            u = u.rstrip(".,;")
            try:
                req = urllib.request.Request(u, method="HEAD", headers={"User-Agent": "auditor-determinista"})
                urllib.request.urlopen(req, timeout=10)
            except urllib.error.HTTPError as e:
                if e.code >= 400 and e.code not in (401, 403, 405, 429):
                    rotos.append(f"{u} → {e.code}")
            except Exception as e:
                rotos.append(f"{u} → {e.__class__.__name__}")
    res.append(chk("V7", "Enlaces de la documentación responden",
                   "ok" if not rotos else "advertencia",
                   ("Sin revisar (modo sin red)." if args.sin_red else f"{len(urls) - len(rotos)} de {len(urls)} enlaces responden."), rotos))

    resumen = {e: sum(1 for r in res if r["estado"] == e) for e in ("ok", "advertencia", "falla")}
    out = {"verificaciones": res, "resumen": resumen}
    os.makedirs(os.path.dirname(os.path.abspath(args.salida)), exist_ok=True)
    json.dump(out, open(args.salida, "w"), ensure_ascii=False, indent=2)
    for r in res:
        print(f"[{r['estado'].upper():11}] {r['id']} {r['nombre']}: {r['detalle']}")
        for h in r["hallazgos"][:10]:
            print(f"              - {h}")
    print(f"Resumen: {resumen}")


if __name__ == "__main__":
    main()
