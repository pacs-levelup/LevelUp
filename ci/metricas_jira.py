#!/usr/bin/env python3
"""PACS-142 · Métricas de proceso y de proyecto leídas de Jira (versión corregida del script de la Líder de Métricas).

No crea ni modifica nada en Jira: solo LEE y deja el resultado en un JSON que el pipeline
agrega a metricas.json, para que la página de estado lo muestre en tiempo real.

Proceso
  - Defectos registrados: total, por prioridad (campo Prioridad), por origen y abiertos/cerrados.
  - Densidad de la inspección = hallazgos / KLOC inspeccionadas. Se informan DOS cifras que no deben mezclarse:
      · histórica: 26 registros C-01..C-26 (incluye C-26, que es una observación, no un defecto);
      · posterior a la reclasificación: defectos con etiqueta inspeccion-codigo en Jira (25 en la versión final).
  - ERE de la inspección = hallazgos / horas registradas en las tareas de inspección (también en las dos versiones).
Proyecto
  - Avance = tareas finalizadas / tareas totales (sin contar defectos).
  - Horas registradas en el proyecto (worklogs de Jira).

Variables: JIRA_BASE_URL, JIRA_EMAIL, JIRA_API_TOKEN (secretos de GitHub).
Opcionales: JIRA_PROJECT_KEY=PACS, INSPECTED_LOC=2087, INSPECTION_RECORDS_HISTORICAL=26, INSPECTION_KEYS=PACS-114,...
Sin credenciales escribe {"conectado": false} y termina sin error.
"""
import base64, json, os, sys, urllib.error, urllib.request

SALIDA = sys.argv[1] if len(sys.argv) > 1 else "reportes/metricas_jira.json"
BASE = os.getenv("JIRA_BASE_URL", "").rstrip("/")
EMAIL = os.getenv("JIRA_EMAIL", "")
TOKEN = os.getenv("JIRA_API_TOKEN", "")
PROJECT = os.getenv("JIRA_PROJECT_KEY", "PACS")
LOC = int(os.getenv("INSPECTED_LOC", "2087"))  # LOC netas inspeccionadas (Informe de Inspección, PACS-144); antes 1033 por error
REGISTROS_HISTORICOS = int(os.getenv("INSPECTION_RECORDS_HISTORICAL", "26"))  # C-01..C-26 (incluye la observación C-26)
INSPECCION = os.getenv("INSPECTION_KEYS",
                       "PACS-114,PACS-115,PACS-116,PACS-117,PACS-118,PACS-119,PACS-120,PACS-121,PACS-122,PACS-124")
ORDEN_PRIORIDAD = ["Highest", "High", "Medium", "Low", "Lowest"]


def escribir(datos):
    os.makedirs(os.path.dirname(os.path.abspath(SALIDA)), exist_ok=True)
    with open(SALIDA, "w", encoding="utf-8") as f:
        json.dump(datos, f, ensure_ascii=False, indent=2)
    print(json.dumps(datos, ensure_ascii=False)[:600])


def buscar(jql, campos):
    """Todas las incidencias de un JQL (con paginación)."""
    auth = base64.b64encode(f"{EMAIL}:{TOKEN}".encode()).decode()
    out, token = [], None
    while True:
        cuerpo = {"jql": jql, "maxResults": 100, "fields": campos}
        if token:
            cuerpo["nextPageToken"] = token
        req = urllib.request.Request(BASE + "/rest/api/3/search/jql", data=json.dumps(cuerpo).encode(),
                                     headers={"Authorization": "Basic " + auth, "Accept": "application/json",
                                              "Content-Type": "application/json"}, method="POST")
        with urllib.request.urlopen(req, timeout=30) as r:
            datos = json.loads(r.read())
        out += datos.get("issues", [])
        token = datos.get("nextPageToken")
        if not token or datos.get("isLast", True):
            return out


def hecho(issue):
    return (issue["fields"].get("status") or {}).get("statusCategory", {}).get("key") == "done"


def horas(issues):
    return round(sum((i["fields"].get("timespent") or 0) for i in issues) / 3600, 1)


def main():
    if not (BASE and EMAIL and TOKEN):
        escribir({"conectado": False, "motivo": "Faltan los secretos JIRA_BASE_URL, JIRA_EMAIL y JIRA_API_TOKEN en GitHub."})
        return
    try:
        campos = ["priority", "status", "labels", "timespent"]
        defectos = buscar(f'project = "{PROJECT}" AND labels = "defecto"', campos)
        todas = buscar(f'project = "{PROJECT}"', campos)
        insp_tareas = buscar(f"key in ({INSPECCION})", ["timespent"])
    except (urllib.error.URLError, urllib.error.HTTPError, TimeoutError) as e:
        escribir({"conectado": False, "motivo": f"No se pudo leer Jira ({e.__class__.__name__})."})
        return

    por_prioridad = {p: 0 for p in ORDEN_PRIORIDAD}
    for d in defectos:
        p = (d["fields"].get("priority") or {}).get("name", "Sin prioridad")
        por_prioridad[p] = por_prioridad.get(p, 0) + 1
    de_inspeccion = [d for d in defectos if "inspeccion-codigo" in d["fields"].get("labels", [])]
    de_pruebas = [d for d in defectos if "hallazgo-pruebas" in d["fields"].get("labels", [])]
    h_insp = horas(insp_tareas)
    tareas = [i for i in todas if "defecto" not in i["fields"].get("labels", [])]
    finalizadas = sum(1 for t in tareas if hecho(t))

    escribir({
        "conectado": True,
        "proceso": {
            "defectos_total": len(defectos),
            "defectos_abiertos": sum(1 for d in defectos if not hecho(d)),
            "defectos_por_prioridad": {k: v for k, v in por_prioridad.items() if v},
            "defectos_inspeccion": len(de_inspeccion),
            "defectos_pruebas": len(de_pruebas),
            "kloc_inspeccionadas": round(LOC / 1000, 3),
            "registros_historicos_inspeccion": REGISTROS_HISTORICOS,
            "densidad_historica_registros_kloc": round(REGISTROS_HISTORICOS / (LOC / 1000), 2) if LOC else None,
            "densidad_inspeccion": round(len(de_inspeccion) / (LOC / 1000), 2) if LOC else None,
            "horas_inspeccion": h_insp,
            "ere_historico_registros_h": round(REGISTROS_HISTORICOS / h_insp, 3) if h_insp else None,
            "ere_inspeccion": round(len(de_inspeccion) / h_insp, 3) if h_insp else None,
        },
        "proyecto": {
            "tareas_total": len(tareas),
            "tareas_finalizadas": finalizadas,
            "avance": round(100 * finalizadas / len(tareas), 1) if tareas else None,
            "horas_registradas": horas(todas),
        },
        "pendientes": "ICPU e IC% quedan a cargo de la Líder de Métricas (requieren el instrumento IEPU validado).",
        "fuente": f"Jira, proyecto {PROJECT} (solo lectura)",
    })


if __name__ == "__main__":
    main()
