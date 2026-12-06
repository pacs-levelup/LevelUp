package LevelUp.Controlador;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import LevelUp.AccesoJSON.AcessoProveedorJSON;
import LevelUp.Modelo.Proveedor;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Pruebas de ProveedorControlador (HU4 Crear Proveedor y HU5 Editar Proveedor, ERS v1.3).
 * "CANDIDATO A DEFECTO" = regla del ERS que el codigo no parece validar.
 */
class ProveedorControladorTest {

    private ProveedorControlador controlador;
    private AcessoProveedorJSON acceso;
    private List<Proveedor> proveedores;

    @BeforeEach
    void setUp() {
        controlador = new ProveedorControlador();
        acceso = mock(AcessoProveedorJSON.class);
        ReflectionTestUtils.setField(controlador, "Acesso", acceso);

        proveedores = new ArrayList<>();
        Proveedor a = new Proveedor("J-11111111-1", "Proveedor A", "0212", "a@prov.com",
                "Caracas", List.of("F-001"));
        a.setId("a");
        Proveedor b = new Proveedor("J-22222222-2", "Proveedor B", "0212", "b@prov.com",
                "Valencia", List.of("F-002"));
        b.setId("b");
        proveedores.add(a);
        proveedores.add(b);
        when(acceso.leerProveedores()).thenReturn(proveedores);
    }

    private ProveedorControlador.ProveedorCreateDTO crear(String rif, String nombre, List<String> facturas) {
        return new ProveedorControlador.ProveedorCreateDTO(rif, nombre, "0212", "c@prov.com",
                "Maracay", facturas);
    }

    // ---------- HU4 crear ----------

    @Test
    void crearProveedor_datosValidos_devuelve201YGuarda() {
        var r = controlador.crearProveedor(crear("J-33333333-3", "Proveedor C", List.of("F-003")));
        assertEquals(HttpStatus.CREATED, r.getStatusCode());
        assertEquals(3, proveedores.size());
        verify(acceso).guardarProveedores(proveedores);
    }

    /** CANDIDATO A DEFECTO. HU4: "Para el registro de un nuevo proveedor se necesita un RIF unico". */
    @Test
    void crearProveedor_rifRepetido_noDebeCrearse() {
        var r = controlador.crearProveedor(crear("J-11111111-1", "Otro", List.of("F-009")));
        assertNotEquals(HttpStatus.CREATED, r.getStatusCode());
    }

    /** CANDIDATO A DEFECTO. HU4: no se crea si algun campo esta vacio. */
    @Test
    void crearProveedor_campoVacio_noDebeCrearse() {
        var r = controlador.crearProveedor(crear("J-44444444-4", "", List.of("F-004")));
        assertNotEquals(HttpStatus.CREATED, r.getStatusCode());
    }

    /** CANDIDATO A DEFECTO. HU4: solo proveedores con una orden o factura asociada. */
    @Test
    void crearProveedor_sinFacturaOrden_noDebeCrearse() {
        var r = controlador.crearProveedor(crear("J-55555555-5", "Sin factura", List.of()));
        assertNotEquals(HttpStatus.CREATED, r.getStatusCode());
    }

    // ---------- consultar ----------

    @Test
    void getProveedores_devuelveLaLista() {
        assertEquals(2, controlador.getProveedores().size());
    }

    @Test
    void getProveedorPorId_existente_devuelve200() {
        assertEquals(HttpStatus.OK, controlador.getProveedorPorId("a").getStatusCode());
    }

    @Test
    void getProveedorPorId_inexistente_devuelve404() {
        assertEquals(HttpStatus.NOT_FOUND, controlador.getProveedorPorId("zzz").getStatusCode());
    }

    // ---------- HU5 editar ----------

    @Test
    void actualizarProveedor_cambioDeNombre_devuelve200YConservaElResto() {
        var dto = new ProveedorControlador.ProveedorUpdateDTO(null, "Nuevo nombre", null, null, null, null);
        var r = controlador.actualizarProveedor("a", dto);
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals("Nuevo nombre", r.getBody().getNombre());
        assertEquals("J-11111111-1", r.getBody().getRif());
    }

    @Test
    void actualizarProveedor_inexistente_devuelve404() {
        var dto = new ProveedorControlador.ProveedorUpdateDTO(null, "X", null, null, null, null);
        assertEquals(HttpStatus.NOT_FOUND, controlador.actualizarProveedor("zzz", dto).getStatusCode());
        verify(acceso, never()).guardarProveedores(any());
    }

    /** CANDIDATO A DEFECTO. HU5: no se puede modificar el RIF si ya esta en otro proveedor. */
    @Test
    void actualizarProveedor_rifDeOtroProveedor_noDebeActualizarse() {
        var dto = new ProveedorControlador.ProveedorUpdateDTO("J-22222222-2", null, null, null, null, null);
        var r = controlador.actualizarProveedor("a", dto);
        assertNotEquals(HttpStatus.OK, r.getStatusCode());
    }

    /** CANDIDATO A DEFECTO. HU5: no se guardan cambios si algun campo queda vacio. */
    @Test
    void actualizarProveedor_campoVacio_noDebeActualizarse() {
        var dto = new ProveedorControlador.ProveedorUpdateDTO(null, "", null, null, null, null);
        var r = controlador.actualizarProveedor("a", dto);
        assertNotEquals(HttpStatus.OK, r.getStatusCode());
    }

    // ---------- eliminar ----------

    @Test
    void eliminarProveedor_existente_devuelve204() {
        assertEquals(HttpStatus.NO_CONTENT, controlador.eliminarProveedor("a").getStatusCode());
        assertEquals(1, proveedores.size());
    }

    @Test
    void eliminarProveedor_inexistente_devuelve404() {
        assertEquals(HttpStatus.NOT_FOUND, controlador.eliminarProveedor("zzz").getStatusCode());
    }
}
