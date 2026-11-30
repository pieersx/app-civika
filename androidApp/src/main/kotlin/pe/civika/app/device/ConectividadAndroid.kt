package pe.civika.app.device

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Sigue la red por defecto del celular (Wi-Fi o datos) con `registerDefaultNetworkCallback`. Cuenta como conectada
 * solo cuando Android la validó (llega a internet): una red recién unida o con portal cautivo todavía no.
 */
class ConectividadAndroid(contexto: Context) : Conectividad {

    private val gestor = contexto.getSystemService(ConnectivityManager::class.java)

    override val conectada: Flow<Boolean> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            /** La red por defecto de ahora: al cambiar de Wi-Fi a datos, un `onLost` tardío de la anterior no cuenta. */
            @Volatile private var actual: Network? = null

            override fun onCapabilitiesChanged(network: Network, capacidades: NetworkCapabilities) {
                actual = network
                trySend(capacidades.validada())
            }

            override fun onLost(network: Network) {
                if (network == actual) {
                    actual = null
                    trySend(false)
                }
            }
        }
        // Sin red, Android no llama a ningún método al registrar: el valor inicial se manda a mano.
        trySend(gestor.getNetworkCapabilities(gestor.activeNetwork)?.validada() == true)
        gestor.registerDefaultNetworkCallback(callback)
        awaitClose { gestor.unregisterNetworkCallback(callback) }
    }.distinctUntilChanged()

    private fun NetworkCapabilities.validada() =
        hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
