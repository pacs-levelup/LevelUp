package LevelUp.Modelo;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Pruebas unitarias de las clases de modelo (patron AAA).
 * Req: pendiente de enlazar con IDs del ERS/Jira (ver tabla de casos).
 */
class ModelosTest {

    private Carrito carrito;

    @BeforeEach
    void setUp() {
        carrito = new Carrito("cliente@correo.com");
    }

    // ---------- Carrito ----------

    @Test
    void carrito_nuevo_iniciaVacioConTotalCero() {
        // Arrange: carrito creado en setUp
        // Act
        carrito.calcularTotal();
        // Assert
        assertTrue(carrito.getItems().isEmpty());
        assertEquals(0.0, carrito.getTotal(), 0.0001);
    }

    @ParameterizedTest
    @CsvSource({
        "1, 100.0, 100.0",
        "3, 50.5, 151.5",
        "0, 999.0, 0.0"
    })
    void calcularTotal_unItem_multiplicaPrecioPorCantidad(int cantidad, double precio, double esperado) {
        // Arrange
        carrito.getItems().add(new ItemCarrito("p1", "iPhone 16", cantidad, precio));
        // Act
        carrito.calcularTotal();
        // Assert
        assertEquals(esperado, carrito.getTotal(), 0.0001);
    }

    @Test
    void calcularTotal_variosItems_sumaTodos() {
        // Arrange
        carrito.getItems().add(new ItemCarrito("p1", "iPhone 16", 2, 800.0));
        carrito.getItems().add(new ItemCarrito("p2", "AirPods", 1, 150.0));
        // Act
        carrito.calcularTotal();
        // Assert
        assertEquals(1750.0, carrito.getTotal(), 0.0001);
    }

    @Test
    void calcularTotal_tras_quitarItem_seRecalcula() {
        // Arrange
        carrito.getItems().add(new ItemCarrito("p1", "iPhone 16", 1, 800.0));
        carrito.getItems().add(new ItemCarrito("p2", "AirPods", 1, 150.0));
        carrito.calcularTotal();
        // Act
        carrito.getItems().removeIf(i -> i.getProductoId().equals("p1"));
        carrito.calcularTotal();
        // Assert
        assertEquals(150.0, carrito.getTotal(), 0.0001);
    }

    // ---------- Venta ----------

    @Test
    void venta_nueva_generaIdUnicoYFechaIso() {
        // Arrange
        List<ItemVenta> items = List.of(new ItemVenta("p1", "iPhone 16", 1, 800.0));
        // Act
        Venta v1 = new Venta("cliente@correo.com", items, 800.0);
        Venta v2 = new Venta("cliente@correo.com", items, 800.0);
        // Assert
        assertNotNull(v1.getId());
        assertNotEquals(v1.getId(), v2.getId());
        assertDoesNotThrow(() -> Instant.parse(v1.getFecha()));
        assertEquals(800.0, v1.getTotalVenta(), 0.0001);
        assertEquals("cliente@correo.com", v1.getCorreoUsuario());
    }

    // ---------- Producto ----------

    @Test
    void producto_nuevo_generaIdUnico() {
        // Arrange / Act
        Producto a = new Producto("iPhone", "iPhone 16", "Pro", List.of("Negro"),
                List.of("128GB"), "Dual SIM", 999.0, 10, "img.png");
        Producto b = new Producto("iPhone", "iPhone 16", "Pro", List.of("Negro"),
                List.of("128GB"), "Dual SIM", 999.0, 10, "img.png");
        // Assert
        assertNotNull(a.getId());
        assertNotEquals(a.getId(), b.getId());
        assertEquals(10, a.getCantidad());
    }

    // ---------- Usuario ----------

    @DisplayName("ES-020 · usuario_constructor_noGuardaLaClaveEnTextoPlano")
    @Test
    void usuario_constructor_noGuardaLaClaveEnTextoPlano() {
        // Arrange / Act
        Usuario u = new Usuario("a@b.com", "Secreta123", "user", "Ana", "Perez", "0414", "Caracas");
        // Assert
        assertNotEquals("Secreta123", u.getClave());
        assertTrue(u.getClave().startsWith("$2"), "se espera un hash BCrypt");
    }

    @DisplayName("ES-022 · verificarClave_claveCorrecta_devuelveTrue")
    @Test
    void verificarClave_claveCorrecta_devuelveTrue() {
        // Arrange
        Usuario u = new Usuario("a@b.com", "Secreta123", "user", "Ana", "Perez", "0414", "Caracas");
        // Act / Assert
        assertTrue(u.verificarClave("Secreta123"));
    }

    @DisplayName("ES-022 · verificarClave_claveIncorrecta_devuelveFalse")
    @Test
    void verificarClave_claveIncorrecta_devuelveFalse() {
        Usuario u = new Usuario("a@b.com", "Secreta123", "user", "Ana", "Perez", "0414", "Caracas");
        assertFalse(u.verificarClave("otra"));
    }

    @DisplayName("ES-022 · verificarClave_candidataNula_devuelveFalse")
    @Test
    void verificarClave_candidataNula_devuelveFalse() {
        Usuario u = new Usuario("a@b.com", "Secreta123", "user", "Ana", "Perez", "0414", "Caracas");
        assertFalse(u.verificarClave(null));
    }

    @DisplayName("ES-022 · verificarClave_hashMalformado_devuelveFalseSinLanzar")
    @Test
    void verificarClave_hashMalformado_devuelveFalseSinLanzar() {
        // Arrange
        Usuario u = new Usuario();
        u.setClave("esto-no-es-un-hash");
        // Act / Assert
        assertFalse(u.verificarClave("cualquiera"));
    }

    @DisplayName("ES-021 · setClavePlana_mismaClaveDosVeces_generaHashesDistintos")
    @Test
    void setClavePlana_mismaClaveDosVeces_generaHashesDistintos() {
        // Arrange
        Usuario u1 = new Usuario("a@b.com", "Secreta123", "user", "Ana", "Perez", "0414", "Caracas");
        Usuario u2 = new Usuario("c@d.com", "Secreta123", "user", "Luis", "Gomez", "0412", "Caracas");
        // Assert (salt distinto por usuario)
        assertNotEquals(u1.getClave(), u2.getClave());
    }
}
