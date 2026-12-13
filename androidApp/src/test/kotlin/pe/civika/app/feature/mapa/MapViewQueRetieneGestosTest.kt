package pe.civika.app.feature.mapa

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.gms.maps.GoogleMapOptions
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals

/** Paso 2 del reporte: el mapa dentro del paso desplazable se queda con el gesto desde el primer toque. */
@RunWith(AndroidJUnit4::class)
class MapViewQueRetieneGestosTest {

    private val contexto: Context = ApplicationProvider.getApplicationContext()

    /** Como el contenedor de Compose del mapa: anota lo que el mapa le pide. */
    private class Contenedor(contexto: Context) : FrameLayout(contexto) {
        val pedidos = mutableListOf<Boolean>()

        override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
            pedidos += disallowIntercept
            super.requestDisallowInterceptTouchEvent(disallowIntercept)
        }
    }

    @Test
    fun alEmpezarATocarsePideQueNoLeQuitenElGesto() {
        val contenedor = Contenedor(contexto)
        val mapa = MapViewQueRetieneGestos(contexto, GoogleMapOptions())
        contenedor.addView(mapa)

        mapa.dispatchTouchEvent(evento(MotionEvent.ACTION_DOWN))
        mapa.dispatchTouchEvent(evento(MotionEvent.ACTION_MOVE))

        // Solo al empezar: el pedido dura hasta que se levanta el dedo.
        assertEquals(listOf(true), contenedor.pedidos)
    }

    private fun evento(accion: Int): MotionEvent {
        val ahora = SystemClock.uptimeMillis()
        return MotionEvent.obtain(ahora, ahora, accion, 10f, 10f, 0)
    }
}
