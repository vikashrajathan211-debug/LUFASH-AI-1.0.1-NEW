package com.lufash.ai.data

import com.lufash.ai.R
import com.lufash.ai.model.CinemaCameraGear
import com.lufash.ai.model.CinemaLensGear
import com.lufash.ai.model.CinemaLensPreset
import kotlin.math.abs

object CinemaGearCatalog {
    val LENS_PRESETS = listOf(
        CinemaLensPreset("14", "14mm", "Ultra-wide — vast landscapes, tight interiors", 114),
        CinemaLensPreset("24", "24mm", "Wide — establishing shots with subject", 84),
        CinemaLensPreset("35", "35mm", "Director's lens — natural, most scenes", 63),
        CinemaLensPreset("50", "50mm", "Standard — sees like the human eye", 46),
        CinemaLensPreset("85", "85mm", "Portrait — close-ups, soft bokeh", 28),
        CinemaLensPreset("135", "135mm", "Telephoto — distant, compressed look", 18),
    )

    fun closestPreset(selectedMm: Int): CinemaLensPreset {
        LENS_PRESETS.firstOrNull { it.mm.toIntOrNull() == selectedMm }?.let { return it }
        return LENS_PRESETS.minByOrNull { abs((it.mm.toIntOrNull() ?: 35) - selectedMm) }
            ?: LENS_PRESETS[2]
    }

