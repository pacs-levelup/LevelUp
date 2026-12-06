package LevelUp.Seguridad;

import static org.junit.jupiter.api.Assertions.*;

import LevelUp.Modelo.Usuario;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.util.Date;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.util.ReflectionTestUtils;

/** Pruebas de JwtService (autenticacion por token; apoya RNF 2.2.1 Seguridad). */
class JwtServiceTest {

    private JwtService jwt;
    private Usuario usuario;

    @BeforeEach
    void setUp() {
        jwt = new JwtService();
        usuario = new Usuario("ana@est.ucab.edu.ve", "Abcdef1!", "user", "Ana", "Perez", "0414", "Caracas");
    }

    private UserDetails detalles(String correo) {
        return User.withUsername(correo).password("x").roles("user").build();
    }

    private boolean valido(String token, UserDetails d) {
        try {
            return jwt.esTokenValido(token, d);
        } catch (JwtException e) {
            return false; // token expirado o alterado cuenta como no valido
        }
    }

    @DisplayName("ES-031 · generarToken_contieneCorreoComoSubject")
    @Test
    void generarToken_contieneCorreoComoSubject() {
        String token = jwt.generarToken(usuario);
        assertEquals("ana@est.ucab.edu.ve", jwt.extraerCorreo(token));
    }

    @DisplayName("ES-031 · generarToken_incluyeElRolComoClaim")
    @Test
    void generarToken_incluyeElRolComoClaim() {
        String token = jwt.generarToken(usuario);
        assertEquals("user", jwt.extraerClaim(token, c -> c.get("rol", String.class)));
    }

    @DisplayName("ES-030 · esTokenValido_mismoUsuario_devuelveTrue")
    @Test
    void esTokenValido_mismoUsuario_devuelveTrue() {
        String token = jwt.generarToken(usuario);
        assertTrue(valido(token, detalles("ana@est.ucab.edu.ve")));
    }

    @DisplayName("ES-030 · esTokenValido_otroUsuario_devuelveFalse")
    @Test
    void esTokenValido_otroUsuario_devuelveFalse() {
        String token = jwt.generarToken(usuario);
        assertFalse(valido(token, detalles("otro@ucab.edu.ve")));
    }

    @DisplayName("ES-028 · esTokenValido_tokenAlterado_noEsValido")
    @Test
    void esTokenValido_tokenAlterado_noEsValido() {
        String token = jwt.generarToken(usuario);
        String alterado = token.substring(0, token.length() - 2) + "xx";
        assertFalse(valido(alterado, detalles("ana@est.ucab.edu.ve")));
    }

    @DisplayName("ES-029 · esTokenValido_tokenExpirado_noEsValido")
    @Test
    void esTokenValido_tokenExpirado_noEsValido() {
        String secreto = (String) ReflectionTestUtils.getField(JwtService.class, "SECRET_KEY");
        String expirado = Jwts.builder()
                .setSubject("ana@est.ucab.edu.ve")
                .setIssuedAt(new Date(System.currentTimeMillis() - 7_200_000))
                .setExpiration(new Date(System.currentTimeMillis() - 3_600_000))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(secreto)), SignatureAlgorithm.HS256)
                .compact();
        assertFalse(valido(expirado, detalles("ana@est.ucab.edu.ve")));
    }

    @DisplayName("ES-031 · extraerCorreo_textoQueNoEsToken_lanzaExcepcion")
    @Test
    void extraerCorreo_textoQueNoEsToken_lanzaExcepcion() {
        assertThrows(JwtException.class, () -> jwt.extraerCorreo("no-es-un-jwt"));
    }
}
