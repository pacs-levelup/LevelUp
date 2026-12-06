# Pruebas de API de Seguridad (PACS-138)

- `LevelUp_Seguridad.postman_collection.json`: casos CP-SEG del documento SQA-CP-LEVELUP-2026-005-SEG.
- `LevelUp_Integracion_ES.postman_collection.json` (Tester): integración de HU1 y RNF 2.2.1 trazable a la tabla ES (acta P1, PACS-170).
- `entorno-ci.json`: entorno que usa el pipeline. El admin y su clave son **datos de prueba ficticios**
  de `Backend/src/main/java/LevelUp/Data/usuarios.json` (PACS-168: se quitaron los datos personales reales).

El pipeline levanta el backend sobre una **copia** de la carpeta Data (variable `LEVELUP_DATA_DIR`),
corre la colección con Newman y publica el resultado en la página de estado.
Las fallas de Newman son informativas: confirman defectos de seguridad ya registrados en Jira
y no ponen el pipeline en rojo (eso lo deciden las pruebas unitarias).

Correr en local, con el backend levantado:

```bash
npx newman run ci/postman/LevelUp_Seguridad.postman_collection.json -e ci/postman/entorno-ci.json
```
