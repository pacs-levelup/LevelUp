package LevelUp.Controlador;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import LevelUp.AccesoJSON.AcessoUsuarioJSON;
import LevelUp.Modelo.Usuario;
import LevelUp.Seguridad.JwtService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Pruebas v1 de UsuarioControlador, derivadas de la tabla de especificaciones (hipercubo).
 * Cada prueba cita su ID ES. Tipo: "confirmacion" (ligada a un defecto del informe de
 * inspeccion o a un candidato) o "regresion".
 * Criterios del acta P1 (PACS-170): clave de al menos 8 caracteres con una mayuscula y un
 * simbolo; dominio ucab.edu.ve o subdominio, comparando el dominio completo; rechazo 400 por
 * validacion y 409 por duplicado.
 */
class UsuarioControladorV1Test {

    private UsuarioControlador controlador;
    private AcessoUsuarioJSON acceso;
    private List<Usuario> usuarios;

    @BeforeEach
    void setUp() {
        controlador = new UsuarioControlador();
        acceso = mock(AcessoUsuarioJSON.class);
        ReflectionTestUtils.setField(controlador, "Acesso", acceso);
        ReflectionTestUtils.setField(controlador, "jwtService", mock(JwtService.class));
        usuarios = new ArrayList<>();
        usuarios.add(new Usuario("ana@est.ucab.edu.ve", "Abcdef1!", "user",
                "Ana", "Perez", "0414", "Caracas"));
        when(acceso.leerUsuarios()).thenReturn(usuarios);
    }

    private UsuarioControlador.UsuarioRegistroDTO reg(String correo, String clave) {
        return new UsuarioControlador.UsuarioRegistroDTO(correo, clave, "user",
                "Luis", "Gomez", "0416", "Valencia");
    }

    private void assertRechazado400(ResponseEntity<?> r) {
        assertEquals(HttpStatus.BAD_REQUEST, r.getStatusCode(),
                "Acta P1: el rechazo por validacion debe ser 400 y respondio " + r.getStatusCode());
    }

    private void assertRechazado(ResponseEntity<?> r) {
        assertNotEquals(HttpStatus.CREATED, r.getStatusCode(),
                "El backend debia rechazar el registro y respondio " + r.getStatusCode());
    }

    @Test @Tag("confirmacion")
    @DisplayName("ES-001 clave de 7 caracteres (limite inferior) se rechaza [C-03]")
    void es001_clave7Caracteres() {
        assertRechazado400(controlador.crearUsuario(reg("luis@est.ucab.edu.ve", "Abcde1!")));
    }

    @Test @Tag("regresion")
    @DisplayName("ES-003 clave de 9 caracteres con mayuscula y simbolo se acepta (minimo 8, acta P1)")
    void es003_clave9Caracteres() {
        assertEquals(HttpStatus.CREATED,
                controlador.crearUsuario(reg("luis@est.ucab.edu.ve", "Abcdefg1!")).getStatusCode());
    }

    @Test @Tag("confirmacion")
    @DisplayName("ES-007 clave de 8 sin mayuscula ni simbolo se rechaza (tabla de decision R4) [C-03]")
    void es007_sinMayusculaNiSimbolo() {
        assertRechazado400(controlador.crearUsuario(reg("luis@est.ucab.edu.ve", "abcdefg1")));
    }

    @Test @Tag("confirmacion")
    @DisplayName("ES-009 clave nula: respuesta controlada, sin excepcion [por verificar: robustez]")
    void es009_claveNula() {
        ResponseEntity<?>[] r = new ResponseEntity<?>[1];
        assertDoesNotThrow(() -> { r[0] = controlador.crearUsuario(reg("luis@est.ucab.edu.ve", null)); });
        assertRechazado(r[0]);
    }

    @Test @Tag("regresion")
    @DisplayName("ES-010 correo @ucab.edu.ve se acepta")
    void es010_correoUcabSinSubdominio() {
        assertEquals(HttpStatus.CREATED,
                controlador.crearUsuario(reg("nuevo@ucab.edu.ve", "Abcdef1!")).getStatusCode());
    }

    @Test @Tag("confirmacion")
    @DisplayName("ES-013 dominio enganoso a@ucab.edu.ve.evil.com se rechaza [C-03]")
    void es013_dominioEngano() {
        assertRechazado400(controlador.crearUsuario(reg("a@ucab.edu.ve.evil.com", "Abcdef1!")));
    }

