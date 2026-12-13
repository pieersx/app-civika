package pe.civika.app.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import pe.civika.shared.data.CacheIncidentes
import pe.civika.shared.domain.Categoria
import pe.civika.shared.domain.Estado
import pe.civika.shared.domain.Incidente
import pe.civika.shared.domain.ListaPublica
import kotlin.time.Instant

/**
 * Un incidente de la última lista pública cargada con red (ADR-24). Son los mismos datos que ve cualquiera sin cuenta:
 * sin descripción, fotos, historial ni nada del ciudadano. Tampoco la ruta de la portada: sin señal no se puede firmar
 * y lleva el uid del autor; la copia se muestra con el ícono de la categoría. La categoría va copiada para no depender
 * de otra tabla.
 */
@Entity(tableName = "incidentes_guardados")
data class IncidenteGuardadoEntity(
    @PrimaryKey val id: String,
    /** Posición en la lista, para devolverla en el mismo orden en que llegó. */
    val orden: Int,
    val codigo: String,
    val titulo: String,
    val categoriaId: Int,
    val categoriaServiceCode: String,
    val categoriaNombre: String,
    val categoriaPesoPrioridad: Int,
    val categoriaRadioDuplicadoM: Int,
    val categoriaVentanaDias: Int,
    val categoriaPlazoObjetivoDias: Int,
    val categoriaActiva: Boolean,
    val estado: String,
    val apoyos: Int,
    val diasAbierto: Int,
    val zona: String,
    val latitud: Double?,
    val longitud: Double?,
    val creadoEnMs: Long?,
    /** Cuándo se guardó la lista entera; es el mismo en todas las filas. */
    val guardadaEnMs: Long,
    /** Nombre corto de la entidad («UNMSM»); nulo sin entidad o en copias guardadas antes de la v4. */
    @ColumnInfo(defaultValue = "NULL") val entidadCorta: String? = null,
)

@Entity(tableName = "categorias_guardadas")
data class CategoriaGuardadaEntity(
    @PrimaryKey val id: Int,
    val orden: Int,
    val serviceCode: String,
    val nombre: String,
    val pesoPrioridad: Int,
    val radioDuplicadoM: Int,
    val ventanaDias: Int,
    val plazoObjetivoDias: Int,
    val activa: Boolean,
)

@Dao
abstract class CacheDao {
    @Query("SELECT * FROM incidentes_guardados ORDER BY orden")
    abstract suspend fun incidentes(): List<IncidenteGuardadoEntity>

    @Query("SELECT * FROM categorias_guardadas ORDER BY orden")
    abstract suspend fun categorias(): List<CategoriaGuardadaEntity>

    /** Borra e inserta en una transacción: nunca queda una mezcla de la lista vieja y la nueva. */
    @Transaction
    open suspend fun reemplazarIncidentes(incidentes: List<IncidenteGuardadoEntity>) {
        borrarIncidentes()
        insertarIncidentes(incidentes)
    }

    @Transaction
    open suspend fun reemplazarCategorias(categorias: List<CategoriaGuardadaEntity>) {
        borrarCategorias()
        insertarCategorias(categorias)
    }

    @Query("DELETE FROM incidentes_guardados")
    protected abstract suspend fun borrarIncidentes()

    // REPLACE: si la red trae un id repetido, gana el último y la copia se actualiza igual.
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertarIncidentes(incidentes: List<IncidenteGuardadoEntity>)

    @Query("DELETE FROM categorias_guardadas")
    protected abstract suspend fun borrarCategorias()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertarCategorias(categorias: List<CategoriaGuardadaEntity>)
}

/** La copia sin conexión de la lista pública y las categorías, en Room (ADR-24). */
class RoomCacheIncidentes(private val dao: CacheDao) : CacheIncidentes {

    override suspend fun guardarIncidentes(incidentes: List<Incidente>, guardadaEn: Instant) {
        val enMs = guardadaEn.toEpochMilliseconds()
        dao.reemplazarIncidentes(incidentes.mapIndexed { orden, incidente -> incidente.aEntidad(orden, enMs) })
    }

    override suspend fun leerIncidentes(): ListaPublica? {
        val filas = dao.incidentes()
        // Una fila con un estado que esta versión ya no conoce se salta: no se pierde la copia entera por ella.
        val incidentes = filas.mapNotNull { it.aDominio() }
        if (incidentes.isEmpty()) return null
        return ListaPublica(incidentes, Instant.fromEpochMilliseconds(filas.first().guardadaEnMs))
    }

    override suspend fun guardarCategorias(categorias: List<Categoria>) {
        dao.reemplazarCategorias(categorias.mapIndexed { orden, categoria -> categoria.aEntidad(orden) })
    }

    override suspend fun leerCategorias(): List<Categoria> = dao.categorias().map { it.aDominio() }
}

private fun Incidente.aEntidad(orden: Int, guardadaEnMs: Long) = IncidenteGuardadoEntity(
    id = id,
    orden = orden,
    codigo = codigo,
    titulo = titulo,
    categoriaId = categoria.id,
    categoriaServiceCode = categoria.serviceCode,
    categoriaNombre = categoria.nombre,
    categoriaPesoPrioridad = categoria.pesoPrioridad,
    categoriaRadioDuplicadoM = categoria.radioDuplicadoM,
    categoriaVentanaDias = categoria.ventanaDias,
    categoriaPlazoObjetivoDias = categoria.plazoObjetivoDias,
    categoriaActiva = categoria.activa,
    estado = estado.name,
    apoyos = apoyos,
    diasAbierto = diasAbierto,
    zona = zona,
    latitud = latitud,
    longitud = longitud,
    creadoEnMs = creadoEn?.toEpochMilliseconds(),
    guardadaEnMs = guardadaEnMs,
    entidadCorta = entidadCorta,
)

private fun IncidenteGuardadoEntity.aDominio(): Incidente? = Incidente(
    id = id,
    codigo = codigo,
    titulo = titulo,
    categoria = Categoria(
        id = categoriaId,
        serviceCode = categoriaServiceCode,
        nombre = categoriaNombre,
        pesoPrioridad = categoriaPesoPrioridad,
        radioDuplicadoM = categoriaRadioDuplicadoM,
        ventanaDias = categoriaVentanaDias,
        plazoObjetivoDias = categoriaPlazoObjetivoDias,
        activa = categoriaActiva,
    ),
    estado = Estado.entries.firstOrNull { it.name == estado } ?: return null,
    apoyos = apoyos,
    diasAbierto = diasAbierto,
    zona = zona,
    latitud = latitud,
    longitud = longitud,
    creadoEn = creadoEnMs?.let { Instant.fromEpochMilliseconds(it) },
    entidadCorta = entidadCorta,
)

private fun Categoria.aEntidad(orden: Int) = CategoriaGuardadaEntity(
    id = id,
    orden = orden,
    serviceCode = serviceCode,
    nombre = nombre,
    pesoPrioridad = pesoPrioridad,
    radioDuplicadoM = radioDuplicadoM,
    ventanaDias = ventanaDias,
    plazoObjetivoDias = plazoObjetivoDias,
    activa = activa,
)

private fun CategoriaGuardadaEntity.aDominio() = Categoria(
    id = id,
    serviceCode = serviceCode,
    nombre = nombre,
    pesoPrioridad = pesoPrioridad,
    radioDuplicadoM = radioDuplicadoM,
    ventanaDias = ventanaDias,
    plazoObjetivoDias = plazoObjetivoDias,
    activa = activa,
)
