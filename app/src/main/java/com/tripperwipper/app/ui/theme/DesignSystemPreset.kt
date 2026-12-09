package com.tripperwipper.app.ui.theme

enum class DesignSystemPreset(val id: String, val displayName: String) {
    NORDIC_PRECISION("nordic_precision", "Nordic Precision"),
    MOTO_MINIMAL("moto_minimal", "Moto Minimal");

    companion object {
        fun fromId(id: String?): DesignSystemPreset =
            entries.firstOrNull { it.id == id } ?: NORDIC_PRECISION
    }
}
