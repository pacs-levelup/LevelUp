package LevelUp.Configuracion;

import java.nio.file.Paths;

/**
 * PACS-140 (defecto C-12): ubica los archivos JSON sin rutas absolutas.
 *
 * Orden de búsqueda de la carpeta de datos:
 *   1. Propiedad del sistema  -Dlevelup.data.dir=/ruta/a/Data
 *   2. Variable de entorno    LEVELUP_DATA_DIR=/ruta/a/Data
 *   3. Valor por defecto      src/main/java/LevelUp/Data (relativo a la carpeta Backend)
 *
 * Así el backend corre en cualquier equipo y en el pipeline de CI.
 */
public final class RutasDatos {

    public static final String PROPIEDAD = "levelup.data.dir";
    public static final String VARIABLE_ENTORNO = "LEVELUP_DATA_DIR";
    public static final String CARPETA_POR_DEFECTO = "src/main/java/LevelUp/Data";

    private RutasDatos() {
    }

    public static String carpeta() {
        String desdePropiedad = System.getProperty(PROPIEDAD);
        if (desdePropiedad != null && !desdePropiedad.isBlank()) {
            return desdePropiedad;
        }
        String desdeEntorno = System.getenv(VARIABLE_ENTORNO);
        if (desdeEntorno != null && !desdeEntorno.isBlank()) {
            return desdeEntorno;
        }
        return CARPETA_POR_DEFECTO;
    }

    public static String archivo(String nombre) {
        return Paths.get(carpeta(), nombre).toString();
    }
}
