package com.lmproduce.lmstore.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lmproduce.lmstore.data.AppUiState
import com.lmproduce.lmstore.data.CatalogApp
import com.lmproduce.lmstore.data.ReleaseState
import com.lmproduce.lmstore.download.DownloadProgress
import com.lmproduce.lmstore.download.Phase
import com.lmproduce.lmstore.install.Installer
import com.lmproduce.lmstore.ui.theme.LmCard
import com.lmproduce.lmstore.ui.theme.LmMuted
import com.lmproduce.lmstore.ui.theme.LmRed
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Icono y color de marca de cada app del catálogo. */
fun appVisual(app: CatalogApp): Pair<Color, ImageVector> = when (app.pkg) {
    "com.lmproduce.retumbonrd" -> Color(0xFFE10600) to Icons.Filled.MusicNote
    "com.lmproduce.cablelink" -> Color(0xFF1565C0) to Icons.Filled.Cable
    "com.lmproduce.stickersaudio" -> Color(0xFFF59E0B) to Icons.Filled.StickyNote2
    "com.aistudio.caraudio.vxpqtz" -> Color(0xFF37474F) to Icons.Filled.DirectionsCar
    "com.lmproduce.lmfamilycontrol" -> Color(0xFF00897B) to Icons.Filled.FamilyRestroom
    else -> Color(0xFFE10600) to Icons.Filled.ShoppingBag
}

@Composable
fun AppIconBox(app: CatalogApp, size: Int = 52) {
    val (color, icon) = appVisual(app)
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(color),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = app.name, tint = Color.White, modifier = Modifier.size((size * 0.55f).dp))
    }
}

/** Caché en memoria de los iconos reales de las apps instaladas (evita tirones al desplazar). */
object InstalledIcons {
    private val cache = ConcurrentHashMap<String, ImageBitmap>()

    fun get(context: Context, pkg: String): ImageBitmap? {
        cache[pkg]?.let { return it }
        val bmp = try {
            val drawable = context.packageManager.getApplicationIcon(pkg)
            var w = drawable.intrinsicWidth.takeIf { it > 0 } ?: 96
            var h = drawable.intrinsicHeight.takeIf { it > 0 } ?: 96
            // Limitar el tamaño para no gastar memoria de más.
            val maxSide = 192
            if (w > maxSide || h > maxSide) {
                val scale = maxSide.toFloat() / maxOf(w, h)
                w = (w * scale).toInt().coerceAtLeast(1)
                h = (h * scale).toInt().coerceAtLeast(1)
            }
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, w, h)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        } catch (e: Exception) {
            null
        }
        if (bmp != null) cache[pkg] = bmp
        return bmp
    }
}

/**
 * Icono de una app del catálogo según su estado: si está instalada se muestra
 * su icono real del teléfono; si no, el icono de marca de siempre.
 */
@Composable
fun AppIconBox(state: AppUiState, size: Int = 52) {
    if (state.installedVersion != null) {
        val context = LocalContext.current
        val realIcon = androidx.compose.runtime.remember(state.app.pkg) {
            InstalledIcons.get(context, state.app.pkg)
        }
        if (realIcon != null) {
            Image(
                bitmap = realIcon,
                contentDescription = state.app.name,
                modifier = Modifier
                    .size(size.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
            return
        }
    }
    AppIconBox(state.app, size)
}

/** Botón de estado real: INSTALAR / ACTUALIZAR / ABRIR / Instalada / Reintentar. */
@Composable
fun StateButton(
    state: AppUiState,
    onInstall: (AppUiState) -> Unit,
    onOpen: (AppUiState) -> Unit,
    onRetry: () -> Unit,
    big: Boolean = false
) {
    val context = LocalContext.current
    val mod = if (big) Modifier.fillMaxWidth() else Modifier
    when (state.action) {
        AppUiState.Action.INSTALAR -> Button(
            onClick = { onInstall(state) }, modifier = mod,
            colors = ButtonDefaults.buttonColors(containerColor = LmRed)
        ) { Text("INSTALAR", fontWeight = FontWeight.Bold) }

        AppUiState.Action.ACTUALIZAR -> Button(
            onClick = { onInstall(state) }, modifier = mod,
            colors = ButtonDefaults.buttonColors(containerColor = LmRed)
        ) { Text("ACTUALIZAR", fontWeight = FontWeight.Bold) }

        AppUiState.Action.ABRIR -> {
            val canOpen = Installer.launchIntent(context, state.app.pkg) != null
            if (canOpen) {
                OutlinedButton(onClick = { onOpen(state) }, modifier = mod) {
                    Text("ABRIR", fontWeight = FontWeight.Bold, color = LmRedBright2)
                }
            } else {
                Button(onClick = {}, enabled = false, modifier = mod) { Text("Instalada") }
            }
        }

        AppUiState.Action.NO_DISPONIBLE -> when (state.release) {
            is ReleaseState.Error -> OutlinedButton(onClick = onRetry, modifier = mod) {
                Text("Reintentar", color = LmRedBright2)
            }
            ReleaseState.Idle -> OutlinedButton(onClick = onRetry, modifier = mod) { Text("Comprobar", color = LmRedBright2) }
            ReleaseState.Loading -> Button(onClick = {}, enabled = false, modifier = mod) { Text("…") }
            ReleaseState.NoRelease -> Button(onClick = {}, enabled = false, modifier = mod) { Text("Sin versión") }
            ReleaseState.NoApk -> Button(onClick = {}, enabled = false, modifier = mod) { Text("Sin APK") }
            is ReleaseState.Ok -> Button(onClick = {}, enabled = false, modifier = mod) { Text("—") }
        }
    }
}

val LmRedBright2: Color = Color(0xFFFF3B30)

/** Fila de app para listas (Inicio, Buscar, Actualizaciones). */
@Composable
fun AppRow(
    state: AppUiState,
    onClick: (AppUiState) -> Unit,
    onInstall: (AppUiState) -> Unit,
    onOpen: (AppUiState) -> Unit,
    onRetry: () -> Unit
) {
    Card(
        onClick = { onClick(state) },
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = LmCard),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIconBox(state)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    state.app.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(subtitleFor(state), color = LmMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(10.dp))
            StateButton(state, onInstall, onOpen, onRetry)
        }
    }
}

