package com.example.data.update

/**
 * Robust semantic version representation and numerical comparison.
 * Handles forms like:
 * - "0.1.0", "v0.1.1", "1.0", "1", "0.1.10", "1.0.0-beta"
 * Numerically compares:
 * - 0.1.10 > 0.1.9
 * - 0.2.0 > 0.1.9
 * - 1.0.0 > 0.9.9
 * Strips leading "v" or "V" and tolerates missing minor/patch segments safely.
 */
data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val prerelease: String? = null
) : Comparable<SemVer> {

    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        // If core versions are equal, a stable release is newer than a prerelease
        if (prerelease == null && other.prerelease != null) return 1
        if (prerelease != null && other.prerelease == null) return -1
        if (prerelease != null && other.prerelease != null) return prerelease.compareTo(other.prerelease)
        return 0
    }

    override fun toString(): String {
        val base = "$major.$minor.$patch"
        return if (prerelease != null) "$base-$prerelease" else base
    }

    companion object {
        fun parse(raw: String?): SemVer? {
            if (raw.isNullOrBlank()) return null
            var clean = raw.trim()
            if (clean.startsWith("v", ignoreCase = true)) {
                clean = clean.substring(1).trim()
            }
            if (clean.isEmpty()) return null

            val prereleaseIndex = clean.indexOfAny(charArrayOf('-', '+'))
            val versionPart: String
            val prereleasePart: String?

            if (prereleaseIndex != -1) {
                versionPart = clean.substring(0, prereleaseIndex)
                prereleasePart = clean.substring(prereleaseIndex + 1).ifBlank { null }
            } else {
                versionPart = clean
                prereleasePart = null
            }

            val tokens = versionPart.split('.')
            val major = tokens.getOrNull(0)?.toIntOrNull() ?: return null
            val minor = tokens.getOrNull(1)?.toIntOrNull() ?: 0
            val patch = tokens.getOrNull(2)?.toIntOrNull() ?: 0

            return SemVer(
                major = major,
                minor = minor,
                patch = patch,
                prerelease = prereleasePart
            )
        }

        fun isNewer(candidate: String?, current: String?): Boolean {
            val candVer = parse(candidate) ?: return false
            val curVer = parse(current) ?: return false
            return candVer > curVer
        }
    }
}
