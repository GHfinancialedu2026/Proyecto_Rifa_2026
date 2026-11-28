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
        qrSizePx = 300,
        thermalHeadDotsWidth = 384
    ),
    MM_76(
        widthMm = 76,
        labelEs = "76 mm (Mediano POS)",
        columnsPerLine = 42,
        pdfWidthPoints = 215,
        bitmapWidthPx = 680,
        qrSizePx = 360,
        thermalHeadDotsWidth = 512
    ),
    MM_80(
        widthMm = 80,
        labelEs = "80 mm (Escritorio Estándar)",
        columnsPerLine = 48,
        pdfWidthPoints = 226,
        bitmapWidthPx = 760,
        qrSizePx = 390,
        thermalHeadDotsWidth = 576
    ),
    MM_112(
        widthMm = 112,
        labelEs = "112 mm (Ancho / Reportes)",
        columnsPerLine = 64,
        pdfWidthPoints = 317,
        bitmapWidthPx = 960,
        qrSizePx = 450,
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
