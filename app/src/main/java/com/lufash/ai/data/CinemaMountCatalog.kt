package com.lufash.ai.data

import com.lufash.ai.model.CinemaCameraGear
import com.lufash.ai.model.CinemaLensGear

/**
 * Real-world cinema lens mount compatibility data (kept separate so CinemaGearCatalog stays untouched).
 * Only native or standard official adapter mounts are listed.
 */
object CinemaMountCatalog {
    private val cameraMounts: Map<String, Set<String>> = mapOf(
        "arri_alexa_35" to setOf("LPL", "PL"),
        "arri_alexa_mini_lf" to setOf("LPL", "PL"),
        "arri_alexa_65" to setOf("LPL"), // ARRI 65 XPL / LPL native large-format ecosystem
        "red_v_raptor" to setOf("PL", "EF"), // RF native + official PL / EF mounts
        "red_v_raptor_xl" to setOf("PL"), // Locking PL mount standard
        "sony_venice_2" to setOf("PL"), // E-mount + locking PL mount standard
        "sony_fx9" to setOf("PL", "EF"), // E-mount via standard PL/EF cinema adapters
        "bmd_ursa_cine_12k" to setOf("LPL", "PL", "EF"), // Interchangeable LPL / PL / EF mounts
        "bmd_ursa_mini_pro_12k" to setOf("PL", "EF"), // Interchangeable PL / EF mounts
        "panavision_millennium_dxl2" to setOf("PL", "LPL"), // PV / PL / LPL compatible rental system
        "imax_framing" to setOf("LPL", "PL", "EF"), // Framing preset only
    )

    private val cameraMountLabels: Map<String, String> = mapOf(
        "arri_alexa_35" to "LPL / PL",
        "arri_alexa_mini_lf" to "LPL / PL",
        "arri_alexa_65" to "LPL (65mm)",
        "red_v_raptor" to "RF · PL / EF",
        "red_v_raptor_xl" to "PL Mount",
        "sony_venice_2" to "PL Mount",
        "sony_fx9" to "E · PL / EF",
        "bmd_ursa_cine_12k" to "LPL / PL / EF",
        "bmd_ursa_mini_pro_12k" to "PL / EF",
        "panavision_millennium_dxl2" to "PV · PL / LPL",
        "imax_framing" to "Prompt Framing",
    )

    private val lensMounts: Map<String, Set<String>> = mapOf(
        "arri_signature_prime" to setOf("LPL"),
        "zeiss_supreme_prime" to setOf("PL"),
        "zeiss_cp3" to setOf("PL"),
        "cooke_s4i" to setOf("PL"),
        "cooke_s7i" to setOf("PL"),
        "canon_cne" to setOf("EF"),
        "canon_sumire_prime" to setOf("PL"),
        "sony_cinealta" to setOf("PL"),
        "angenieux_optimo" to setOf("LPL", "PL"),
        "leica_summilux_c" to setOf("PL"),
        "atlas_orion_anamorphic" to setOf("PL"),
        "red_pro_prime" to setOf("PL"),
    )

    fun getCameraMountLabel(camera: CinemaCameraGear): String =
        cameraMountLabels[camera.id] ?: "PL"

    fun getLensMountLabel(lens: CinemaLensGear): String =
        lensMounts[lens.id]?.joinToString(" / ") ?: "PL"

    fun isCompatible(camera: CinemaCameraGear, lens: CinemaLensGear): Boolean {
        val camSet = cameraMounts[camera.id] ?: return true
        val lensSet = lensMounts[lens.id] ?: return true
        return camSet.any { it in lensSet }
    }

    fun firstCompatibleLens(camera: CinemaCameraGear, lenses: List<CinemaLensGear>): CinemaLensGear? =
        lenses.firstOrNull { isCompatible(camera, it) }
}
