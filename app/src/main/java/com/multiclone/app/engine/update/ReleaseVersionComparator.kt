package com.multiclone.app.engine.update

/**
 * GitHub Release 태그(예: v1.0.2, 1.2.0-rc.1)와 현재 앱 버전(BuildConfig.VERSION_NAME)을
 * 시맨틱 버전 기준으로 비교합니다.
 */
object ReleaseVersionComparator {

    data class ParsedVersion(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val preRelease: String?
    ) : Comparable<ParsedVersion> {
        override fun compareTo(other: ParsedVersion): Int {
            if (major != other.major) return major.compareTo(other.major)
            if (minor != other.minor) return minor.compareTo(other.minor)
            if (patch != other.patch) return patch.compareTo(other.patch)
            return when {
                preRelease == null && other.preRelease == null -> 0
                preRelease == null && other.preRelease != null -> 1
                preRelease != null && other.preRelease == null -> -1
                else -> comparePreRelease(preRelease!!, other.preRelease!!)
            }
        }

        private fun comparePreRelease(a: String, b: String): Int {
            val partsA = a.split(".")
            val partsB = b.split(".")
            val maxLen = maxOf(partsA.size, partsB.size)
            for (i in 0 until maxLen) {
                val pA = partsA.getOrNull(i) ?: return -1
                val pB = partsB.getOrNull(i) ?: return 1
                val numA = pA.toIntOrNull()
                val numB = pB.toIntOrNull()
                val cmp = when {
                    numA != null && numB != null -> numA.compareTo(numB)
                    numA != null -> -1
                    numB != null -> 1
                    else -> pA.compareTo(pB)
                }
                if (cmp != 0) return cmp
            }
            return 0
        }
    }

    fun normalizeTag(rawTag: String): String {
        return rawTag.trim().removePrefix("v").removePrefix("V")
    }

    fun parse(rawVersion: String): ParsedVersion? {
        val cleaned = normalizeTag(rawVersion).substringBefore("+")
        val mainAndPre = cleaned.split("-", limit = 2)
        val nums = mainAndPre[0].split(".")
        if (nums.isEmpty()) return null

        val major = nums.getOrNull(0)?.toIntOrNull() ?: return null
        val minor = nums.getOrNull(1)?.toIntOrNull() ?: 0
        val patch = nums.getOrNull(2)?.toIntOrNull() ?: 0
        val preRelease = mainAndPre.getOrNull(1)?.takeIf { it.isNotBlank() }

        return ParsedVersion(major, minor, patch, preRelease)
    }

    fun isNewer(remoteVersion: String, currentVersion: String): Boolean {
        val remote = parse(remoteVersion)
        val current = parse(currentVersion)
        if (remote != null && current != null) {
            return remote > current
        }
        return normalizeTag(remoteVersion) != normalizeTag(currentVersion)
    }
}
