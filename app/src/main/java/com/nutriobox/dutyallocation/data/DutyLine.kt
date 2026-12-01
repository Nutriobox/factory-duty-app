package com.nutriobox.dutyallocation.data

/**
 * The daily duty lines a present worker can be assigned to.
 *
 * These are hard-coded for now. Adding a line is a one-line change here; when
 * you want supervisors to manage them without a code change, this moves to the
 * database.
 */
enum class DutyLine(val displayName: String) {
    MOMO("Momo"),
    CRUMBING("Crumbing"),
    BIRYANI_ROOM("Biryani Room"),
    HOT_SECTION_GRAVY("Hot Section - Gravy"),
    PARANTHA("Parantha"),
    OVEN("Oven"),
    BUTCHERY("Butchery"),
    DOUGH_KNEADING_MASALA("Dough Kneading & Masala"),
    PROCESSING_PRODUCTION("Processing Production"),
    CUTTING_CHOPPING_PEELING("Cutting, Chopping & Peeling"),
    DAHI_PANEER_PLANT("Dahi & Paneer Plant"),
    MAINTENANCE("Maintenance"),
    CHILLER("Chiller"),
    DECANTING("Decanting"),
    PRODUCTION_PACKAGING("Production Packaging"),
    DRY_STORE("Dry Store"),
    COLD_ROOM("Cold Room"),
    HOUSEKEEPING("Housekeeping"),
    SECURITY("Security"),
    CLOUD_KITCHEN("Cloud Kitchen"),
    QUALITY_EXECS("Quality Execs"),
    LINE_SUPERVISORS("Line Supervisors (Production)"),
    PRODUCTION_EXEC("Production Exec"),
    LAB("Lab");

    companion object {
        fun fromName(value: String?): DutyLine? = entries.firstOrNull { it.name == value }
    }
}
