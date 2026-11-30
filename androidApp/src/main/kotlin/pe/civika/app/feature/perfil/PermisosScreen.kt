package pe.civika.app.feature.perfil

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pe.civika.app.R
import pe.civika.app.ui.components.BotonPrincipal
import pe.civika.app.ui.components.encabezado
import pe.civika.app.ui.theme.CivikaTheme
import pe.civika.shared.domain.Familia

/**
 * Tablero `Permisos`: qué pide la app, para qué y cuándo. Los permisos se piden en el momento en que hacen falta
 * (cámara al tomar la primera foto, ubicación en el paso 2, notificaciones tras el primer reporte); esta pantalla lo
 * explica antes de que aparezca el diálogo del sistema.
 */
@Composable
fun PermisosScreen(onVolver: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        IconButton(onClick = onVolver, modifier = Modifier.padding(start = 4.dp, top = 8.dp)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.permisos_volver))
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.permisos_titulo), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.encabezado())
                Text(stringResource(R.string.permisos_texto), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Permiso(Icons.Rounded.CameraAlt, R.string.permisos_camara, R.string.permisos_camara_texto, R.string.permisos_camara_cuando)
            Permiso(Icons.Rounded.Place, R.string.permisos_ubicacion, R.string.permisos_ubicacion_texto, R.string.permisos_ubicacion_cuando)
            Permiso(Icons.Rounded.Notifications, R.string.permisos_notificaciones, R.string.permisos_notificaciones_texto, R.string.permisos_notificaciones_cuando)
            Text(stringResource(R.string.permisos_rechazar), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BotonPrincipal(stringResource(R.string.permisos_entendido), onVolver)
            Text(
                stringResource(R.string.sin_emergencias),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Permiso(icono: ImageVector, @StringRes titulo: Int, @StringRes texto: Int, @StringRes cuando: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CivikaTheme.colores.borde),
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(40.dp).background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f), MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icono, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(titulo), style = MaterialTheme.typography.titleMedium, modifier = Modifier.encabezado())
                Text(stringResource(texto), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    stringResource(cuando),
                    style = MaterialTheme.typography.labelMedium,
                    color = CivikaTheme.colores.estado(Familia.RESUELTO).texto,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
