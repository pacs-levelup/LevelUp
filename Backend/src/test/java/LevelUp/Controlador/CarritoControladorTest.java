package LevelUp.Controlador;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import LevelUp.AccesoJSON.AcessoCarritoJSON;
import LevelUp.AccesoJSON.AcessoProductoJSON;
import LevelUp.AccesoJSON.AcessoVentaJSON;
import LevelUp.Modelo.Carrito;
import LevelUp.Modelo.ItemCarrito;
import LevelUp.Modelo.Producto;
import LevelUp.Modelo.Venta;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Pruebas unitarias de CarritoControlador con acceso a datos simulado (mocks).
 * El controlador crea sus accesos JSON en el constructor con rutas fijas; aqui se
 * reemplazan por mocks via reflexion, asi no se toca ningun archivo real.
 * Req: pendiente de enlazar con IDs del ERS/Jira (ver tabla de casos).
 */
class CarritoControladorTest {

    private static final String CORREO = "cliente@correo.com";

    private CarritoControlador controlador;
    private AcessoCarritoJSON accesoCarrito;
    private AcessoProductoJSON accesoProducto;
    private AcessoVentaJSON accesoVenta;
    private Authentication auth;
    private List<Carrito> carritos;
    private List<Producto> productos;

    @BeforeEach
    void setUp() {
        controlador = new CarritoControlador();
        accesoCarrito = mock(AcessoCarritoJSON.class);
        accesoProducto = mock(AcessoProductoJSON.class);
        accesoVenta = mock(AcessoVentaJSON.class);
        ReflectionTestUtils.setField(controlador, "AcessoCarrito", accesoCarrito);
        ReflectionTestUtils.setField(controlador, "AcessoProducto", accesoProducto);
        ReflectionTestUtils.setField(controlador, "AcessoVenta", accesoVenta);

        auth = mock(Authentication.class);
        when(auth.getName()).thenReturn(CORREO);

        carritos = new ArrayList<>();
        productos = new ArrayList<>();
        Producto p = new Producto("iPhone", "iPhone 16", "Pro", List.of("Negro"),
                List.of("128GB"), "Dual SIM", 100.0, 5, "img.png");
        p.setId("p1");
        productos.add(p);

        when(accesoCarrito.leerCarritos()).thenReturn(carritos);
        when(accesoProducto.leerProductos()).thenReturn(productos);
        when(accesoVenta.leerVentas()).thenReturn(new ArrayList<>());
    }

    // ---------- POST /carrito ----------

    @Test
    void agregarItem_productoInexistente_devuelve404() {
        // Act
        ResponseEntity<Carrito> r = controlador.agregarItem(auth,
                new CarritoControlador.AgregarItemDTO("no-existe", 1));
        // Assert
        assertEquals(HttpStatus.NOT_FOUND, r.getStatusCode());
        verify(accesoCarrito, never()).guardarCarritos(any());
    }

    @Test
    void agregarItem_stockInsuficiente_devuelve409() {
        // Act (stock = 5)
        ResponseEntity<Carrito> r = controlador.agregarItem(auth,
                new CarritoControlador.AgregarItemDTO("p1", 6));
        // Assert
        assertEquals(HttpStatus.CONFLICT, r.getStatusCode());
        verify(accesoCarrito, never()).guardarCarritos(any());
    }

    @Test
    void agregarItem_productoNuevo_creaItemYCalculaTotal() {
        // Act
        ResponseEntity<Carrito> r = controlador.agregarItem(auth,
                new CarritoControlador.AgregarItemDTO("p1", 2));
        // Assert
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals(1, r.getBody().getItems().size());
        assertEquals(2, r.getBody().getItems().get(0).getCantidad());
        assertEquals(200.0, r.getBody().getTotal(), 0.0001);
        verify(accesoCarrito).guardarCarritos(carritos);
    }

    @Test
    void agregarItem_productoYaEnCarrito_acumulaCantidad() {
        // Arrange
        // HU3 del ERS: al anadir un producto ya existente "aumentara (en 1)" la cantidad, sin duplicarlo.
        // Se prueba con cantidad 1 para no depender de la ambiguedad del ERS con cantidades mayores.
        controlador.agregarItem(auth, new CarritoControlador.AgregarItemDTO("p1", 1));
        // Act
        ResponseEntity<Carrito> r = controlador.agregarItem(auth,
                new CarritoControlador.AgregarItemDTO("p1", 1));
        // Assert
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals(1, r.getBody().getItems().size());
        assertEquals(2, r.getBody().getItems().get(0).getCantidad());
    }

