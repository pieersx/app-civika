package pe.civika.app.e2e

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.koin.core.module.Module
import org.koin.dsl.module
import pe.civika.app.FakeActualizadorWidget
import pe.civika.app.FakeAjustes
import pe.civika.app.FakeAlmacenFotos
import pe.civika.app.FakeClasificadorImagen
import pe.civika.app.FakeToken
import pe.civika.app.FakeUbicacion
import pe.civika.app.FlagsApp
import pe.civika.app.device.AjustesApp
import pe.civika.app.device.AlmacenFotos
import pe.civika.app.device.ClasificadorImagen
import pe.civika.app.device.Conectividad
import pe.civika.app.device.TokenDispositivo
import pe.civika.app.device.UbicacionObtenida
import pe.civika.app.device.UbicacionProvider
import pe.civika.app.local.CivikaDatabase
import pe.civika.app.local.RoomCacheIncidentes
import pe.civika.app.sync.ProgramadorSync
import pe.civika.app.widget.ActualizadorWidget
import pe.civika.shared.data.CacheIncidentes
import pe.civika.shared.data.DatosDemo
import pe.civika.shared.data.FakeAuthRepository
import pe.civika.shared.data.FakeGeocodificador
import pe.civika.shared.data.FakeIncidenteRepository
import pe.civika.shared.data.FakeNotificacionRepository
import pe.civika.shared.data.FakeReporteRepository
import pe.civika.shared.data.IncidenteRepository
import pe.civika.shared.di.Repositorios
import pe.civika.shared.domain.ZonaPiloto
import kotlin.time.Clock
import kotlin.time.Duration

/**
 * Todo lo que un E2E controla de la app en modo demostración. Es lo mismo que arma `crearSharedModule(null)`
 * (los `Fake…` sobre un mismo [DatosDemo]), con tres diferencias:
 * - sin la pausa de 350 ms de la demo, para que las pruebas vayan rápido;
 * - con una [red] que el test puede cortar y restablecer;
 * - con el dispositivo simulado: fotos, GPS, clasificador de fotos, token de FCM, ajustes, Room en memoria (con la
 *   copia sin conexión) y la cola sin WorkManager.
 *
 * Se crea uno por prueba (Robolectric crea una `Application` nueva por cada test).
 */
class MundoDemo(contexto: Context) {
    val demo = DatosDemo()
    val red = RedSimulada()

    val fotos = FakeAlmacenFotos()

    /** El GPS responde con el centro de la zona piloto. Cámbialo para probar «fuera de zona» o «ubicación simulada». */
    val ubicacion = FakeUbicacion(UbicacionObtenida(ZonaPiloto.centro.latitud, ZonaPiloto.centro.longitud, simulada = false))
    val ajustes = FakeAjustes()

    /** ML Kit no corre en Robolectric: el test decide qué etiquetas «ve» en la foto. Por defecto, ninguna. */
    val clasificador = FakeClasificadorImagen()
    val token = FakeToken()

    /** Glance no se dibuja en Robolectric: se cuenta cuántas veces la app pidió actualizar el widget. */
    val widget = FakeActualizadorWidget()

    val auth = FakeAuthRepository(demo)
    val incidentes = FakeIncidenteRepository(demo)

    /** El repositorio de incidentes que usa la app; cámbialo antes de [PruebaE2E.arrancarApp] (p. ej. con fotos). */
    var incidentesDeLaApp: IncidenteRepository = incidentes
    val reportes = FakeReporteRepository(demo)
    val notificaciones = FakeNotificacionRepository(demo)

    val baseDeDatos: CivikaDatabase = Room.inMemoryDatabaseBuilder(contexto, CivikaDatabase::class.java).build()

    /** La copia sin conexión de verdad (Room), sobre la base en memoria: va encima de la [red] simulada (ADR-24). */
    val cache: CacheIncidentes = RoomCacheIncidentes(baseDeDatos.cache())
    val sync = SyncPrueba(contexto, red)

    /** Va al final de la lista de módulos: Koin deja que reemplace lo que declararon `sharedModule` y `appModule`. */
    fun modulo(): Module = module {
        single {
            Repositorios(
                auth = AuthConRed(auth, red),
                incidentes = IncidentesConRed({ incidentesDeLaApp }, red),
                reportes = ReportesConRed(reportes, red),
                notificaciones = NotificacionesConRed(notificaciones, red),
                geocodificador = GeocodificadorConRed(FakeGeocodificador(), red),
            )
        }
        single<AlmacenFotos> { fotos }
        single<UbicacionProvider> { ubicacion }
        single<ClasificadorImagen> { clasificador }
        single<Conectividad> { red }
        single<TokenDispositivo> { token }
        single<AjustesApp> { ajustes }
        single { baseDeDatos }
        single<CacheIncidentes> { cache }
        single<ProgramadorSync> { sync }
        single<ActualizadorWidget> { widget }
        // Las pruebas no dependen de cómo se compiló la app: la sugerencia de categoría siempre está encendida.
        single { FlagsApp(sugerenciaCategoria = true) }
    }

    /** Deja la sesión iniciada antes de [PruebaE2E.arrancarApp], como si el ciudadano ya hubiera entrado otro día. */
    fun iniciarSesion(correo: String = CORREO, contrasena: String = CONTRASENA) = runBlocking {
        auth.iniciarSesion(correo, contrasena)
    }

    /** Deja guardada la lista pública como si el ciudadano la hubiera cargado con señal hace [tiempo]. */
    fun guardarCopiaDeHace(tiempo: Duration) = runBlocking {
        cache.guardarIncidentes(incidentes.listar(), Clock.System.now() - tiempo)
    }

    /** La cola primero (espera el envío en curso) y después Room, para que ningún envío toque una base cerrada. */
    fun cerrar() {
        try {
            sync.detener()
        } finally {
            baseDeDatos.close()
        }
    }

    companion object {
        /** En el modo demostración cualquier correo y contraseña válidos inician sesión. */
        const val CORREO = "ana@unmsm.edu.pe"
        const val CONTRASENA = "contrasena-segura"
    }
}
