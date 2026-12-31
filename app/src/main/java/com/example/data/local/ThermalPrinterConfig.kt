package com.example.data.local

enum class PrinterConnectionType(
    val labelEs: String,
    val descriptionEs: String
) {
    NONE(
        labelEs = "Sin configurar",
        descriptionEs = "No hay impresora activa. Las ventas se guardarán en Facturas No Impresas."
    ),
    BLUETOOTH(
        labelEs = "Bluetooth Inalámbrica",
        descriptionEs = "Impresora térmica portátil/escritorio vinculada por Bluetooth (ESC/POS)."
    ),
    NETWORK_TCP(
        labelEs = "Red Wi-Fi / LAN (IP)",
        descriptionEs = "Impresora térmica instalada en red local mediante IP y puerto TCP (ej. 9100)."
    ),
    SYSTEM_PRINT(
        labelEs = "Impresora del Dispositivo",
        descriptionEs = "Servicio de impresión instalado en Android (Wi-Fi Direct, Mopria o servicio del fabricante)."
    );

    companion object {
        fun fromKey(key: String?): PrinterConnectionType {
            return entries.firstOrNull { it.name.equals(key?.trim(), ignoreCase = true) } ?: NONE
        }
    }
}

enum class ThermalRollType(
    val labelEs: String,
    val shortLabelEs: String,
    val descriptionEs: String,
    val recommendedHeatLevel: Int
) {
    STANDARD_WHITE(
        labelEs = "Térmico Estándar Blanco",
        shortLabelEs = "Estándar",
        descriptionEs = "Papel térmico común de 55-65 g/m² para comprobantes diarios.",
        recommendedHeatLevel = 1
    ),
    BPA_FREE_HIGH_SENSITIVITY(
        labelEs = "Térmico Libre de BPA (Alta Sensibilidad)",
        shortLabelEs = "Libre BPA",
        descriptionEs = "Papel ecológico de impresión rápida y contraste nítido de larga duración.",
        recommendedHeatLevel = 0
    ),
    TWO_PLY_COPY(
        labelEs = "Térmico con Copia (2 Capas)",
        shortLabelEs = "Con Copia",
        descriptionEs = "Rollo térmico químico/duplicado que requiere mayor intensidad térmica.",
        recommendedHeatLevel = 2
    ),
    ADHESIVE_LABEL(
        labelEs = "Térmico Adhesivo / Etiqueta",
        shortLabelEs = "Adhesivo",
        descriptionEs = "Rollo continuo o troquelado autoadhesivo para control de puesto.",
        recommendedHeatLevel = 2
    );

    companion object {
        fun fromKey(key: String?): ThermalRollType {
            return entries.firstOrNull { it.name.equals(key?.trim(), ignoreCase = true) }
                ?: STANDARD_WHITE
        }
    }
}

enum class ThermalRollSize(
    val widthMm: Int,
    val labelEs: String,
    val columnsPerLine: Int,
    val pdfWidthPoints: Int,
    val bitmapWidthPx: Int,
    val qrSizePx: Int,
    val thermalHeadDotsWidth: Int
) {
    MM_58(
        widthMm = 58,
        labelEs = "58 mm (Estándar Portátil)",
        columnsPerLine = 32,
        pdfWidthPoints = 164,
        bitmapWidthPx = 540,
        qrSizePx = ImmutableQrPrintSpec.LOCKED_THERMAL_DOTS_SIZE,
        thermalHeadDotsWidth = 384
    ),
    MM_76(
        widthMm = 76,
        labelEs = "76 mm (Mediano POS)",
        columnsPerLine = 42,
        pdfWidthPoints = 215,
        bitmapWidthPx = 680,
        qrSizePx = ImmutableQrPrintSpec.LOCKED_THERMAL_DOTS_SIZE,
        thermalHeadDotsWidth = 512
    ),
    MM_80(
        widthMm = 80,
        labelEs = "80 mm (Escritorio Estándar)",
        columnsPerLine = 48,
        pdfWidthPoints = 226,
        bitmapWidthPx = 760,
        qrSizePx = ImmutableQrPrintSpec.LOCKED_THERMAL_DOTS_SIZE,
        thermalHeadDotsWidth = 576
    ),
    MM_112(
        widthMm = 112,
        labelEs = "112 mm (Ancho / Reportes)",
        columnsPerLine = 64,
        pdfWidthPoints = 317,
        bitmapWidthPx = 960,
        qrSizePx = ImmutableQrPrintSpec.LOCKED_THERMAL_DOTS_SIZE,
        thermalHeadDotsWidth = 832
    );

    companion object {
        fun fromKey(key: String?): ThermalRollSize {
            return entries.firstOrNull { it.name.equals(key?.trim(), ignoreCase = true) } ?: MM_58
        }
    }
}