    @Test
    void agregarItem_acumuladoSuperaStock_devuelve409() {
        // Arrange
        controlador.agregarItem(auth, new CarritoControlador.AgregarItemDTO("p1", 4));
        // Act (4 + 2 > stock 5)
        ResponseEntity<Carrito> r = controlador.agregarItem(auth,
                new CarritoControlador.AgregarItemDTO("p1", 2));
        // Assert
        assertEquals(HttpStatus.CONFLICT, r.getStatusCode());
    }

    /**
     * HIPOTESIS DE DEFECTO (confirmar al ejecutar): leyendo el codigo, una cantidad
     * negativa pasa la validacion de stock (stock < -3 es falso) y se agregaria con
     * total negativo. Esperado correcto: rechazar (no 200). Si falla, registrar defecto.
     */
    @Test
    void agregarItem_cantidadNegativa_noDebeAceptarse() {
        // Act
        ResponseEntity<Carrito> r = controlador.agregarItem(auth,
                new CarritoControlador.AgregarItemDTO("p1", -3));
        // Assert
        assertNotEquals(HttpStatus.OK, r.getStatusCode());
    }

    /** Misma hipotesis para cantidad cero. */
    @Test
    void agregarItem_cantidadCero_noDebeAceptarse() {
        ResponseEntity<Carrito> r = controlador.agregarItem(auth,
                new CarritoControlador.AgregarItemDTO("p1", 0));
        assertNotEquals(HttpStatus.OK, r.getStatusCode());
    }

    // ---------- DELETE /carrito/{id} ----------

    @Test
    void eliminarItem_itemInexistente_devuelve404() {
        ResponseEntity<Carrito> r = controlador.eliminarItem(auth, "p1");
        assertEquals(HttpStatus.NOT_FOUND, r.getStatusCode());
    }

    @Test
    void eliminarItem_itemExistente_loQuitaYRecalcula() {
        // Arrange
        controlador.agregarItem(auth, new CarritoControlador.AgregarItemDTO("p1", 2));
        // Act
        ResponseEntity<Carrito> r = controlador.eliminarItem(auth, "p1");
        // Assert
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertTrue(r.getBody().getItems().isEmpty());
        assertEquals(0.0, r.getBody().getTotal(), 0.0001);
    }

    // ---------- POST /carrito/facturar ----------

    @Test
    void facturar_sinCarrito_devuelve400() {
        ResponseEntity<Venta> r = controlador.facturarCarrito(auth);
        assertEquals(HttpStatus.BAD_REQUEST, r.getStatusCode());
    }

    @Test
    void facturar_carritoValido_creaVentaDescuentaStockYVaciaCarrito() {
        // Arrange
        controlador.agregarItem(auth, new CarritoControlador.AgregarItemDTO("p1", 2));
        // Act
        ResponseEntity<Venta> r = controlador.facturarCarrito(auth);
        // Assert
        assertEquals(HttpStatus.CREATED, r.getStatusCode());
        assertEquals(200.0, r.getBody().getTotalVenta(), 0.0001);
        assertEquals(3, productos.get(0).getCantidad(), "stock 5 - 2");
        assertTrue(carritos.get(0).getItems().isEmpty());
        verify(accesoVenta).guardarVentas(any());
        verify(accesoProducto).guardarProductos(productos);
    }

    @Test
    void facturar_stockCambioDespuesDeAgregar_devuelve409YNoGuardaVenta() {
        // Arrange
        controlador.agregarItem(auth, new CarritoControlador.AgregarItemDTO("p1", 4));
        productos.get(0).setCantidad(1); // otro cliente compro antes
        // Act
        ResponseEntity<Venta> r = controlador.facturarCarrito(auth);
        // Assert
        assertEquals(HttpStatus.CONFLICT, r.getStatusCode());
        verify(accesoVenta, never()).guardarVentas(any());
    }

    @Test
    void facturar_productoYaNoExiste_devuelve404() {
        // Arrange
        controlador.agregarItem(auth, new CarritoControlador.AgregarItemDTO("p1", 1));
        productos.clear();
        // Act
        ResponseEntity<Venta> r = controlador.facturarCarrito(auth);
        // Assert
        assertEquals(HttpStatus.NOT_FOUND, r.getStatusCode());
    }

    // ---------- GET /carrito ----------

    @Test
    void getMiCarrito_usuarioSinCarrito_devuelveCarritoVacio() {
        ResponseEntity<Carrito> r = controlador.getMiCarrito(auth);
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals(CORREO, r.getBody().getCorreoUsuario());
        assertTrue(r.getBody().getItems().isEmpty());
    }
}
