package com.repertoireaudit.app.util

object DataNormalizer {
    
    /**
     * Normalize a title for matching: lowercase, trim, remove punctuation.
     */
    fun normalizeTitle(title: String): String {
        if (title.isBlank()) return ""
        // Lowercase and trim
        var t = title.lowercase().trim()
        // Remove common punctuation
        t = t.replace(Regex("[^\\w\\s]"), "")
        // Collapse multiple spaces
        t = t.replace(Regex("\\s+"), " ")
        return t
    }

    /**
     * Normalize a person/entity name for matching.
     */
    fun normalizeName(name: String): String {
        return normalizeTitle(name)
    }

    /**
     * Safely parse a float from string.
     */
    fun parseFloat(value: String?, default: Double = 0.0): Double {
        if (value.isNullOrBlank()) return default
        return value.replace("%", "").trim().toDoubleOrNull() ?: default
    }
}