enum class PrinterDensity(
    val labelEs: String,
    val escPosBoldEmphasis: Boolean
) {
    LIGHT("Clara (Ahorro)", false),
    NORMAL("Normal", false),
    DARK("Oscura (Alto Contraste)", true);

    companion object {
        fun fromKey(key: String?): PrinterDensity {
            return entries.firstOrNull { it.name.equals(key?.trim(), ignoreCase = true) } ?: NORMAL
        }
    }
}

enum class ThermalTicketPrintStyle(
    val labelEs: String,
    val shortLabelEs: String,
    val descriptionEs: String
) {
    CLASSIC_POS(
        labelEs = "1. Clásico POS",
        shortLabelEs = "Clásico POS",
        descriptionEs = "Encabezado limpio con separadores simples, listado claro de números y bloque QR inferior."
    ),
    EXECUTIVE_FRAMED(
        labelEs = "2. Ejecutivo Enmarcado",
        shortLabelEs = "Ejecutivo",
        descriptionEs = "Cabecera destacada con bordes dobles, ficha superior de Rifa/Puesto/Vendedor y sello oficial."
    ),
    COMPACT_EXPRESS(
        labelEs = "3. Compacto Ahorro",
        shortLabelEs = "Compacto",
        descriptionEs = "Diseño condensado de alta velocidad y máximo ahorro de papel térmico."
    );

    companion object {
        fun fromKey(key: String?): ThermalTicketPrintStyle {
            return entries.firstOrNull { it.name.equals(key?.trim(), ignoreCase = true) } ?: CLASSIC_POS
        }
    }
}

enum class BoothLogoPosition(
    val labelEs: String,
    val shortLabelEs: String
) {
    TOP_CENTER("Arriba Centro", "Centro"),
    TOP_LEFT("Arriba Izquierda", "Izquierda"),
    TOP_RIGHT("Arriba Derecha", "Derecha"),
    HIDDEN("Ocultar Logo", "Oculto");

    companion object {
        fun fromKey(key: String?): BoothLogoPosition {
            return entries.firstOrNull { it.name.equals(key?.trim(), ignoreCase = true) } ?: TOP_CENTER
        }
    }
}

enum class BoothLogoSize(
    val labelEs: String,
    val shortLabelEs: String,
    val scaleFactor: Float,
    val previewCenterDp: Int,
    val previewSideDp: Int
) {
    SMALL("Pequeño (70%)", "Pequeño", 0.70f, 34, 30),
    MEDIUM("Mediano (100%)", "Mediano", 1.00f, 48, 42),
    LARGE("Grande (135%)", "Grande", 1.35f, 64, 54),
    EXTRA_LARGE("Extra Grande (170%)", "Extra", 1.70f, 80, 64);

    companion object {
        fun fromKey(key: String?): BoothLogoSize {
            return entries.firstOrNull { it.name.equals(key?.trim(), ignoreCase = true) } ?: MEDIUM
        }
    }
}

enum class BoothLogoColorMode(
    val labelEs: String,
    val shortLabelEs: String,
    val descriptionEs: String
) {
    ORIGINAL(
        labelEs = "Original",
        shortLabelEs = "Original",
        descriptionEs = "Mantiene los colores y tonos originales del logo."
    ),
    MONOCHROME(
        labelEs = "Monocromático",
        shortLabelEs = "Monocromático",
        descriptionEs = "Convierte el logo a blanco y negro de alto contraste para impresión térmica."
    );

    companion object {
        fun fromKey(key: String?): BoothLogoColorMode {
            return entries.firstOrNull { it.name.equals(key?.trim(), ignoreCase = true) } ?: ORIGINAL
        }
    }
}

