package com.tripperwipper.app.ble

/**
 * Supported encrypted-BLE motorcycle tripper profiles and their UI display constants.
 */
enum class BikeProfile(
    val id: String,
    val displayName: String,
    val shortName: String,
    val brandUpper: String,
    val companionSubtitle: String,
    val deviceLabel: String,
    val displayUnitName: String,
    val refuelSubtitle: String,
    val settingsSubtitle: String,
    val displayPrefsTitle: String
) {
    ROYAL_ENFIELD_HUNTER_350(
        id = "re_hunter_350",
        displayName = "Royal Enfield Hunter 350 (Tripper)",
        shortName = "Hunter 350",
        brandUpper = "ROYAL ENFIELD",
        companionSubtitle = "Royal Enfield Tripper Pod Companion",
        deviceLabel = "RE_DISP",
        displayUnitName = "Tripper Pod",
        refuelSubtitle = "Hunter 350 Refuel Log • km/L Efficiency",
        settingsSubtitle = "System Permissions & Tripper Pod Preferences",
        displayPrefsTitle = "Tripper Pod Display Preferences"
    ),
    KTM_390_ADV_GEN3(
        id = "ktm_390_adv_gen3",
        displayName = "KTM 390 Adventure (Gen-3 BCCU)",
        shortName = "KTM 390 Adv",
        brandUpper = "KTM 390 ADV",
        companionSubtitle = "KTM 390 Adv Gen-3 TFT Companion",
        deviceLabel = "KTM BCCU",
        displayUnitName = "KTM TFT",
        refuelSubtitle = "KTM 390 Adv Refuel Log • km/L Efficiency",
        settingsSubtitle = "System Permissions & KTM TFT Preferences",
        displayPrefsTitle = "KTM TFT Display Preferences"
    );

    companion object {
        fun fromId(id: String?): BikeProfile =
            entries.firstOrNull { it.id == id } ?: ROYAL_ENFIELD_HUNTER_350
    }
}
