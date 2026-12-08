package com.example.updater

/**
 * Pure-Kotlin version parser & comparator for GitHub release tags (e.g. `v26.06.26.1`,
 * `26.06.26.0`, `v1.2.0`, `1.2`, `v2.0.0-beta.1`) compared against Android `BuildConfig.VERSION_NAME`.
 */
data class SemanticVersion(
    val segments: List<Int>,
    val preRelease: String? = null,
    private val rawFormatted: String? = null,
) : Comparable<SemanticVersion> {

    val major: Int get() = segments.getOrElse(0) { 0 }
    val minor: Int get() = segments.getOrElse(1) { 0 }
    val patch: Int get() = segments.getOrElse(2) { 0 }

    override fun compareTo(other: SemanticVersion): Int {
        val maxLen = maxOf(segments.size, other.segments.size)
        for (i in 0 until maxLen) {
            val a = segments.getOrElse(i) { 0 }
            val b = other.segments.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }

        val aPre = preRelease
        val bPre = other.preRelease
        if (aPre == null && bPre == null) return 0
        // Stable release (no pre-release) is newer than a pre-release of the same numeric version
        if (aPre == null) return 1
        if (bPre == null) return -1

        val aParts = aPre.split('.')
        val bParts = bPre.split('.')
        val maxPreLen = maxOf(aParts.size, bParts.size)
        for (i in 0 until maxPreLen) {
            if (i >= aParts.size) return -1
            if (i >= bParts.size) return 1
            val aPart = aParts[i]
            val bPart = bParts[i]
            val aNum = aPart.toIntOrNull()
            val bNum = bPart.toIntOrNull()
            val cmp = when {
                aNum != null && bNum != null -> aNum.compareTo(bNum)
                aNum != null -> -1 // Numeric identifiers have lower precedence than non-numeric
                bNum != null -> 1
                else -> aPart.compareTo(bPart)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    fun formatted(): String {
        if (!rawFormatted.isNullOrBlank()) return rawFormatted
        return buildString {
            append(segments.joinToString("."))
            if (!preRelease.isNullOrBlank()) {
                append('-').append(preRelease)
            }
        }
    }

    companion object {
        private val VERSION_REGEX = Regex(
            """^[vV]?\s*(\d+(?:\.\d+)*)(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?$""",
        )

        fun parse(raw: String): SemanticVersion? {
            val cleaned = raw.trim()
            if (cleaned.isEmpty()) return null
            val match = VERSION_REGEX.matchEntire(cleaned) ?: return null
            val numericPart = match.groupValues[1]
            val segments = numericPart.split('.').map { it.toIntOrNull() ?: return null }
            if (segments.isEmpty()) return null
            val pre = match.groupValues[2].takeIf { it.isNotBlank() }
            val normalizedDisplay = if (pre != null) "$numericPart-$pre" else numericPart
            return SemanticVersion(
                segments = segments,
                preRelease = pre,
                rawFormatted = normalizedDisplay,
            )
        }

        /**
         * Returns true strictly when [remoteTag] represents a newer version than [installedVersion].
         */
        fun isNewerVersion(remoteTag: String, installedVersion: String): Boolean {
            val remote = parse(remoteTag) ?: return false
            val installed = parse(installedVersion) ?: return false
            return remote > installed
        }
    }
}
