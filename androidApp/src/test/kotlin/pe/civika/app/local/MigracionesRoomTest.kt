package pe.civika.app.local

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Quien actualiza la app no pierde lo que tenía por enviar: la versión actual de la base migra desde cada versión
 * anterior y conserva la cola (ADR-6, ADR-24). Las bases viejas se arman con el SQL de `schemas/…/N.json`, como las
 * dejó la app publicada.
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
        // Un reporte encolado antes de la sugerencia (ADR-13) se envía sin ella.
        assertNull(pendientes.single().aDominio().categoriaSugeridaId)
    }

    @Test
    fun alActualizarDesdeLaVersion2LaColaConservaLosReportesPendientesSinSugerencia() = runTest {
        crearComoLaVersion(2) { v2 -> v2.insertOrThrow("reportes_pendientes", null, pendienteV1()) }

        val migrada = Room.databaseBuilder(contexto, CivikaDatabase::class.java, NOMBRE).build().also { base = it }

        val pendiente = migrada.reportes().pendientes("usuario-1").single().aDominio()
        assertEquals("cliente-1", pendiente.clienteId)
        assertEquals("Bolsas de basura junto a la puerta 3", pendiente.descripcion)
        assertNull(pendiente.categoriaSugeridaId)
        assertNull(pendiente.confianza)
    }

    /** Arma la base tal como la dejó Room en esa versión, con el SQL de su esquema exportado en `schemas/`. */
    private fun crearComoLaVersion(version: Int, llenar: (SQLiteDatabase) -> Unit) {
        val ruta = "schemas/pe.civika.app.local.CivikaDatabase/$version.json"
        val archivo = listOf(File(ruta), File("androidApp/$ruta")).firstOrNull { it.exists() }
            ?: error("No encuentro $ruta desde ${File(".").absolutePath}")
        val esquema = JSONObject(archivo.readText()).getJSONObject("database")
        contexto.openOrCreateDatabase(NOMBRE, Context.MODE_PRIVATE, null).use { db ->
            val entidades = esquema.getJSONArray("entities")
            for (i in 0 until entidades.length()) {
                val entidad = entidades.getJSONObject(i)
                val tabla = entidad.getString("tableName")
                db.execSQL(entidad.getString("createSql").replace("\${TABLE_NAME}", tabla))
                val indices = entidad.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", tabla))
                }
            }
            val vistas = esquema.optJSONArray("views")
            for (i in 0 until (vistas?.length() ?: 0)) {
                val vista = vistas!!.getJSONObject(i)
                db.execSQL(vista.getString("createSql").replace("\${VIEW_NAME}", vista.getString("viewName")))
            }
            val preparacion = esquema.getJSONArray("setupQueries")
            for (i in 0 until preparacion.length()) db.execSQL(preparacion.getString(i))
            llenar(db)
            db.version = version
        }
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