/** Subtítulo honesto según el estado real de la app. */
fun subtitleFor(state: AppUiState): String = when (val r = state.release) {
    is ReleaseState.Ok -> {
        val base = "${r.info.version} · ${state.app.category}"
        if (state.installedVersion != null) "$base · instalada ${state.installedVersion}" else base
    }
    ReleaseState.Idle -> "Sin comprobar todavía"
    ReleaseState.Loading -> "Consultando GitHub…"
    ReleaseState.NoRelease -> "Aún sin versión publicada"
    ReleaseState.NoApk -> "El Release no incluye APK"
    is ReleaseState.Error -> "Sin conexión"
}

fun formatSize(bytes: Long): String = when {
    bytes <= 0 -> "—"
    bytes >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f GB", bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024))
    bytes >= 1024 -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}

fun formatSpeed(bytesPerSec: Long): String =
    if (bytesPerSec <= 0) "" else " · ${formatSize(bytesPerSec)}/s"

fun formatDate(iso: String): String {
    if (iso.isBlank()) return "—"
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        val date = parser.parse(iso) ?: return iso
        SimpleDateFormat("d 'de' MMMM 'de' yyyy", Locale("es")).format(date)
    } catch (e: Exception) { iso }
}

/** Anuncio del dueño en Inicio: el mensaje que él escribe desde su Master Control. */
@Composable
fun OwnerMessageBanner(mensaje: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF3A0503)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                "📣 LM PRODUCE",
                color = LmRedBright2, fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(mensaje, color = Color.White, fontSize = 14.sp)
        }
    }
}

/**
 * Aviso NO descartable de actualización obligatoria de la propia tienda.
 * Aparece cuando el dueño activa «forzar» en su panel y hay una versión
 * más nueva publicada en GitHub. El botón usa el flujo normal de descarga:
 * si el APK ya se descargó solo, instala el archivo; si no, lo descarga.
 */
@Composable
fun ForcedStoreUpdateCard(
    state: AppUiState,
    mensaje: String,
    progress: DownloadProgress?,
    onInstall: (AppUiState) -> Unit,
    onInstallFile: (AppUiState, String) -> Unit
) {
    val info = (state.release as? ReleaseState.Ok)?.info
    val texto = mensaje.ifBlank {
        if (info != null) {
            "LM Produce publicó la versión ${info.version} de la tienda. " +
                "Actualiza para seguir usando LM Store."
        } else {
            "LM Produce publicó una versión nueva de la tienda. Actualiza para seguir usando LM Store."
        }
    }
    val listaPath = progress
        ?.takeIf { it.phase == Phase.LISTA_PARA_INSTALAR }
        ?.filePath
    val descargando = progress != null &&
        (progress.phase == Phase.EN_COLA || progress.phase == Phase.DESCARGANDO ||
            progress.phase == Phase.ESPERANDO_WIFI)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = LmRed),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconBox(state)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Actualización obligatoria",
                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp
                    )
                    if (info != null) {
                        Text(
                            "LM Store ${info.version} ya está disponible",
                            color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(texto, color = Color.White, fontSize = 14.sp)
            Spacer(Modifier.height(12.dp))
            when {
                listaPath != null -> Button(
                    onClick = { onInstallFile(state, listaPath) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White, contentColor = LmRed
                    )
                ) { Text("INSTALAR ACTUALIZACIÓN", fontWeight = FontWeight.Bold) }

                descargando -> Text(
                    if (progress != null && progress.phase == Phase.DESCARGANDO) {
                        "Descargando la actualización… ${progress.percent}%"
                    } else {
                        "Descargando la actualización…"
                    },
                    color = Color.White, fontSize = 13.sp
                )

                else -> Button(
                    onClick = { onInstall(state) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White, contentColor = LmRed
                    )
                ) { Text("ACTUALIZAR", fontWeight = FontWeight.Bold) }
            }
        }
    }
}
