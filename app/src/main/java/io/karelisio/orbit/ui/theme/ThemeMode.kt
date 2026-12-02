package io.karelisio.orbit.ui.theme

/** Thème choisi dans Réglages (propre au téléphone). */
enum class ThemeMode(val label: String) {
    SYSTEM("Système"),
    LIGHT("Clair"),
    DARK("Sombre");

    /** Thème sombre effectif, compte tenu du réglage système. */
    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }
}
