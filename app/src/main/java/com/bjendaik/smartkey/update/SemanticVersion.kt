package com.bjendaik.smartkey.update

/**
 * Semantic Versioning 2.0.0 comparator supporting pre-release labels (alpha/beta/rc).
 */
data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null
) : Comparable<SemanticVersion> {

    override fun compareTo(other: SemanticVersion): Int {
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch }).let {
            if (it != 0) return it
        }
        val a = preRelease
        val b = other.preRelease
        if (a == null && b == null) return 0
        if (a == null) return 1 // release > pre-release
        if (b == null) return -1
        val aParts = a.split(".")
        val bParts = b.split(".")
        val count = maxOf(aParts.size, bParts.size)
        for (i in 0 until count) {
            val pa = aParts.getOrNull(i) ?: return -1
            val pb = bParts.getOrNull(i) ?: return 1
            val na = pa.toIntOrNull()
            val nb = pb.toIntOrNull()
            val cmp = when {
                na != null && nb != null -> na.compareTo(nb)
                na != null -> -1
                nb != null -> 1
                else -> pa.compareTo(pb)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    companion object {
        private val semverRegex = Regex("^v?(\\d+)\\.(\\d+)\\.(\\d+)(?:-([0-9A-Za-z.-]+))?(?:\\+.*)?$")

        fun parse(raw: String): SemanticVersion? {
            val m = semverRegex.matchEntire(raw.trim()) ?: return null
            return SemanticVersion(
                major = m.groupValues[1].toIntOrNull() ?: return null,
                minor = m.groupValues[2].toIntOrNull() ?: return null,
                patch = m.groupValues[3].toIntOrNull() ?: return null,
                preRelease = m.groupValues[4].takeIf { it.isNotBlank() }
            )
        }
    }
}
