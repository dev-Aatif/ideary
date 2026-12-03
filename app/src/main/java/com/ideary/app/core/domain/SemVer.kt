package com.ideary.app.core.domain

/**
 * Semantic Version parser and comparator supporting tags like `v1.2.3`, `1.2`, or `1.2.3-beta.1+42`.
 */
data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: List<String> = emptyList()
) : Comparable<SemVer> {

    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)

        // Stable release (empty preRelease) has higher precedence than any pre-release.
        if (preRelease.isEmpty() && other.preRelease.isEmpty()) return 0
        if (preRelease.isEmpty()) return 1
        if (other.preRelease.isEmpty()) return -1

        val count = minOf(preRelease.size, other.preRelease.size)
        for (i in 0 until count) {
            val a = preRelease[i]
            val b = other.preRelease[i]
            if (a == b) continue

            val aNum = a.toIntOrNull()
            val bNum = b.toIntOrNull()
            return when {
                aNum != null && bNum != null -> aNum.compareTo(bNum)
                aNum != null -> -1 // Numeric identifiers always have lower precedence than non-numeric.
                bNum != null -> 1
                else -> a.compareTo(b)
            }
        }
        return preRelease.size.compareTo(other.preRelease.size)
    }

    override fun toString(): String {
        val base = "$major.$minor.$patch"
        return if (preRelease.isEmpty()) base else "$base-${preRelease.joinToString(".")}"
    }

    companion object {
        private val SEMVER_REGEX = Regex("""^[vV]?(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?(?:\+.*)?$""")

        /**
         * Parses a version string into [SemVer], or returns null if malformed.
         */
        fun parse(raw: String): SemVer? {
            val trimmed = raw.trim()
            val match = SEMVER_REGEX.matchEntire(trimmed) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].ifEmpty { "0" }.toIntOrNull() ?: return null
            val patch = match.groupValues[3].ifEmpty { "0" }.toIntOrNull() ?: return null
            val preRaw = match.groupValues[4]
            val preRelease = if (preRaw.isEmpty()) {
                emptyList()
            } else {
                val parts = preRaw.split('.')
                if (parts.any { it.isEmpty() }) return null
                parts
            }
            return SemVer(major = major, minor = minor, patch = patch, preRelease = preRelease)
        }
    }
}
