package LevelUp.Seguridad;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import LevelUp.AccesoJSON.AcessoUsuarioJSON;
import LevelUp.Modelo.Usuario;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.util.ReflectionTestUtils;

/** Pruebas de DetallesUsuarioService (carga de usuario para la autenticacion). */
class DetallesUsuarioServiceTest {

    private DetallesUsuarioService servicio;

    @BeforeEach
    void setUp() {
        servicio = new DetallesUsuarioService();
        AcessoUsuarioJSON acceso = mock(AcessoUsuarioJSON.class);
        when(acceso.leerUsuarios()).thenReturn(List.of(
                new Usuario("admin@ucab.edu.ve", "Admin123!", "admin", "Admin", "Root", "0412", "Caracas")));
        ReflectionTestUtils.setField(servicio, "Acesso", acceso);
    }

    @Test
    void loadUserByUsername_existente_devuelveUsuarioConRolPrefijado() {
        UserDetails d = servicio.loadUserByUsername("admin@ucab.edu.ve");
        assertEquals("admin@ucab.edu.ve", d.getUsername());
        assertTrue(d.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_admin")));
    }

    @Test
    void loadUserByUsername_ignoraMayusculas() {
        assertEquals("admin@ucab.edu.ve", servicio.loadUserByUsername("ADMIN@UCAB.EDU.VE").getUsername());
    }

    @Test
    void loadUserByUsername_inexistente_lanzaUsernameNotFound() {
        assertThrows(UsernameNotFoundException.class, () -> servicio.loadUserByUsername("nadie@ucab.edu.ve"));
    }
}
