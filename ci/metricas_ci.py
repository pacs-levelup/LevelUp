"""PACS-139 / PACS-142: convierte los reportes de pruebas en metricas.json para el dashboard.

Lee los XML de Surefire, el CSV de JaCoCo y el JSON de Newman (PACS-138), y escribe:
  sitio/metricas.json   -> estado de la última ejecución del pipeline
  sitio/historial.json  -> últimas 50 ejecuciones (para ver la tendencia)
"""
import argparse, csv, glob, json, os, sys, urllib.request
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import metricas_producto
import xml.etree.ElementTree as ET
from datetime import datetime, timezone


def leer_surefire(carpeta):
    total = fallos = errores = omitidas = 0
    fallidas = []
    for archivo in glob.glob(os.path.join(carpeta, "TEST-*.xml")):
        raiz = ET.parse(archivo).getroot()
        total += int(raiz.get("tests", 0))
        fallos += int(raiz.get("failures", 0))
        errores += int(raiz.get("errors", 0))
        omitidas += int(raiz.get("skipped", 0))
        for caso in raiz.iter("testcase"):
            problema = caso.find("failure")
            if problema is None:
                problema = caso.find("error")
            if problema is not None:
                fallidas.append({
                    "clase": caso.get("classname", "").split(".")[-1],
                    "prueba": caso.get("name", ""),
                    "tipo": problema.tag,
                    "mensaje": (problema.get("message") or "")[:200],
                })
    return {"total": total, "pasaron": total - fallos - errores - omitidas, "fallaron": fallos,
            "errores": errores, "omitidas": omitidas}, fallidas


def leer_jacoco(archivo):
    if not os.path.exists(archivo):
        return None
    sumas = {"INSTRUCTION_MISSED": 0, "INSTRUCTION_COVERED": 0, "BRANCH_MISSED": 0, "BRANCH_COVERED": 0}
    with open(archivo, newline="") as f:
        for fila in csv.DictReader(f):
            for k in sumas:
                sumas[k] += int(fila[k])
    pct = lambda c, m: round(100 * c / (c + m), 1) if (c + m) else 0.0
    return {"instrucciones": pct(sumas["INSTRUCTION_COVERED"], sumas["INSTRUCTION_MISSED"]),
            "ramas": pct(sumas["BRANCH_COVERED"], sumas["BRANCH_MISSED"])}


def leer_newman(archivos):
    """Resumen de las pruebas de API (Newman), sumando todas las colecciones.
    archivos: rutas separadas por coma. None si no se ejecutó ninguna."""
    tot = {"peticiones": 0, "aserciones": 0, "fallaron": 0, "colecciones": [], "fallidas": []}
    for archivo in [x for x in (archivos or "").split(",") if x]:
        if not os.path.exists(archivo):
            continue
        try:
            with open(archivo) as f:
                run = json.load(f)
        except Exception:
            continue
        nombre = run.get("collection", {}).get("info", {}).get("name", os.path.basename(archivo))
        etiqueta = "Integración" if "integracion" in archivo.lower() else "Seguridad"
        run = run["run"]
        st = run.get("stats", {})
        asr, req = st.get("assertions", {}), st.get("requests", {})
        a_tot, a_mal = asr.get("total", 0), asr.get("failed", 0)
        tot["peticiones"] += req.get("total", 0)
        tot["aserciones"] += a_tot
        tot["fallaron"] += a_mal
        tot["colecciones"].append({"nombre": etiqueta, "peticiones": req.get("total", 0),
                                   "aserciones": a_tot, "fallaron": a_mal})
        for fa in run.get("failures", []):
            err, src = fa.get("error", {}), fa.get("source", {})
            tot["fallidas"].append({
                "coleccion": etiqueta,
                "peticion": src.get("name", ""),
                "asercion": err.get("test") or err.get("name", ""),
                "mensaje": (err.get("message") or "")[:200],
            })
    if not tot["colecciones"]:
        return None
    tot["pasaron"] = tot["aserciones"] - tot["fallaron"]
    tot["fallidas"] = tot["fallidas"][:60]
    return tot


