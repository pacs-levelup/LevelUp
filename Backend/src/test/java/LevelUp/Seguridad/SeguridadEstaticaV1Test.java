package LevelUp.Seguridad;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Verificaciones estaticas ligadas a defectos del Informe de Inspeccion (C-01, C-12, C-13). Tras PACS-140 y PACS-168 (Paola), ES-037 y ES-038 pasan a ser regresion.
 * Leen el codigo fuente con la ruta relativa src/main/java (Maven corre desde Backend/).
 * BORRADOR sujeto a la puerta P1 (PACS-133).
 */
class SeguridadEstaticaV1Test {

    private static final Path FUENTES = Paths.get("src", "main", "java");
    private static final String SECRETO_PUBLICADO = "h4of9WjK4wB8I3bY7X9pZ6vT5u2s1q0g+H4oF9wJk4w=";

    @Test @Tag("confirmacion")
    @DisplayName("ES-027 el secreto de JwtService no es el literal publicado en el codigo [C-01, WT-H02]")
    void es027_secretoJwtNoEsLiteral() {
        Object actual = ReflectionTestUtils.getField(JwtService.class, "SECRET_KEY");
        assertNotEquals(SECRETO_PUBLICADO, actual,
                "SECRET_KEY sigue siendo el literal publicado en el repositorio");
    }

    @Test @Tag("confirmacion")
    @DisplayName("ES-038 el codigo fuente no contiene rutas absolutas de maquina (/Users/...) [C-12, WT-H03]")
    void es038_sinRutasAbsolutas() throws IOException {
        List<String> infractores;
        try (Stream<Path> s = Files.walk(FUENTES)) {
            infractores = s.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> contiene(p, "/Users/"))
                    .map(Path::toString).sorted().collect(Collectors.toList());
        }
        assertTrue(infractores.isEmpty(), "Rutas absolutas en: " + infractores);
    }

    @Test @Tag("confirmacion")
    @DisplayName("ES-037 Data/usuarios.json solo versiona cuentas de prueba (convencion .prueba@, PACS-168) [C-13]")
    void es037_usuariosJsonSoloCuentasDePrueba() throws IOException {
        Path datos = FUENTES.resolve(Paths.get("LevelUp", "Data", "usuarios.json"));
        if (!Files.exists(datos)) return;                       // archivo retirado del repo: cumple
        Matcher m = Pattern.compile("\"correo\"\\s*:\\s*\"([^\"]+)\"").matcher(Files.readString(datos));
        List<String> reales = new java.util.ArrayList<>();
        while (m.find()) {
            if (!m.group(1).contains(".prueba@")) reales.add(m.group(1));
        }
        assertTrue(reales.isEmpty(), "Cuentas que no siguen la convencion de prueba: " + reales);
    }

    private static boolean contiene(Path p, String texto) {
        try { return Files.readString(p).contains(texto); }
        catch (IOException e) { return false; }
    }
}
