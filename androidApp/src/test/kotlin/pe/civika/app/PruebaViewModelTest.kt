package pe.civika.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.test.Test
import kotlin.test.assertTrue

class PruebaViewModelTest : PruebaViewModel() {

    // Como un ViewModel creado en un inicializador de propiedad que lanza en viewModelScope desde su init.
    private val lanzoAlConstruir: Boolean = run {
        var corrio = false
        CoroutineScope(Dispatchers.Main).launch { corrio = true }
        corrio
    }

    @Test
    fun mainYaEstaInstaladoYEsInmediatoAlConstruirLaSubclase() {
        assertTrue(lanzoAlConstruir)
    }
}
