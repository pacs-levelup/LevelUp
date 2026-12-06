package LevelUp.Controlador;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import LevelUp.AccesoJSON.AcessoUsuarioJSON;
import LevelUp.Modelo.Usuario;
import LevelUp.Seguridad.JwtService;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Pruebas de UsuarioControlador (HU1 Crear Perfil del ERS v1.3 y RNF 2.2.1 Confidencialidad).
 * Los casos marcados "CANDIDATO A DEFECTO" parten de una regla del ERS que, segun la
 * lectura del codigo, no se valida hoy. Si fallan al ejecutarse, se registran en Jira.
 */
class UsuarioControladorTest {

    private UsuarioControlador controlador;
    private AcessoUsuarioJSON acceso;
    private JwtService jwt;
    private List<Usuario> usuarios;

    @BeforeEach
    void setUp() {
        controlador = new UsuarioControlador();
        acceso = mock(AcessoUsuarioJSON.class);
        jwt = mock(JwtService.class);
        ReflectionTestUtils.setField(controlador, "Acesso", acceso);
        ReflectionTestUtils.setField(controlador, "jwtService", jwt);

        usuarios = new ArrayList<>();
        usuarios.add(new Usuario("ana@est.ucab.edu.ve", "Abcdef1!", "user",
                "Ana", "Perez", "0414", "Caracas"));
        usuarios.add(new Usuario("admin@ucab.edu.ve", "Admin123!", "admin",
                "Admin", "Root", "0412", "Caracas"));
        when(acceso.leerUsuarios()).thenReturn(usuarios);
    }

    private Authentication auth(String correo, String rol) {
        Authentication a = mock(Authentication.class);
        when(a.getName()).thenReturn(correo);
        doReturn(List.of(new SimpleGrantedAuthority("ROLE_" + rol))).when(a).getAuthorities();
        return a;
    }

    private UsuarioControlador.UsuarioRegistroDTO registro(String correo, String clave) {
        return new UsuarioControlador.UsuarioRegistroDTO(correo, clave, "user",
                "Luis", "Gomez", "0416", "Valencia");
    }

    // ---------- login ----------

    @DisplayName("ES-032 · login_credencialesCorrectas_devuelve200ConToken")
    @Test
    void login_credencialesCorrectas_devuelve200ConToken() {
        when(jwt.generarToken(any())).thenReturn("token-falso");
        ResponseEntity<UsuarioControlador.LoginResponseDTO> r =
                controlador.login(new UsuarioControlador.LoginDTO("ana@est.ucab.edu.ve", "Abcdef1!"));
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals("token-falso", r.getBody().token());
        assertEquals("user", r.getBody().usuario().rol());
    }

    @DisplayName("ES-033 · login_claveIncorrecta_devuelve401")
    @Test
    void login_claveIncorrecta_devuelve401() {
        ResponseEntity<UsuarioControlador.LoginResponseDTO> r =
                controlador.login(new UsuarioControlador.LoginDTO("ana@est.ucab.edu.ve", "mala"));
        assertEquals(HttpStatus.UNAUTHORIZED, r.getStatusCode());
    }

    @DisplayName("ES-033 · login_correoInexistente_devuelve401")
    @Test
    void login_correoInexistente_devuelve401() {
        ResponseEntity<UsuarioControlador.LoginResponseDTO> r =
                controlador.login(new UsuarioControlador.LoginDTO("nadie@ucab.edu.ve", "x"));
        assertEquals(HttpStatus.UNAUTHORIZED, r.getStatusCode());
    }

    @DisplayName("ES-033 · login_correoNuloOVacio_devuelve401")
    @Test
    void login_correoNuloOVacio_devuelve401() {
        ResponseEntity<UsuarioControlador.LoginResponseDTO> r =
                controlador.login(new UsuarioControlador.LoginDTO("", "x"));
        assertEquals(HttpStatus.UNAUTHORIZED, r.getStatusCode());
    }

    // ---------- HU1 crear perfil ----------

