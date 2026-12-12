
import json
import sys
from pathlib import Path
from datetime import datetime, timezone

from openpyxl import load_workbook


ROOT = Path(__file__).resolve().parents[1]

EXCEL = Path(sys.argv[1]) if len(sys.argv) > 1 else (
    ROOT / "IEPU_LEVELUP_PACS148_v1.3.xlsx"
)

if not EXCEL.is_absolute():
    EXCEL = ROOT / EXCEL

OUTPUT = ROOT / "ci" / "dashboard" / "icpu.json"

DIMENSIONS = [
    ("A", "Trazabilidad", ["A-01", "A-02", "A-03"]),
    ("B", "Pertinencia", ["B-01", "B-02", "B-03"]),
    ("C", "Cobertura", ["C-01", "C-02", "C-03"]),
    ("D", "Definición y ejecución (unitarias)", ["D-01", "D-02", "D-03"]),
    ("E", "Integración (Newman/CI)", ["E-01", "E-02", "E-03"]),
    ("F", "Evidencia y defectos", ["F-01", "F-02", "F-03"]),
]


def filled(value):
    return value is not None and str(value).strip() != ""


def counta(ws, column, start, end):
    return sum(
        1 for r in range(start, end + 1)
        if filled(ws[f"{column}{r}"].value)
    )


def ratio(a, b, label):
    if b == 0:
        raise ValueError(f"{label}: denominador cero")
    return float(a) / float(b)


def verdict(score, high, medium):
    if score >= high * 100:
        return "Aprobado"
    if score >= medium * 100:
        return "Aprobado con Observaciones"
    return "Rechazado"


