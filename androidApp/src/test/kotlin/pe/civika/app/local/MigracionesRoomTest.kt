package pe.civika.app.local

import android.app.Application
import android.content.ContentValues
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Quien actualiza la app no pierde lo que tenía por enviar: cada versión nueva de la base migra desde la 1 y conserva
 * la cola (ADR-6, ADR-24). La base v1 se arma con el SQL de `schemas/…/1.json`, como la dejó la app publicada.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class MigracionesRoomTest {

    private val contexto: Context = ApplicationProvider.getApplicationContext()
    private var base: CivikaDatabase? = null

    @After
    fun cerrar() {
        base?.close()
        contexto.deleteDatabase(NOMBRE)
    }

    @Test
    fun alActualizarDesdeLaVersion1LaColaConservaLosReportesPendientes() = runTest {
        contexto.openOrCreateDatabase(NOMBRE, Context.MODE_PRIVATE, null).use { v1 ->
            v1.execSQL(CREAR_COLA_V1)
            // Como la dejó Room 1: su tabla maestra con la identidad del esquema v1.
            v1.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            v1.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '$IDENTIDAD_V1')")
            v1.insertOrThrow("reportes_pendientes", null, pendienteV1())
            v1.version = 1
        }

        val migrada = Room.databaseBuilder(contexto, CivikaDatabase::class.java, NOMBRE).build().also { base = it }

        val pendientes = migrada.reportes().pendientes("usuario-1")
        assertEquals(listOf("cliente-1"), pendientes.map { it.clienteId })
        assertEquals("Bolsas de basura junto a la puerta 3", pendientes.single().descripcion)
        // Y la copia sin conexión empieza vacía, lista para la primera carga con red.
        assertNull(RoomCacheIncidentes(migrada.cache()).leerIncidentes())
    }

    private fun pendienteV1() = ContentValues().apply {
        put("clienteId", "cliente-1")
        put("usuarioId", "usuario-1")
        put("tipo", "NUEVO")
        put("latitud", -12.0565)
        put("longitud", -77.0844)
        put("categoriaId", 2)
        put("categoriaNombre", "Residuos")
        put("descripcion", "Bolsas de basura junto a la puerta 3")
        put("fotos", "/reportes/cliente-1/0.jpg")
        put("ubicacionSimulada", 0)
        put("estado", "PENDIENTE")
        put("intentos", 0)
        put("creadoEnMs", 1_764_600_000_000L)
    }

    private companion object {
        const val NOMBRE = "migracion-prueba.db"

        /** `identityHash` de `schemas/pe.civika.app.local.CivikaDatabase/1.json`. */
        const val IDENTIDAD_V1 = "e5825b22f65bba1603b0adb85fbc9a76"

        /** `createSql` de `reportes_pendientes` en `schemas/pe.civika.app.local.CivikaDatabase/1.json`. */
        const val CREAR_COLA_V1 = "CREATE TABLE IF NOT EXISTS `reportes_pendientes` (`clienteId` TEXT NOT NULL, " +
            "`usuarioId` TEXT NOT NULL, `tipo` TEXT NOT NULL, `incidenteId` TEXT, `latitud` REAL NOT NULL, " +
            "`longitud` REAL NOT NULL, `categoriaId` INTEGER NOT NULL, `categoriaNombre` TEXT NOT NULL, " +
            "`descripcion` TEXT NOT NULL, `fotos` TEXT NOT NULL, `ubicacionSimulada` INTEGER NOT NULL, " +
            "`direccion` TEXT, `estado` TEXT NOT NULL, `motivoError` TEXT, `detalleError` TEXT, " +
            "`intentos` INTEGER NOT NULL, `creadoEnMs` INTEGER NOT NULL, `incidenteCreadoId` TEXT, `codigo` TEXT, " +
            "`estadoIncidente` TEXT, `entidad` TEXT, PRIMARY KEY(`clienteId`))"
    }
}