    @DisplayName("ES-002, ES-004, ES-011 · crearUsuario_datosValidos_devuelve201YGuarda")
    @Test
    void crearUsuario_datosValidos_devuelve201YGuarda() {
        ResponseEntity<UsuarioControlador.UsuarioResponseDTO> r =
                controlador.crearUsuario(registro("luis@est.ucab.edu.ve", "Abcdef1!"));
        assertEquals(HttpStatus.CREATED, r.getStatusCode());
        assertEquals("luis@est.ucab.edu.ve", r.getBody().correo());
        verify(acceso).guardarUsuarios(usuarios);
    }

    @DisplayName("ES-015, ES-016 · crearUsuario_correoDuplicadoSinImportarMayusculas_devuelve409")
    @Test
    void crearUsuario_correoDuplicadoSinImportarMayusculas_devuelve409() {
        // HU1: "Ningun correo podra estar registrado mas de una vez"
        ResponseEntity<UsuarioControlador.UsuarioResponseDTO> r =
                controlador.crearUsuario(registro("ANA@est.ucab.edu.ve", "Abcdef1!"));
        assertEquals(HttpStatus.CONFLICT, r.getStatusCode());
        verify(acceso, never()).guardarUsuarios(any());
    }

    @DisplayName("ES-020 · crearUsuario_claveSeGuardaComoHashBcrypt")
    @Test
    void crearUsuario_claveSeGuardaComoHashBcrypt() {
        // RNF 2.2.1 Confidencialidad
        controlador.crearUsuario(registro("luis@est.ucab.edu.ve", "Abcdef1!"));
        Usuario guardado = usuarios.get(usuarios.size() - 1);
        assertNotEquals("Abcdef1!", guardado.getClave());
        assertTrue(guardado.getClave().startsWith("$2"));
    }

    /** CANDIDATO A DEFECTO. HU1: "Ningun correo externo a la UCAB podra ser registrado". */
    @DisplayName("ES-012 · crearUsuario_correoNoUcab_noDebeCrearse")
    @ParameterizedTest
    @ValueSource(strings = {"luis@gmail.com", "luis@ucab.com", "luis@hotmail.com"})
    void crearUsuario_correoNoUcab_noDebeCrearse(String correo) {
        ResponseEntity<UsuarioControlador.UsuarioResponseDTO> r =
                controlador.crearUsuario(registro(correo, "Abcdef1!"));
        assertNotEquals(HttpStatus.CREATED, r.getStatusCode());
    }

    /** CANDIDATO A DEFECTO. HU1: contrasena con 8 caracteres, una mayuscula y un simbolo. */
    @DisplayName("ES-001, ES-005, ES-006, ES-008 · crearUsuario_claveQueIncumpleReglas_noDebeCrearse")
    @ParameterizedTest
    @ValueSource(strings = {"abcdef1!", "Abcdefg1", "Ab1!", ""})
    void crearUsuario_claveQueIncumpleReglas_noDebeCrearse(String clave) {
        ResponseEntity<UsuarioControlador.UsuarioResponseDTO> r =
                controlador.crearUsuario(registro("luis@est.ucab.edu.ve", clave));
        assertNotEquals(HttpStatus.CREATED, r.getStatusCode());
    }

    // ---------- consultar ----------

    @DisplayName("ES-024 · getUsuarios_noExponeLaClave")
    @Test
    void getUsuarios_noExponeLaClave() {
        List<UsuarioControlador.UsuarioResponseDTO> lista = controlador.getUsuarios();
        assertEquals(2, lista.size());
        // El DTO publico no tiene campo de clave; se comprueba por nombre de componentes.
        for (var c : UsuarioControlador.UsuarioResponseDTO.class.getRecordComponents()) {
            assertNotEquals("clave", c.getName());
        }
    }

    @Test
    void getUsuarioPorCorreo_inexistente_devuelve404() {
        assertEquals(HttpStatus.NOT_FOUND, controlador.getUsuarioPorCorreo("x@y.com").getStatusCode());
    }

    // ---------- actualizar ----------