def main():
    if not EXCEL.exists():
        raise FileNotFoundError(f"No se encontró el Excel: {EXCEL}")

    wb = load_workbook(EXCEL, data_only=False)

    try:
        iepu = wb["IEPU"]
        ci = wb["Datos CI"]
        specs = wb["Especificaciones"]
        changes = wb["Cambios v2"]
        params = wb["Parámetros"]

        high = float(params["B2"].value)
        medium = float(params["B3"].value)

        if not (0 <= medium <= high <= 1):
            raise ValueError("Los umbrales del Excel no son válidos.")

        start, end = 2, 39
        total = counta(specs, "A", start, end)

        if total == 0:
            raise ValueError("No hay especificaciones para evaluar.")

        measures = {}

        # A - Trazabilidad
        measures["A-01"] = ratio(
            counta(specs, "F", start, end), total, "A-01"
        )

        measures["A-02"] = ratio(
            counta(specs, "I", start, end), total, "A-02"
        )

        measures["A-03"] = ratio(
            float(ci["B24"].value) - float(ci["B25"].value),
            float(ci["B24"].value),
            "A-03"
        )

        # B - Pertinencia
        measures["B-01"] = ratio(
            sum(
                1 for r in range(start, end + 1)
                if str(specs[f"K{r}"].value).strip() == "Sí"
            ),
            total,
            "B-01"
        )

        measures["B-02"] = ratio(
            counta(specs, "L", start, end), total, "B-02"
        )

        security = [
            r for r in range(start, end + 1)
            if str(specs[f"C{r}"].value).strip() == "Seguridad"
        ]

        security_unit = [
            r for r in security
            if str(specs[f"D{r}"].value).strip() == "Unitaria"
        ]

        measures["B-03"] = ratio(
            len(security_unit), len(security), "B-03"
        )

        # C - Cobertura
        measures["C-01"] = ratio(
            ci["B26"].value, ci["B27"].value, "C-01"
        )

        measures["C-02"] = float(ci["B8"].value) / 100
        measures["C-03"] = float(ci["B9"].value) / 100

        # D - Definición y ejecución
        d01 = sum(
            1 for r in range(start, end + 1)
            if filled(specs[f"M{r}"].value)
            and filled(specs[f"N{r}"].value)
        )

        measures["D-01"] = ratio(d01, total, "D-01")

        measures["D-02"] = ratio(
            ci["B22"].value, ci["B23"].value, "D-02"
        )

        # D-03: valoración manual del instrumento
        d03 = int(iepu["F16"].value)

        if d03 not in (0, 1, 2):
            raise ValueError(
                "La puntuación manual D-03 debe ser 0, 1 o 2."
            )

        # E - Integración
        measures["E-01"] = ratio(
            ci["B14"].value, ci["B13"].value, "E-01"
        )

        measures["E-02"] = ratio(
            ci["B29"].value, ci["B27"].value, "E-02"
        )

        measures["E-03"] = ratio(
            counta(ci, "B", 65, 78),
            counta(ci, "A", 65, 78),
            "E-03"
        )

        # F - Evidencia y defectos
        p_values = [
            specs[f"P{r}"].value
            for r in range(start, end + 1)
        ]

        p_valid = [
            v for v in p_values
            if filled(v)
            and str(v).strip() not in ("—", "–", "-")
        ]

        p_pending = [
            v for v in p_valid
            if isinstance(v, str)
            and v.strip().startswith("Por verificar")
        ]

        measures["F-01"] = ratio(
            len(p_valid) - len(p_pending),
            len(p_valid),
            "F-01"
        )

        change_start, change_end = 2, 33

        change_total = counta(
            changes, "B", change_start, change_end
        )

        complete_changes = sum(
            1 for r in range(change_start, change_end + 1)
            if filled(changes[f"C{r}"].value)
            and filled(changes[f"D{r}"].value)
            and filled(changes[f"E{r}"].value)
        )

        measures["F-02"] = ratio(
            complete_changes, change_total, "F-02"
        )

        measures["F-03"] = ratio(
            ci["B36"].value, ci["B38"].value, "F-03"
        )

        # Evaluación individual de los 18 indicadores
        item_results = {}

        for dimension_id, name, ids in DIMENSIONS:
            for item_id in ids:

                if item_id == "D-03":
                    points = d03
                    measure = None
                    evaluation = "Manual"

                else:
                    measure = measures[item_id]

                    points = (
                        2 if measure >= high
                        else 1 if measure >= medium
                        else 0
                    )

                    evaluation = "Calculado"

                item_results[item_id] = {
                    "id": item_id,
                    "medida": (
                        round(measure, 6)
                        if measure is not None else None
                    ),
                    "medida_porcentaje": (
                        round(measure * 100, 2)
                        if measure is not None else None
                    ),
                    "puntos": points,
                    "puntos_maximos": 2,
                    "evaluacion": evaluation
                }

        # Evaluación por dimensiones
        dimensiones = []
        global_points = 0
        global_items = 0

        for dimension_id, name, ids in DIMENSIONS:

            points = sum(
                item_results[i]["puntos"] for i in ids
            )

            evaluable = len(ids)

            score = points / (2 * evaluable) * 100

            dimensiones.append({
                "id": dimension_id,
                "nombre": name,
                "items_evaluables": evaluable,
                "puntos": points,
                "icpu": round(score, 2),
                "items": [
                    item_results[i] for i in ids
                ]
            })

            global_points += points
            global_items += evaluable

        # Resultado global
        global_score = (
            global_points / (2 * global_items) * 100
        )

        global_verdict = verdict(
            global_score, high, medium
        )

        # JSON adaptado a la estructura que consume index.html
        result = {
            "fuente": EXCEL.name,
            "generado": datetime.now(
                timezone.utc
            ).isoformat(),

            "estado": (
                "Provisional: D-03 y umbrales pendientes de validación"
            ),

            "umbrales": {
                "aprobado": high * 100,
                "observaciones": medium * 100
            },

            "dimensiones": dimensiones,

            "global": {
                "items_evaluables": global_items,
                "puntos": global_points,
                "icpu": round(global_score, 2),
                "dictamen": global_verdict
            }
        }

        # Guardar JSON en UTF-8
        OUTPUT.parent.mkdir(
            parents=True,
            exist_ok=True
        )

        OUTPUT.write_text(
            json.dumps(
                result,
                ensure_ascii=False,
                indent=2
            ),
            encoding="utf-8"
        )

        print(f"\nJSON generado: {OUTPUT}\n")

        for dimension in dimensiones:
            print(
                f"{dimension['id']} - "
                f"{dimension['nombre']}: "
                f"{dimension['puntos']}/"
                f"{2 * dimension['items_evaluables']} "
                f"({dimension['icpu']}%)"
            )

        print(
            f"\nICPU GLOBAL: "
            f"{global_points}/{2 * global_items} "
            f"({global_score:.2f}%) - "
            f"{global_verdict}"
        )

    finally:
        wb.close()


if __name__ == "__main__":
    main()
