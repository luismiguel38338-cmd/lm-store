package com.lmproduce.lmstore.data

/** Aplicación del catálogo fijo de LM Produce (datos reales del dueño). */
data class CatalogApp(
    val name: String,
    val repo: String,
    val pkg: String,
    val category: String,
    val description: String,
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
        featured = true,
        chips = listOf("Audio 24-bit", "DSP Profesional", "Ecualizador 31 bandas")
    ),
    CatalogApp(
        name = "CableLink RD",
        repo = "cablelink-rd",
        pkg = "com.lmproduce.cablelink",
        category = "Herramientas",
        description = "Pasa archivos, aplicaciones y tu pantalla entre dos teléfonos por cable USB, sin internet."
    ),
    CatalogApp(
        name = "Stickers con Audio",
        repo = "App",
        pkg = "com.lmproduce.stickersaudio",
        category = "Comunicación",
        description = "Crea stickers de WhatsApp con audio: envía el sticker y su nota de voz juntos."
    ),
    CatalogApp(
        name = "Car Audio DSP Pro",
        repo = "Car-audio-",
        pkg = "com.aistudio.caraudio.vxpqtz",
        category = "Audio",
        description = "Procesador de audio DSP profesional para el carro."
    ),
    CatalogApp(
        name = "LM Store",
        repo = "lm-store",
        pkg = "com.lmproduce.lmstore",
        category = "Herramientas",
        description = "La tienda oficial de aplicaciones de LM Produce."
    )
)