def leer_auditoria(archivo):
    """Resultado del auditor determinista (PACS-146). None si no se ejecutó."""
    if not archivo or not os.path.exists(archivo):
        return None
    try:
        with open(archivo) as f:
            return json.load(f)
    except Exception:
        return None


def historial_anterior(pages_url):
    if not pages_url:
        return []
    try:
        with urllib.request.urlopen(pages_url.rstrip("/") + "/historial.json", timeout=10) as r:
            return json.load(r)
    except Exception:
        return []


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--backend", default="Backend")
    p.add_argument("--newman", default="")
    p.add_argument("--auditoria", default="")
    p.add_argument("--tabla", default="ci/trazabilidad/hipercubo_es.csv")
    p.add_argument("--jira", default="")
    p.add_argument("--salida", default="sitio")
    a = p.parse_args()

    pruebas, fallidas = leer_surefire(os.path.join(a.backend, "target", "surefire-reports"))
    cobertura = leer_jacoco(os.path.join(a.backend, "target", "site", "jacoco", "jacoco.csv"))
    problemas = pruebas["fallaron"] + pruebas["errores"]
    metricas = {
        "fecha": datetime.now(timezone.utc).isoformat(timespec="seconds"),
        "commit": os.environ.get("GITHUB_SHA", "")[:7],
        "rama": os.environ.get("GITHUB_REF_NAME", ""),
        "autor": os.environ.get("GITHUB_ACTOR", ""),
        "ejecucion": os.environ.get("RUN_URL", ""),
        "estado": "fallo" if problemas or not pruebas["total"] else "ok",
        "pruebas": pruebas,
        "tasa_fallos": round(100 * problemas / pruebas["total"], 1) if pruebas["total"] else None,
        "cobertura": cobertura,
        "fallidas": fallidas[:30],
        # Informativo: no cambia "estado" (ese lo deciden las pruebas unitarias).
        "api": leer_newman(a.newman),
        # PACS-146: resultado del auditor determinista (informativo).
        "auditoria": leer_auditoria(a.auditoria),
        # PACS-142: métricas de producto por subcaracterística (25010) y de proceso/proyecto (Jira).
        "producto": metricas_producto.calcular(os.path.join(a.backend, "target", "surefire-reports"),
                                               os.path.join(a.backend, "src", "test", "java"), a.newman, a.tabla),
        "gestion": leer_auditoria(a.jira),
    }

    os.makedirs(a.salida, exist_ok=True)
    with open(os.path.join(a.salida, "metricas.json"), "w") as f:
        json.dump(metricas, f, ensure_ascii=False, indent=2)
    resumen = {k: metricas[k] for k in ("fecha", "commit", "rama", "estado", "tasa_fallos", "cobertura")}
    resumen["pruebas"] = pruebas
    if metricas["api"]:
        resumen["api"] = {k: metricas["api"][k] for k in ("aserciones", "fallaron")}
    historial = (historial_anterior(os.environ.get("PAGES_URL")) + [resumen])[-50:]
    with open(os.path.join(a.salida, "historial.json"), "w") as f:
        json.dump(historial, f, ensure_ascii=False, indent=2)

    print(json.dumps(resumen, ensure_ascii=False))
    if metricas["producto"]:
        for g in metricas["producto"]["por_subcaracteristica"]:
            print(f"  {g['caracteristica']} / {g['subcaracteristica']}: {g['pasan']}/{g['verificaciones']} "
                  f"({g['cumplimiento']} %) filas con falla: {', '.join(g['filas_con_falla']) or '-'}")
        print(f"  Total producto: {metricas['producto']['total']}")
    salida_gh = os.environ.get("GITHUB_OUTPUT")
    if salida_gh:
        with open(salida_gh, "a") as f:
            f.write(f"fallos={problemas}\n")


if __name__ == "__main__":
    main()