    @Test
    void actualizar_usuarioEditaSuPerfil_devuelve200() {
        var dto = new UsuarioControlador.UsuarioActualizarDTO(null, null, "Ana M.", null, null, null);
        var r = controlador.actualizarUsuario("ana@est.ucab.edu.ve", dto, auth("ana@est.ucab.edu.ve", "user"));
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals("Ana M.", r.getBody().nombre());
    }

    @Test
    void actualizar_usuarioIntentaCambiarSuRol_devuelve403() {
        var dto = new UsuarioControlador.UsuarioActualizarDTO("admin", null, null, null, null, null);
        var r = controlador.actualizarUsuario("ana@est.ucab.edu.ve", dto, auth("ana@est.ucab.edu.ve", "user"));
        assertEquals(HttpStatus.FORBIDDEN, r.getStatusCode());
        assertEquals("user", usuarios.get(0).getRol());
    }

    @Test
    void actualizar_usuarioEditaAOtro_devuelve403() {
        var dto = new UsuarioControlador.UsuarioActualizarDTO(null, null, "Hack", null, null, null);
        var r = controlador.actualizarUsuario("admin@ucab.edu.ve", dto, auth("ana@est.ucab.edu.ve", "user"));
        assertEquals(HttpStatus.FORBIDDEN, r.getStatusCode());
    }

    @Test
    void actualizar_adminCambiaRolDeOtro_devuelve200() {
        var dto = new UsuarioControlador.UsuarioActualizarDTO("admin", null, null, null, null, null);
        var r = controlador.actualizarUsuario("ana@est.ucab.edu.ve", dto, auth("admin@ucab.edu.ve", "admin"));
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals("admin", r.getBody().rol());
    }

    @Test
    void actualizar_usuarioInexistente_devuelve404() {
        var dto = new UsuarioControlador.UsuarioActualizarDTO(null, null, "X", null, null, null);
        var r = controlador.actualizarUsuario("nadie@ucab.edu.ve", dto, auth("admin@ucab.edu.ve", "admin"));
        assertEquals(HttpStatus.NOT_FOUND, r.getStatusCode());
    }

    @DisplayName("ES-023 · actualizar_cambioDeClave_guardaNuevoHash")
    @Test
    void actualizar_cambioDeClave_guardaNuevoHash() {
        String hashAnterior = usuarios.get(0).getClave();
        var dto = new UsuarioControlador.UsuarioActualizarDTO(null, "Nueva123!", null, null, null, null);
        controlador.actualizarUsuario("ana@est.ucab.edu.ve", dto, auth("ana@est.ucab.edu.ve", "user"));
        assertNotEquals(hashAnterior, usuarios.get(0).getClave());
        assertTrue(usuarios.get(0).verificarClave("Nueva123!"));
    }

    // ---------- eliminar ----------

    @Test
    void eliminar_usuarioSeElimina_devuelve204() {
        var r = controlador.eliminarUsuario("ana@est.ucab.edu.ve", auth("ana@est.ucab.edu.ve", "user"));
        assertEquals(HttpStatus.NO_CONTENT, r.getStatusCode());
        assertEquals(1, usuarios.size());
    }

    @Test
    void eliminar_usuarioIntentaBorrarAOtro_devuelve403() {
        var r = controlador.eliminarUsuario("admin@ucab.edu.ve", auth("ana@est.ucab.edu.ve", "user"));
        assertEquals(HttpStatus.FORBIDDEN, r.getStatusCode());
        assertEquals(2, usuarios.size());
    }

    @Test
    void eliminar_adminBorraACualquiera_devuelve204() {
        var r = controlador.eliminarUsuario("ana@est.ucab.edu.ve", auth("admin@ucab.edu.ve", "admin"));
        assertEquals(HttpStatus.NO_CONTENT, r.getStatusCode());
    }

    @Test
    void eliminar_inexistenteComoAdmin_devuelve404() {
        var r = controlador.eliminarUsuario("nadie@ucab.edu.ve", auth("admin@ucab.edu.ve", "admin"));
        assertEquals(HttpStatus.NOT_FOUND, r.getStatusCode());
    }
}
