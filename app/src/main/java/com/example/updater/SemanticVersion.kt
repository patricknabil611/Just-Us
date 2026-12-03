package com.example.updater

/**
 * Pure-Kotlin Semantic Version parser & comparator for GitHub release tags (e.g. `v1.2.0`, `1.2`,
 * `v2.0.0-beta.1`) compared against Android `BuildConfig.VERSION_NAME`.
 */
data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null,
) : Comparable<SemanticVersion> {

    override fun compareTo(other: SemanticVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)

        val aPre = preRelease
        val bPre = other.preRelease
        if (aPre == null && bPre == null) return 0
        // Stable release (no pre-release) is newer than a pre-release of the same X.Y.Z
        if (aPre == null) return 1
        if (bPre == null) return -1

        val aParts = aPre.split('.')
        val bParts = bPre.split('.')
        val maxLen = maxOf(aParts.size, bParts.size)
        for (i in 0 until maxLen) {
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

    fun formatted(): String = buildString {
        append(major).append('.').append(minor)
        if (patch != 0) {
            append('.').append(patch)
        }
        if (!preRelease.isNullOrBlank()) {
            append('-').append(preRelease)
        }
    }

    companion object {
        private val SEMVER_REGEX = Regex(
            """^[vV]?\s*(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?$""",
        )

        fun parse(raw: String): SemanticVersion? {
            val cleaned = raw.trim()
            if (cleaned.isEmpty()) return null
            val match = SEMVER_REGEX.matchEntire(cleaned) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: 0
            val patch = match.groupValues[3].toIntOrNull() ?: 0
            val pre = match.groupValues[4].takeIf { it.isNotBlank() }
            return SemanticVersion(major = major, minor = minor, patch = patch, preRelease = pre)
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
