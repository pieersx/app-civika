package pe.civika.app.feature.perfil

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import pe.civika.app.R
import pe.civika.app.ui.components.encabezado

/**
 * Tablero `Permisos`: qué pide la app y cuándo, en una línea por permiso. Los permisos se piden en el momento en que
 * hacen falta (cámara al tomar la primera foto, ubicación en el paso 2, notificaciones tras el primer reporte). Se sale
 * con la flecha de volver.
 */
@Composable
fun PermisosScreen(onVolver: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        IconButton(onClick = onVolver, modifier = Modifier.padding(start = 4.dp, top = 8.dp)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.permisos_volver))
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.permisos_enlace), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.encabezado())
            Permiso(Icons.Rounded.CameraAlt, R.string.permisos_camara)
            Permiso(Icons.Rounded.Place, R.string.permisos_ubicacion)
            Permiso(Icons.Rounded.Notifications, R.string.permisos_notificaciones)
            Text(stringResource(R.string.permisos_rechazar), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Permiso(icono: ImageVector, @StringRes texto: Int) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(40.dp).background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f), MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icono, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
        }
        Text(stringResource(texto), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}
