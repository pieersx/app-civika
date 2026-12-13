package pe.civika.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import pe.civika.app.R

/**
 * La «i» junto al nombre de una entidad (ADR-12): abre un diálogo breve que aclara que Cívika es un piloto académico
 * y que la entidad aún no recibe los reportes. No deja texto fijo en pantalla. El área táctil es la de [IconButton]
 * (48 dp) y TalkBack la anuncia con el nombre de la entidad.
 */
@Composable
fun BotonAvisoPiloto(entidad: String, modifier: Modifier = Modifier, color: Color = LocalContentColor.current) {
    var abierto by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { abierto = true }, modifier = modifier) {
        Icon(Icons.Outlined.Info, contentDescription = stringResource(R.string.aviso_piloto_cd, entidad), tint = color)
    }
    if (abierto) {
        AlertDialog(
            onDismissRequest = { abierto = false },
            text = { Text(stringResource(R.string.aviso_piloto_texto), style = MaterialTheme.typography.bodyLarge) },
            confirmButton = { CivikaTextButton(stringResource(R.string.aviso_piloto_entendido), { abierto = false }) },
        )
    }
}
