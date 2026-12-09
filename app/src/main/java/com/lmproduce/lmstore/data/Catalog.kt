package com.lmproduce.lmstore.data

import com.lmproduce.lmstore.R

/** Aplicación del catálogo fijo de LM Produce (datos reales del dueño). */
data class CatalogApp(
    val name: String,
    val repo: String,
    val pkg: String,
    val category: String,
    val description: String,
    /** Descripción larga y honesta para la ficha estilo Play Store. */
    val longDescription: String = "",
    /** Capturas reales (diseños oficiales de cada app) en res/drawable-nodpi. */
    val screenshots: List<Int> = emptyList(),
    val featured: Boolean = false,
    val chips: List<String> = emptyList()
)

const val GITHUB_OWNER = "luismiguel38338-cmd"

val CATALOG: List<CatalogApp> = listOf(
    CatalogApp(
        name = "Retumbón RD",
        repo = "retumbero-rd",
        pkg = "com.lmproduce.retumbonrd",
        category = "Música",
        description = "Reproductor de música guardada en tu teléfono con motor de bajo DSP profesional de 31 bandas.",
        longDescription = "Retumbón RD es el reproductor de música de LM Produce pensado para los " +
            "musicólogos dominicanos. Reproduce únicamente la música guardada en tu teléfono: " +
            "no tiene radio ni streaming; tu biblioteca es tuya y suena sin internet.\n\n" +
            "Su motor de sonido DSP profesional trabaja el bajo con precisión (corte en 45 Hz y " +
            "ancho del 50 %), ecualizador de 31 bandas de +8 a −8 dB con presets como Plano, " +
            "Bajo, Musicólogo, Bachata y Dembow, reverb Schroeder y expansor estéreo. Incluye " +
            "limitador de salida y protección de bocinas para cuidar tu equipo.\n\n" +
            "Todo corre en tu teléfono, sin cuentas y sin depender de servidores.",
        screenshots = listOf(R.drawable.shot_retumbon_1, R.drawable.shot_retumbon_2, R.drawable.shot_retumbon_3),
        featured = true,
        chips = listOf("Audio 24-bit", "DSP Profesional", "Ecualizador 31 bandas")
    ),
    CatalogApp(
        name = "CableLink RD",
        repo = "cablelink-rd",
        pkg = "com.lmproduce.cablelink",
        category = "Herramientas",
        description = "Pasa archivos, aplicaciones y tu pantalla entre dos teléfonos por cable USB, sin internet.",
        longDescription = "CableLink RD pasa archivos entre dos teléfonos por cable USB-C/OTG, " +
            "sin internet y sin WiFi.\n\n" +
            "• Archivos: envía fotos, videos, documentos y carpetas por partes, con verificación " +
            "de integridad y confirmación al terminar; todo queda guardado en la carpeta CableLink.\n" +
            "• Aplicaciones y juegos: extrae el APK de tus apps instaladas y lo pasa al otro " +
            "teléfono para instalarlo con el instalador de Android (con aviso si la app usa APK " +
            "divididos).\n" +
            "• Pantalla en vivo: comparte la pantalla de un teléfono en el otro por el mismo " +
            "cable, con tu permiso y un servicio en primer plano.\n\n" +
            "Tú eliges el rol: ENVÍA o RECIBE. La app detecta el estado real del cable y nunca " +
            "simula transferencias.",
        screenshots = listOf(R.drawable.shot_cablelink_1, R.drawable.shot_cablelink_2, R.drawable.shot_cablelink_3)
    ),
    CatalogApp(
        name = "Stickers con Audio",
        repo = "App",
        pkg = "com.lmproduce.stickersaudio",
        category = "Comunicación",
        description = "Crea stickers de WhatsApp con audio: envía el sticker y su nota de voz juntos.",
        longDescription = "Stickers con Audio te permite crear stickers de WhatsApp con un audio " +
            "emparejado.\n\n" +
            "Así funciona, sin trucos: WhatsApp no permite que un sticker lleve sonido dentro, " +
            "así que al compartir, la app envía primero el sticker y enseguida su audio como nota " +
            "de voz. El efecto es el de un sticker que «habla».\n\n" +
            "Crea packs oficiales de 3 a 30 stickers en formato WebP de 512 × 512 con el sistema " +
            "de paquetes de WhatsApp, recorta tus fotos, asigna un audio a cada sticker y " +
            "compártelos con quien quieras.",
        screenshots = listOf(R.drawable.shot_stickers_1, R.drawable.shot_stickers_2, R.drawable.shot_stickers_3)
    ),
    CatalogApp(
        name = "Car Audio DSP Pro",
        repo = "Car-audio-",
        pkg = "com.aistudio.caraudio.vxpqtz",
        category = "Audio",
        description = "Procesador de audio DSP profesional para el carro.",
        longDescription = "Car Audio DSP Pro es un procesador de señal digital (DSP) para el " +
            "sistema de audio de tu carro: ecualización, ganancias y ajuste fino del sonido con " +
            "controles de nivel profesional.\n\n" +
            "Está pensado para instaladores y musicólogos que quieren sacar el máximo provecho de " +
            "su equipo: planta, bocinas y subwoofer sonando con claridad y potencia, con el ajuste " +
            "guardado a tu gusto.",
        screenshots = listOf(R.drawable.shot_caraudio_1, R.drawable.shot_caraudio_2, R.drawable.shot_caraudio_3)
    ),
    CatalogApp(
        name = "LM Store",
        repo = "lm-store",
        pkg = "com.lmproduce.lmstore",
        category = "Herramientas",
        description = "La tienda oficial de aplicaciones de LM Produce.",
        longDescription = "LM Store es la tienda oficial de aplicaciones de LM Produce.\n\n" +
            "Desde aquí instalas y actualizas todas las aplicaciones de LM Produce con datos " +
            "reales tomados de sus Releases oficiales de GitHub: versión, tamaño, fecha y notas " +
            "de cada publicación, sin inventos.\n\n" +
            "La tienda detecta qué tienes instalado, te avisa cuando hay una versión nueva, puede " +
            "descargar las actualizaciones sola para dejarlas listas (Android siempre te pedirá " +
            "el toque final para instalar) y también se actualiza a sí misma.",
        screenshots = listOf(R.drawable.shot_lmstore_1, R.drawable.shot_lmstore_2, R.drawable.shot_lmstore_3)
    ),
    CatalogApp(
        name = "LM Control Familiar",
        repo = "lm-control-familiar",
        pkg = "com.lmproduce.lmfamilycontrol",
        category = "Familia",
        description = "Control parental y sincronización de dos dispositivos con inicio de sesión de Google, estilo Family Link.",
        longDescription = "LM Control Familiar sincroniza el dispositivo del padre o la madre con " +
            "el dispositivo supervisado mediante la cuenta de Google y un código de " +
            "emparejamiento. Su panel muestra los dispositivos enlazados y su última conexión.\n\n" +
            "La supervisión es transparente: el equipo supervisado siempre sabe que está " +
            "supervisado. Los bloqueos de aplicaciones se activan con la supervisión de Android " +
            "en el equipo supervisado, y la cámara solo se abre con aviso y el toque de permitir " +
            "en ese mismo equipo.\n\n" +
            "Versión beta 0.1.0.",
        screenshots = emptyList()
    )
)
