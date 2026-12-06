package LevelUp.Controlador.Venta;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import LevelUp.AccesoJSON.AcessoVentaJSON;
import LevelUp.Modelo.ItemVenta;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Pruebas de VentaControlador. Nota: la clase declara el paquete LevelUp.Controlador.Venta
 * aunque su archivo esta en la carpeta Controlador/ (inconsistencia a corregir).
 * Req: pendiente de enlazar (el ERS v1.3 no incluye una HU de ventas/reportes).
 */
class VentaControladorTest {

    private VentaControlador controlador;
    private AcessoVentaJSON acceso;
    private List<LevelUp.Modelo.Venta> ventas;

    @BeforeEach
    void setUp() {
        controlador = new VentaControlador();
        acceso = mock(AcessoVentaJSON.class);
        ReflectionTestUtils.setField(controlador, "AcessoVenta", acceso);
        ventas = new ArrayList<>();
        when(acceso.leerVentas()).thenReturn(ventas);
    }

    private LevelUp.Modelo.Venta venta(double total, ItemVenta... items) {
        return new LevelUp.Modelo.Venta("c@ucab.edu.ve", List.of(items), total);
    }

    @Test
    void reporte_sinVentas_devuelveCeros() {
        var rep = controlador.getReporteVentas();
        assertEquals(0, rep.totalVentas());
        assertEquals(0.0, rep.ingresosTotales(), 0.0001);
        assertTrue(rep.ventasPorProducto().isEmpty());
    }

    @Test
    void reporte_variasVentas_sumaIngresosYAgrupaPorProducto() {
        ventas.add(venta(300.0, new ItemVenta("p1", "A", 2, 100.0), new ItemVenta("p2", "B", 1, 100.0)));
        ventas.add(venta(100.0, new ItemVenta("p1", "A", 1, 100.0)));
        var rep = controlador.getReporteVentas();
        assertEquals(2, rep.totalVentas());
        assertEquals(400.0, rep.ingresosTotales(), 0.0001);
        assertEquals(3, rep.ventasPorProducto().get("p1"));
        assertEquals(1, rep.ventasPorProducto().get("p2"));
    }

    @Test
    void crearVentaManual_devuelve201YGuarda() {
        var dto = new VentaControlador.VentaCreateDTO("c@ucab.edu.ve",
                List.of(new ItemVenta("p1", "A", 1, 50.0)), 50.0);
        var r = controlador.crearVentaManual(dto);
        assertEquals(HttpStatus.CREATED, r.getStatusCode());
        assertNotNull(r.getBody().getId());
        assertEquals(1, ventas.size());
        verify(acceso).guardarVentas(ventas);
    }

    @Test
    void getVentas_devuelveLaLista() {
        ventas.add(venta(10.0, new ItemVenta("p1", "A", 1, 10.0)));
        assertEquals(1, controlador.getVentas().size());
    }

    @Test
    void eliminarVenta_existente_devuelve204() {
        var v = venta(10.0, new ItemVenta("p1", "A", 1, 10.0));
        ventas.add(v);
        assertEquals(HttpStatus.NO_CONTENT, controlador.eliminarVenta(v.getId()).getStatusCode());
        assertTrue(ventas.isEmpty());
    }

    @Test
    void eliminarVenta_inexistente_devuelve404() {
        assertEquals(HttpStatus.NOT_FOUND, controlador.eliminarVenta("zzz").getStatusCode());
        verify(acceso, never()).guardarVentas(any());
    }

    /** CANDIDATO A DEFECTO (coherencia): el total registrado deberia coincidir con la suma de items. */
    @Test
    void crearVentaManual_totalNoCoincideConItems_noDebeCrearse() {
        var dto = new VentaControlador.VentaCreateDTO("c@ucab.edu.ve",
                List.of(new ItemVenta("p1", "A", 1, 50.0)), 9999.0);
        var r = controlador.crearVentaManual(dto);
        assertNotEquals(HttpStatus.CREATED, r.getStatusCode());
    }
}