    val LENSES = listOf(
        CinemaLensGear(
            id = "arri_signature_prime",
            brand = "ARRI",
            model = "Signature Prime",
            photographedLabel = "15mm T1.8",
            primaryFocalMm = 35,
            availableFocalLengthsMm = listOf(12, 15, 18, 21, 25, 29, 35, 40, 47, 58, 75, 95, 125, 150, 200, 280),
            tStopLabel = "T1.8–T2.8",
            formatLabel = "Large Format · LPL",
            drawableRes = R.drawable.lens_arri_signature_prime,
            sourceAttribution = "Official ARRI product photo",
        ),
        CinemaLensGear(
            id = "zeiss_supreme_prime",
            brand = "ZEISS",
            model = "Supreme Prime",
            photographedLabel = "85mm T1.5",
            primaryFocalMm = 85,
            availableFocalLengthsMm = listOf(15, 18, 21, 25, 29, 35, 40, 50, 65, 85, 100, 135, 150, 200),
            tStopLabel = "T1.5–T2.2",
            formatLabel = "Full Frame · PL",
            drawableRes = R.drawable.lens_zeiss_supreme_prime,
            sourceAttribution = "AbelCine product photo",
        ),
        CinemaLensGear(
            id = "zeiss_cp3",
            brand = "ZEISS",
            model = "CP.3",
            photographedLabel = "18mm T2.9",
            primaryFocalMm = 18,
            availableFocalLengthsMm = listOf(15, 18, 21, 25, 28, 35, 50, 85, 100, 135),
            tStopLabel = "T2.1–T2.9",
            formatLabel = "Full Frame · PL",
            drawableRes = R.drawable.lens_zeiss_cp3,
            sourceAttribution = "AbelCine product photo",
        ),
        CinemaLensGear(
            id = "cooke_s4i",
            brand = "Cooke",
            model = "S4/i",
            photographedLabel = "100mm T2.0",
            primaryFocalMm = 100,
            availableFocalLengthsMm = listOf(12, 14, 16, 18, 21, 25, 27, 32, 35, 40, 50, 65, 75, 100, 135, 150, 180, 300),
            tStopLabel = "T2.0",
            formatLabel = "Super 35 · PL",
            drawableRes = R.drawable.lens_cooke_s4,
            sourceAttribution = "Official Cooke Optics photo",
        ),
        CinemaLensGear(
            id = "cooke_s7i",
            brand = "Cooke",
            model = "S7/i",
            photographedLabel = "27mm T2.0",
            primaryFocalMm = 50,
            availableFocalLengthsMm = listOf(16, 18, 21, 25, 27, 32, 40, 50, 65, 75, 100, 135, 180, 300),
            tStopLabel = "T2.0",
            formatLabel = "Full Frame Plus · PL",
            drawableRes = R.drawable.lens_cooke_s7,
            sourceAttribution = "CVP product photo",
        ),
        CinemaLensGear(
            id = "canon_cne",
            brand = "Canon",
            model = "CN-E",
            photographedLabel = "50mm T1.3 L F",
            primaryFocalMm = 50,
            availableFocalLengthsMm = listOf(14, 20, 24, 35, 50, 85, 135),
            tStopLabel = "T1.3–T3.1",
            formatLabel = "Full Frame · EF",
            drawableRes = R.drawable.lens_canon_cne,
            sourceAttribution = "Official Canon product photo",
        ),
        CinemaLensGear(
            id = "canon_sumire_prime",
            brand = "Canon",
            model = "Sumire Prime",
            photographedLabel = "50mm T1.3 FP X",
            primaryFocalMm = 50,
            availableFocalLengthsMm = listOf(14, 20, 24, 35, 50, 85, 135),
            tStopLabel = "T1.3–T3.1",
            formatLabel = "Full Frame · PL",
            drawableRes = R.drawable.lens_canon_sumire,
            sourceAttribution = "Official Canon product photo",
        ),
        CinemaLensGear(
            id = "sony_cinealta",
            brand = "Sony",
            model = "CineAlta",
            photographedLabel = "SCL-PK6 Set",
            primaryFocalMm = 35,
            availableFocalLengthsMm = listOf(20, 25, 35, 50, 85, 135),
            tStopLabel = "T2.0",
            formatLabel = "Super 35 · PL",
            drawableRes = R.drawable.lens_sony_cinealta,
            sourceAttribution = "SPECTRAtech authorized Sony photo",
        ),
        CinemaLensGear(
            id = "angenieux_optimo",
            brand = "Angénieux",
            model = "Optimo Prime",
            photographedLabel = "18mm + Full Set",
            primaryFocalMm = 18,
            availableFocalLengthsMm = listOf(18, 21, 24, 28, 32, 40, 50, 60, 75, 100, 135, 200),
            tStopLabel = "T1.8–T2.2",
            formatLabel = "Full Frame · LPL / PL",
            drawableRes = R.drawable.lens_angenieux_optimo,
            sourceAttribution = "AbelCine product photo",
        ),
        CinemaLensGear(
            id = "leica_summilux_c",
            brand = "Leica",
            model = "Summilux-C",
            photographedLabel = "21–50mm T1.4 Set",
            primaryFocalMm = 35,
            availableFocalLengthsMm = listOf(16, 18, 21, 25, 29, 35, 40, 50, 65, 75, 100, 135),
            tStopLabel = "T1.4",
            formatLabel = "Super 35 · PL",
            drawableRes = R.drawable.lens_leica_summilux_c,
            sourceAttribution = "ServiceVision rental photo",
        ),
        CinemaLensGear(
            id = "atlas_orion_anamorphic",
            brand = "Atlas",
            model = "Orion Anamorphic",
            photographedLabel = "18mm T2.0",
            primaryFocalMm = 18,
            availableFocalLengthsMm = listOf(18, 21, 25, 28, 32, 40, 50, 65, 80, 100, 135, 200),
            tStopLabel = "T2.0 (200mm T3.2)",
            formatLabel = "2x Anamorphic · PL",
            drawableRes = R.drawable.lens_atlas_orion,
            sourceAttribution = "Official Atlas Lens Co. photo",
        ),
        CinemaLensGear(
            id = "red_pro_prime",
            brand = "RED",
            model = "Pro Prime",
            photographedLabel = "Prime Set",
            primaryFocalMm = 35,
            availableFocalLengthsMm = listOf(18, 25, 35, 50, 85, 100, 300),
            tStopLabel = "T1.8 (300mm T2.9)",
            formatLabel = "Super 35 · PL",
            drawableRes = R.drawable.lens_red_pro_prime,
            sourceAttribution = "HDGear archive photo",
        ),
    )

