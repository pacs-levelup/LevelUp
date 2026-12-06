package LevelUp.AccesoJSON;

import static org.junit.jupiter.api.Assertions.*;

import LevelUp.Modelo.Carrito;
import LevelUp.Modelo.ItemCarrito;
import LevelUp.Modelo.Producto;
import LevelUp.Modelo.Usuario;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.io.TempDir;

/**
 * Pruebas de las clases de acceso a JSON (unidad de estudio de la inspeccion de codigo:
 * Seguridad/AccesoJSON). Usan un directorio temporal: no tocan los archivos reales de Data/.
 * Se prueban Producto, Usuario y Carrito; Proveedor y Venta siguen el mismo patron.
 */
class AccesoJSONTest {

    @TempDir
    Path tmp;

    // ---------- Producto ----------

    @Test
    void producto_archivoInexistente_devuelveListaVacia() {
        var acceso = new AcessoProductoJSON(tmp.resolve("no-existe.json").toString());
        assertTrue(acceso.leerProductos().isEmpty());
    }

    @Test
    void producto_archivoVacio_devuelveListaVacia() throws IOException {
        Path f = Files.createFile(tmp.resolve("vacio.json"));
        assertTrue(new AcessoProductoJSON(f.toString()).leerProductos().isEmpty());
    }

    @DisplayName("ES-035 · producto_jsonCorrupto_devuelveListaVaciaSinLanzar")
    @Test
    void producto_jsonCorrupto_devuelveListaVaciaSinLanzar() throws IOException {
        Path f = tmp.resolve("corrupto.json");
        Files.writeString(f, "{esto no es json");
        assertDoesNotThrow(() -> new AcessoProductoJSON(f.toString()).leerProductos());
        assertTrue(new AcessoProductoJSON(f.toString()).leerProductos().isEmpty());
    }

    @Test
    void producto_guardarYLeer_conservaLosDatos() {
        // Arrange
        var acceso = new AcessoProductoJSON(tmp.resolve("productos.json").toString());
        Producto p = new Producto("iPhone", "iPhone 16", "Pro", List.of("Negro", "Blanco"),
                List.of("128GB"), "Dual SIM", 999.5, 7, "img.png");
        // Act
        boolean guardado = acceso.guardarProductos(List.of(p));
        List<Producto> leidos = acceso.leerProductos();
        // Assert
        assertTrue(guardado);
        assertEquals(1, leidos.size());
        assertEquals(p.getId(), leidos.get(0).getId());
        assertEquals(List.of("Negro", "Blanco"), leidos.get(0).getColores());
        assertEquals(999.5, leidos.get(0).getPrecio(), 0.0001);
    }

    @Test
    void producto_guardarEnRutaInexistente_devuelveFalse() {
        var acceso = new AcessoProductoJSON(tmp.resolve("carpeta/no/existe/p.json").toString());
        assertFalse(acceso.guardarProductos(List.of()));
    }

    // ---------- Usuario (RNF 2.2.1: la clave persiste como hash) ----------

    @DisplayName("ES-025 · usuario_guardarYLeer_persisteElHashNoLaClavePlana")
    @Test
    void usuario_guardarYLeer_persisteElHashNoLaClavePlana() throws IOException {
        // Arrange
        Path f = tmp.resolve("usuarios.json");
        var acceso = new AcessoUsuarioJSON(f.toString());
        Usuario u = new Usuario("ana@est.ucab.edu.ve", "Abcdef1!", "user", "Ana", "Perez", "0414", "Caracas");
        // Act
        acceso.guardarUsuarios(List.of(u));
        String contenido = Files.readString(f);
        List<Usuario> leidos = acceso.leerUsuarios();
        // Assert
        assertFalse(contenido.contains("Abcdef1!"), "la clave en texto plano no debe aparecer en el archivo");
        assertEquals(1, leidos.size());
        assertTrue(leidos.get(0).verificarClave("Abcdef1!"));
    }

    @DisplayName("ES-036 · usuario_archivoInexistente_devuelveListaVacia")
    @Test
    void usuario_archivoInexistente_devuelveListaVacia() {
        var acceso = new AcessoUsuarioJSON(tmp.resolve("no-existe.json").toString());
        assertTrue(acceso.leerUsuarios().isEmpty());
    }

    // ---------- Carrito ----------

    @Test
    void carrito_guardarYLeer_conservaItemsYCorreo() {
        // Arrange
        var acceso = new AcessoCarritoJSON(tmp.resolve("carritos.json").toString());
        Carrito c = new Carrito("ana@est.ucab.edu.ve");
        c.getItems().add(new ItemCarrito("p1", "iPhone 16", 2, 100.0));
        c.calcularTotal();
        // Act
        acceso.guardarCarritos(List.of(c));
        List<Carrito> leidos = acceso.leerCarritos();
        // Assert
        assertEquals(1, leidos.size());
        assertEquals("ana@est.ucab.edu.ve", leidos.get(0).getCorreoUsuario());
        assertEquals(2, leidos.get(0).getItems().get(0).getCantidad());
        assertEquals(200.0, leidos.get(0).getTotal(), 0.0001);
    }
}
