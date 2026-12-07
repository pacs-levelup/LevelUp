"""PACS-142 · Métricas de producto por característica y subcaracterística (ISO/IEC 25010).

Cruza el resultado de cada verificación (pruebas JUnit y aserciones de Newman) con la tabla
de especificaciones del Tester (ci/trazabilidad/hipercubo_es.csv), donde cada fila ES-xxx
tiene su característica y subcaracterística. Así se mide, por ejemplo, qué porcentaje de las
verificaciones de Autenticidad pasa.

  cumplimiento (%) = verificaciones que pasan / verificaciones ejecutadas × 100
  filas ES con falla = filas de la tabla con al menos una verificación fallida

Una falla significa que el sistema NO cumple el criterio de la fila (defecto), no que la prueba esté mal.
"""
import csv, glob, json, os, re
import xml.etree.ElementTree as ET

ID_ES = re.compile(r"\bES-(\d{3})[a-z]?\b")
ID_IT = re.compile(r"\bIT-ES-(\d{3})[a-z]?\b")
ID_CP = re.compile(r"\bCP-SEG-(\d{2})[a-z]?\b")


def _tabla(csv_path):
    with open(csv_path, encoding="utf-8") as f:
        return {r["es"]: r for r in csv.DictReader(f)}


def _metodo_a_es(raiz_tests):
    """{(Clase, metodo): {ES-xxx,...}} leyendo @DisplayName de las fuentes de prueba."""
    mapa = {}
    for f in glob.glob(os.path.join(raiz_tests, "**", "*.java"), recursive=True):
        clase = os.path.splitext(os.path.basename(f))[0]
        lineas = open(f, encoding="utf-8").read().splitlines()
        for i, l in enumerate(lineas):
            if not re.match(r"\s*@(Test|ParameterizedTest)\b", l):
                continue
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
            ids = {"ES-" + x for x in ID_ES.findall(nombre)}
            if ids:
                mapa[(clase, metodo)] = ids
    return mapa


def _cp_a_es(tabla):
    """{CP-SEG-xx: {ES-xxx}} según la columna Newman de la tabla."""
    mapa = {}
    for es, fila in tabla.items():
        for n in ID_CP.findall(fila.get("newman", "")):
            mapa.setdefault("CP-SEG-" + n, set()).add(es)
    return mapa


def calcular(carpeta_surefire, raiz_tests, archivos_newman, csv_path):
    if not os.path.exists(csv_path):
        return None
    tabla = _tabla(csv_path)
    verif = []  # (id de la verificación, ES, pasa); una verificación puede cubrir varias filas ES

    # Pruebas unitarias (Surefire)
    m2es = _metodo_a_es(raiz_tests)
    for archivo in glob.glob(os.path.join(carpeta_surefire, "TEST-*.xml")):
        for caso in ET.parse(archivo).getroot().iter("testcase"):
            if caso.find("skipped") is not None:
                continue
            clase = caso.get("classname", "").split(".")[-1]
            nombre = caso.get("name", "")
            ids = {"ES-" + x for x in ID_ES.findall(nombre)}
            if not ids:
                m = re.match(r"([A-Za-z_]\w*)", nombre)
                ids = m2es.get((clase, m.group(1) if m else ""), set())
            pasa = caso.find("failure") is None and caso.find("error") is None
            vid = f"ut:{clase}:{nombre}"
            for es in ids:
                verif.append((vid, es, pasa))

    # Newman: cada aserción cuenta como una verificación
    cp2es = _cp_a_es(tabla)
    for archivo in [x for x in (archivos_newman or "").split(",") if x and os.path.exists(x)]:
        try:
            run = json.load(open(archivo, encoding="utf-8"))["run"]
        except Exception:
            continue
        for n_ex, ex in enumerate(run.get("executions", [])):
            nombre = ex.get("item", {}).get("name", "")
            ids = {"ES-" + x for x in ID_IT.findall(nombre)}
            for cp in ("CP-SEG-" + x for x in ID_CP.findall(nombre)):
                ids |= cp2es.get(cp, set())
            for n_a, a in enumerate(ex.get("assertions", [])):
                vid = f"api:{os.path.basename(archivo)}:{n_ex}:{n_a}"
                for es in ids:
                    verif.append((vid, es, a.get("error") is None))

    # Agregación por subcaracterística (cada verificación cuenta una sola vez por subcaracterística)
    grupos = {}
    for es, fila in tabla.items():
        k = (fila["caracteristica"], fila["subcaracteristica"])
        g = grupos.setdefault(k, {"caracteristica": k[0], "subcaracteristica": k[1], "filas_es": 0,
                                  "_v": {}, "filas_con_falla": set(), "filas_sin_ejecutar": set()})
        g["filas_es"] += 1
        propias = [v for v in verif if v[1] == es]
        if not propias:
            g["filas_sin_ejecutar"].add(es)
        for vid, _, pasa in propias:
            g["_v"][vid] = pasa
            if not pasa:
                g["filas_con_falla"].add(es)
    for g in grupos.values():
        v = g.pop("_v")
        g["verificaciones"], g["pasan"] = len(v), sum(1 for x in v.values() if x)
        g["fallan"] = g["verificaciones"] - g["pasan"]

    filas = []
    for g in sorted(grupos.values(), key=lambda x: (x["caracteristica"] != "Seguridad", x["caracteristica"], -x["filas_es"])):
        g["cumplimiento"] = round(100 * g["pasan"] / g["verificaciones"], 1) if g["verificaciones"] else None
        g["filas_con_falla"] = sorted(g["filas_con_falla"])
        g["filas_sin_ejecutar"] = sorted(g["filas_sin_ejecutar"])
        filas.append(g)
    tot_v = sum(g["verificaciones"] for g in filas)
    tot_p = sum(g["pasan"] for g in filas)
    return {
        "por_subcaracteristica": filas,
        "total": {"filas_es": len(tabla), "verificaciones": tot_v, "pasan": tot_p, "fallan": tot_v - tot_p,
                  "cumplimiento": round(100 * tot_p / tot_v, 1) if tot_v else None},
        "fuente": "Tabla de especificaciones ES (hipercubo v2) × resultados de JUnit y Newman de esta ejecución",
    }