enum class ReceiptPrintFont(
    val key: String,
    val labelEs: String,
    val shortLabelEs: String,
    val escPosCompactFontB: Boolean
) {
    MONO(
        key = "MONO",
        labelEs = "1. Monoespacio POS",
        shortLabelEs = "Mono",
        escPosCompactFontB = false
    ),
    SANS(
        key = "SANS",
        labelEs = "2. Moderna Sans",
        shortLabelEs = "Sans",
        escPosCompactFontB = false
    ),
    SERIF(
        key = "SERIF",
        labelEs = "3. Clásica Serif",
        shortLabelEs = "Serif",
        escPosCompactFontB = false
    ),
    GROTESK(
        key = "GROTESK",
        labelEs = "4. Geométrica POS",
        shortLabelEs = "Grotesk",
        escPosCompactFontB = false
    ),
    CONDENSED(
        key = "CONDENSED",
        labelEs = "5. Condensada Ticket",
        shortLabelEs = "Condensada",
        escPosCompactFontB = true
    );

    companion object {
        fun fromKey(key: String?): ReceiptPrintFont {
            val normalized = key?.trim()?.uppercase()
            return entries.firstOrNull { it.key == normalized || it.name == normalized } ?: MONO
        }
    }
}

data class ThermalPrinterConfig(
    val connectionType: PrinterConnectionType = PrinterConnectionType.NONE,
    val printerName: String = "",
    val bluetoothAddress: String = "",
    val networkHost: String = "",
    val networkPort: Int = 9100,
    val paperRollType: ThermalRollType = ThermalRollType.STANDARD_WHITE,
    val paperRollSize: ThermalRollSize = ThermalRollSize.MM_58,
    val printDensity: PrinterDensity = PrinterDensity.NORMAL,
    val printStyle: ThermalTicketPrintStyle = ThermalTicketPrintStyle.CLASSIC_POS,
    val logoPosition: BoothLogoPosition = BoothLogoPosition.TOP_CENTER,
    val logoSize: BoothLogoSize = BoothLogoSize.MEDIUM,
    val logoColorMode: BoothLogoColorMode = BoothLogoColorMode.ORIGINAL,
    val soldItemFontSizeSp: Int = 18,
    val printFooter: Boolean = true,
    val copiesCount: Int = 1,
    val feedLinesAfterPrint: Int = 3,
    val autoCut: Boolean = true,
    val printQrCode: Boolean = true,
    val printLogoHeader: Boolean = true,
    val openCashDrawer: Boolean = false,
    val autoPrintOnSale: Boolean = true,
    val characterEncoding: String = "CP850",
    val ticketIdNoticeText: String = DEFAULT_TICKET_ID_NOTICE
) {
    companion object {
        const val DEFAULT_TICKET_ID_NOTICE = "Conserve el ID No impreso para cobros"
    }

    val isConfigured: Boolean
        get() = when (connectionType) {
            PrinterConnectionType.NONE -> false
            PrinterConnectionType.BLUETOOTH -> bluetoothAddress.isNotBlank()
            PrinterConnectionType.NETWORK_TCP -> networkHost.isNotBlank() && networkPort in 1..65535
            PrinterConnectionType.SYSTEM_PRINT -> true
        }

    val displayName: String
        get() = when (connectionType) {
            PrinterConnectionType.NONE -> "Sin impresora configurada"
            PrinterConnectionType.BLUETOOTH -> printerName.ifBlank {
                if (bluetoothAddress.isNotBlank()) "BT $bluetoothAddress" else "Impresora Bluetooth"
            }
            PrinterConnectionType.NETWORK_TCP -> printerName.ifBlank {
                if (networkHost.isNotBlank()) "$networkHost:$networkPort" else "Impresora de Red"
            }
            PrinterConnectionType.SYSTEM_PRINT -> printerName.ifBlank { "Servicio de Impresión Android" }
        }

    val shortSpecSummary: String
        get() = "${paperRollSize.widthMm}mm • ${paperRollType.shortLabelEs} • ${printStyle.shortLabelEs} • Nº ${soldItemFontSizeSp}sp"
}