    val CAMERAS = listOf(
        CinemaCameraGear(
            id = "arri_alexa_35",
            brand = "ARRI",
            model = "Alexa 35",
            sensorSummary = "Super 35 · 4.6K · 27.99 × 19.22 mm",
            drawableRes = R.drawable.cam_arri_alexa_35,
            sourceAttribution = "AbelCine product photo",
        ),
        CinemaCameraGear(
            id = "arri_alexa_mini_lf",
            brand = "ARRI",
            model = "Alexa Mini LF",
            sensorSummary = "Large Format · 4.5K · 36.70 × 25.54 mm",
            drawableRes = R.drawable.cam_arri_alexa_mini_lf,
            sourceAttribution = "Wikimedia Commons",
        ),
        CinemaCameraGear(
            id = "arri_alexa_65",
            brand = "ARRI",
            model = "Alexa 65",
            sensorSummary = "65mm Large Format · 54.12 × 25.58 mm",
            drawableRes = R.drawable.cam_arri_alexa_65,
            sourceAttribution = "Official ARRI Rental photo",
        ),
        CinemaCameraGear(
            id = "red_v_raptor",
            brand = "RED",
            model = "V-Raptor",
            sensorSummary = "VistaVision 8K VV · 40.96 × 21.60 mm",
            drawableRes = R.drawable.cam_red_v_raptor,
            sourceAttribution = "Official RED docs photo",
        ),
        CinemaCameraGear(
            id = "red_v_raptor_xl",
            brand = "RED",
            model = "V-Raptor XL",
            sensorSummary = "Super 35 · 8K S35 · 26.21 × 13.82 mm",
            drawableRes = R.drawable.cam_red_v_raptor_xl,
            sourceAttribution = "Wikimedia Commons",
        ),
        CinemaCameraGear(
            id = "sony_venice_2",
            brand = "Sony",
            model = "VENICE 2",
            sensorSummary = "Full-Frame · 8.6K · 35.9 × 24.0 mm",
            drawableRes = R.drawable.cam_sony_venice_2,
            sourceAttribution = "AbelCine product photo",
        ),
        CinemaCameraGear(
            id = "sony_fx9",
            brand = "Sony",
            model = "FX9",
            sensorSummary = "Full-Frame · 6K · 35.7 × 18.8 mm",
            drawableRes = R.drawable.cam_sony_fx9,
            sourceAttribution = "Wikimedia Commons",
            darkPhotoBackdrop = true,
        ),
        CinemaCameraGear(
            id = "bmd_ursa_cine_12k",
            brand = "Blackmagic",
            model = "URSA Cine 12K",
            sensorSummary = "Large Format · 12K · 36.0 × 24.0 mm",
            drawableRes = R.drawable.cam_bmd_ursa_cine_12k,
            sourceAttribution = "Official Blackmagic Design photo",
        ),
        CinemaCameraGear(
            id = "bmd_ursa_mini_pro_12k",
            brand = "Blackmagic",
            model = "URSA Mini Pro 12K",
            sensorSummary = "Super 35 · 12K · 27.03 × 14.25 mm",
            drawableRes = R.drawable.cam_bmd_ursa_mini_pro_12k,
            sourceAttribution = "Official Blackmagic Design photo",
        ),
        CinemaCameraGear(
            id = "panavision_millennium_dxl2",
            brand = "Panavision",
            model = "Millennium DXL2",
            sensorSummary = "Large Format · 8K VV · 40.96 × 21.60 mm",
            drawableRes = R.drawable.cam_panavision_dxl2,
            sourceAttribution = "Official Panavision product photo",
        ),
        CinemaCameraGear(
            id = "imax_framing",
            brand = "IMAX",
            model = "Cinema Framing",
            sensorSummary = "Emulated monumental cinema framing (prompt instruction only)",
            drawableRes = null,
            sourceAttribution = "Prompt-emulated framing preset",
        ),
    )

    fun findLens(id: String?): CinemaLensGear =
        LENSES.firstOrNull { it.id == id } ?: LENSES.first()

    fun findCamera(id: String?): CinemaCameraGear =
        CAMERAS.firstOrNull { it.id == id } ?: CAMERAS.first()
}
