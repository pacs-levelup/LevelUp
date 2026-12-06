"""PACS-139 / PACS-142: convierte los reportes de pruebas en metricas.json para el dashboard.

Lee los XML de Surefire y el CSV de JaCoCo, y escribe:
  sitio/metricas.json   -> estado de la última ejecución del pipeline
  sitio/historial.json  -> últimas 50 ejecuciones (para ver la tendencia)
"""
import argparse, csv, glob, json, os, urllib.request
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
    }

    os.makedirs(a.salida, exist_ok=True)
    with open(os.path.join(a.salida, "metricas.json"), "w") as f:
        json.dump(metricas, f, ensure_ascii=False, indent=2)
    resumen = {k: metricas[k] for k in ("fecha", "commit", "rama", "estado", "tasa_fallos", "cobertura")}
    resumen["pruebas"] = pruebas
    historial = (historial_anterior(os.environ.get("PAGES_URL")) + [resumen])[-50:]
    with open(os.path.join(a.salida, "historial.json"), "w") as f:
        json.dump(historial, f, ensure_ascii=False, indent=2)

    print(json.dumps(resumen, ensure_ascii=False))
    salida_gh = os.environ.get("GITHUB_OUTPUT")
    if salida_gh:
        with open(salida_gh, "a") as f:
            f.write(f"fallos={problemas}\n")


if __name__ == "__main__":
    main()