data class DiscoveredPrinterDevice(
    val id: String,
    val name: String,
    val connectionType: PrinterConnectionType,
    val addressOrHost: String,
    val port: Int = 9100,
    val detail: String = ""
)

/**
 * System-locked, immutable QR printing specification for physical tickets.
 * Guarantees crisp, reliably scannable medium QR output with fixed physical size, fixed module
 * thickness, fixed pure B&W threshold, and a dedicated monospace caption font that CANNOT be
 * modified by any user print-style, typography, font-size, paper-roll-size, or print-density setting.
 */
object ImmutableQrPrintSpec {
    /** Fixed native thermal size in 203-DPI dots (240 dots = 30.0mm = exact 3x3 cm square) — uniform across ALL tickets and rolls. */
    const val LOCKED_THERMAL_DOTS_SIZE: Int = 240

    /** Fixed physical QR print size in millimeters (30mm x 30mm = 3x3 cm) — cannot be modified by any user or role. */
    const val LOCKED_PHYSICAL_SIZE_MM: Int = 30

    /** Fixed PDF vector QR size in PostScript points (85 pt = 29.99mm = 3x3 cm) for Android System Print. */
    const val LOCKED_PDF_QR_SIZE_PT: Float = 85f

    /** QR printing on original physical tickets is permanently enabled and non-modifiable by any user. */
    const val LOCKED_PRINT_QR_ENABLED: Boolean = true

    /** Fixed ESC/POS fallback module size (~3x3 cm on 203-DPI heads; legacy fallback only; primary ESC/POS uses uniform 240-dot raster QR). */
    const val LOCKED_ESC_POS_MODULE_SIZE: Int = 7

    /** Fixed QR quiet zone border in modules for reliable optical scanner detection while minimizing external vertical paper margins. */
    const val LOCKED_QUIET_ZONE_MODULES: Int = 2

    /** Fixed binary luminance midpoint so PrinterDensity (LIGHT/NORMAL/DARK) never bloats or thins QR modules. */
    const val LOCKED_RASTER_LUMINANCE_THRESHOLD: Double = 128.0

    /** Fixed physical height in 203-DPI thermal dots for the dedicated QR verification caption text. */
    const val LOCKED_CAPTION_HEIGHT_DOTS: Float = 26f

    /** Dedicated immutable font key used exclusively for the printed QR verification caption. */
    const val LOCKED_QR_FONT_KEY: String = "MONO"

    /**
     * Exact canvas pixel size on a receipt bitmap that maps 1:1 to [LOCKED_THERMAL_DOTS_SIZE] (3x3 cm) on a
     * 203-DPI thermal head, keeping the physical QR size 100% identical across 58/76/80/112mm rolls.
     */
    fun lockedBitmapQrSizePx(rollSize: ThermalRollSize): Int {
        val ratioOfRoll = LOCKED_THERMAL_DOTS_SIZE.toFloat() / rollSize.thermalHeadDotsWidth.toFloat()
        return (rollSize.bitmapWidthPx * ratioOfRoll).toInt().coerceIn(160, rollSize.bitmapWidthPx - 48)
    }

    /**
     * Exact canvas pixel font size for the dedicated QR caption so its physical printed size stays
     * identical regardless of user font family, font size, style, density, or paper roll width.
     */
    fun lockedBitmapCaptionSizePx(rollSize: ThermalRollSize): Float {
        val ratioOfRoll = LOCKED_CAPTION_HEIGHT_DOTS / rollSize.thermalHeadDotsWidth.toFloat()
        return (rollSize.bitmapWidthPx * ratioOfRoll).coerceIn(22f, 38f)
    }
}

