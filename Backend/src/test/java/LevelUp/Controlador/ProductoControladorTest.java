package LevelUp.Controlador;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import LevelUp.AccesoJSON.AcessoProductoJSON;
import LevelUp.Modelo.Producto;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Pruebas de ProductoControlador (HU2 Crear Producto, ERS v1.3).
 * La restriccion "solo administrador" se aplica en SecurityConfig, no en el controlador,
 * por lo que se cubre en una prueba de seguridad aparte (ver tabla de casos).
 * "CANDIDATO A DEFECTO" = regla del ERS que el codigo no parece validar.
 */
class ProductoControladorTest {

    private ProductoControlador controlador;
    private AcessoProductoJSON acceso;
    private List<Producto> productos;

    @BeforeEach
    void setUp() {
        controlador = new ProductoControlador();
        acceso = mock(AcessoProductoJSON.class);
        ReflectionTestUtils.setField(controlador, "Acesso", acceso);
        productos = new ArrayList<>();
        Producto p = new Producto("iPhone", "iPhone 16", "Pro", List.of("Negro"),
                List.of("128GB"), "Dual SIM", 999.0, 10, "img.png");
        p.setId("p1");
        productos.add(p);
        when(acceso.leerProductos()).thenReturn(productos);
    }

    private ProductoControlador.ProductoCreateDTO dto(String tipo, String serie, String modelo,
                                                      double precio, int cantidad) {
        return new ProductoControlador.ProductoCreateDTO(tipo, serie, modelo, List.of("Blanco"),
                List.of("256GB"), "eSIM", precio, cantidad, "img.png");
    }

    @Test
    void crearProducto_datosCompletos_devuelve201YGuarda() {
        var r = controlador.crearProducto(dto("Mac", "MacBook Air", "M3", 1299.0, 4));
        assertEquals(HttpStatus.CREATED, r.getStatusCode());
        assertNotNull(r.getBody().getId());
        assertEquals(2, productos.size());
        verify(acceso).guardarProductos(productos);
    }

    /** CANDIDATO A DEFECTO. HU2: si un campo esta vacio no se crea el producto. */
    @Test
    void crearProducto_campoVacio_noDebeCrearse() {
        var r = controlador.crearProducto(dto("", "MacBook Air", "M3", 1299.0, 4));
        assertNotEquals(HttpStatus.CREATED, r.getStatusCode());
    }

    /** CANDIDATO A DEFECTO. HU2: tampoco con datos que no cumplan el formato (precio negativo). */
    @Test
    void crearProducto_precioNegativo_noDebeCrearse() {
        var r = controlador.crearProducto(dto("Mac", "MacBook Air", "M3", -5.0, 4));
        assertNotEquals(HttpStatus.CREATED, r.getStatusCode());
    }

    /** CANDIDATO A DEFECTO. HU2: stock negativo no cumple el formato. */
    @Test
    void crearProducto_cantidadNegativa_noDebeCrearse() {
        var r = controlador.crearProducto(dto("Mac", "MacBook Air", "M3", 1299.0, -1));
        assertNotEquals(HttpStatus.CREATED, r.getStatusCode());
    }

    /** CANDIDATO A DEFECTO. HU2: "No es posible crear un producto previamente creado". */
    @Test
    void crearProducto_duplicado_noDebeCrearse() {
        var r = controlador.crearProducto(new ProductoControlador.ProductoCreateDTO(
                "iPhone", "iPhone 16", "Pro", List.of("Negro"), List.of("128GB"),
                "Dual SIM", 999.0, 10, "img.png"));
        assertNotEquals(HttpStatus.CREATED, r.getStatusCode());
    }

    @Test
    void getProductos_devuelveLaLista() {
        assertEquals(1, controlador.getProductos().size());
    }

    @Test
    void getProductoPorId_existente_devuelve200() {
        var r = controlador.getProductoPorId("p1");
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals("iPhone 16", r.getBody().getSerie());
    }

    @Test
    void getProductoPorId_inexistente_devuelve404() {
        assertEquals(HttpStatus.NOT_FOUND, controlador.getProductoPorId("zzz").getStatusCode());
    }

    @Test
    void actualizarProducto_soloCamposNoNulos_conservaElResto() {
        var dto = new ProductoControlador.ProductoUpdateDTO(null, null, null, null, null,
                null, 899.0, null, null);
        var r = controlador.actualizarProducto("p1", dto);
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals(899.0, r.getBody().getPrecio(), 0.0001);
        assertEquals("iPhone 16", r.getBody().getSerie());
        assertEquals(10, r.getBody().getCantidad());
    }

    @Test
    void actualizarProducto_inexistente_devuelve404() {
        var dto = new ProductoControlador.ProductoUpdateDTO(null, null, null, null, null,
                null, 1.0, null, null);
        assertEquals(HttpStatus.NOT_FOUND, controlador.actualizarProducto("zzz", dto).getStatusCode());
        verify(acceso, never()).guardarProductos(any());
    }

    @Test
    void eliminarProducto_existente_devuelve204() {
        var r = controlador.eliminarProducto("p1");
        assertEquals(HttpStatus.NO_CONTENT, r.getStatusCode());
        assertTrue(productos.isEmpty());
    }

    @Test
    void eliminarProducto_inexistente_devuelve404() {
        assertEquals(HttpStatus.NOT_FOUND, controlador.eliminarProducto("zzz").getStatusCode());
    }
}