    @Test @Tag("confirmacion")
    @DisplayName("ES-013b a@evilucab.edu.ve se rechaza: el dominio completo no es ucab.edu.ve ni subdominio (acta P1) [C-03]")
    void es013b_prefijoEngano() {
        assertRechazado400(controlador.crearUsuario(reg("a@evilucab.edu.ve", "Abcdef1!")));
    }

    @ParameterizedTest @Tag("confirmacion")
    @ValueSource(strings = {"sinarroba.ucab.edu.ve", "a@@ucab.edu.ve", "@ucab.edu.ve"})
    @DisplayName("ES-014 sintaxis de correo invalida se rechaza con 400 (acta P1) [C-03]")
    void es014_sintaxisCorreo(String correo) {
        assertRechazado400(controlador.crearUsuario(reg(correo, "Abcdef1!")));
    }

    @Test @Tag("regresion")
    @DisplayName("ES-015 el mismo correo exacto dos veces responde 409")
    void es015_duplicadoExacto() {
        assertEquals(HttpStatus.CONFLICT,
                controlador.crearUsuario(reg("ana@est.ucab.edu.ve", "Abcdef1!")).getStatusCode());
    }

    @Test @Tag("confirmacion")
    @DisplayName("ES-017 nombre vacio se rechaza [C-03]")
    void es017_nombreVacio() {
        var dto = new UsuarioControlador.UsuarioRegistroDTO("luis@est.ucab.edu.ve", "Abcdef1!",
                "user", "", "Gomez", "0416", "Valencia");
        assertRechazado400(controlador.crearUsuario(dto));
    }

    @Test @Tag("confirmacion")
    @DisplayName("ES-018 correo vacio se rechaza [C-03]")
    void es018_correoVacio() {
        assertRechazado400(controlador.crearUsuario(reg("", "Abcdef1!")));
    }

    @Test @Tag("confirmacion")
    @DisplayName("ES-019 un anonimo no puede crearse con rol admin [C-02, WT-H01]")
    void es019_rolAdminDesdeCliente() {
        var dto = new UsuarioControlador.UsuarioRegistroDTO("falso@est.ucab.edu.ve", "Abcdef1!",
                "admin", "Falso", "Admin", "0416", "Valencia");
        ResponseEntity<UsuarioControlador.UsuarioResponseDTO> r = controlador.crearUsuario(dto);
        boolean creoAdmin = r.getStatusCode() == HttpStatus.CREATED
                && r.getBody() != null && "admin".equals(r.getBody().rol());
        assertFalse(creoAdmin, "POST /usuarios (publico) creo un usuario con rol admin");
    }

    @Test @Tag("regresion")
    @DisplayName("ES-024 GET /usuarios no expone clave ni hash bcrypt")
    void es024_noExponeClave() throws Exception {
        String json = new ObjectMapper().writeValueAsString(controlador.getUsuarios());
        assertFalse(json.toLowerCase().contains("clave"), "el JSON incluye un campo de clave");
        assertFalse(json.contains("$2"), "el JSON incluye un hash bcrypt");
    }

    @Test @Tag("regresion")
    @DisplayName("ES-034 login: clave incorrecta y correo inexistente responden igual (no enumera usuarios)")
    void es034_noEnumeraUsuarios() {
        var malaClave = controlador.login(new UsuarioControlador.LoginDTO("ana@est.ucab.edu.ve", "Mala1234!"));
        var noExiste = controlador.login(new UsuarioControlador.LoginDTO("nadie@est.ucab.edu.ve", "Mala1234!"));
        assertEquals(malaClave.getStatusCode(), noExiste.getStatusCode());
        assertEquals(malaClave.getBody(), noExiste.getBody());
    }

    @Test @Tag("confirmacion")
    @DisplayName("ES-035 con usuarios.json ilegible, un registro no debe sobrescribirlo [C-11, WT-H05; oraculo propuesto]")
    void es035_archivoCorruptoNoSeSobrescribe(@TempDir Path dir) throws Exception {
        Path json = dir.resolve("usuarios.json");
        Files.writeString(json, "[ {\"correo\": ");           // JSON truncado
        ReflectionTestUtils.setField(controlador, "Acesso", new AcessoUsuarioJSON(json.toString()));
        ResponseEntity<?> r = controlador.crearUsuario(reg("luis@est.ucab.edu.ve", "Abcdef1!"));
        assertRechazado(r);
    }
}
