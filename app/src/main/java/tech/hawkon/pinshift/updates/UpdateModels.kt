package tech.hawkon.pinshift.updates

/** Semantic version used for comparing GitHub release tags with the installed app. */
data class UpdateVersion(
    val major: Long,
    val minor: Long,
    val patch: Long,
) : Comparable<UpdateVersion> {
    override fun compareTo(other: UpdateVersion): Int =
        compareValuesBy(this, other, UpdateVersion::major, UpdateVersion::minor, UpdateVersion::patch)

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        fun parse(text: String): UpdateVersion? {
            val parts = Regex("^[vV]?(\\d+)\\.(\\d+)\\.(\\d+)$")
                .matchEntire(text.trim())
                ?.groupValues
                ?: return null
            return UpdateVersion(
                major = parts[1].toLongOrNull() ?: return null,
                minor = parts[2].toLongOrNull() ?: return null,
                patch = parts[3].toLongOrNull() ?: return null,
            )
        }
    }
}

data class ReleaseApk(
    val url: String,
    val name: String,
    val size: Long,
    val sha256: String? = null,
)

data class ReleaseInfo(
    val version: UpdateVersion,
    val notes: String,
    val pageUrl: String,
    val apk: ReleaseApk? = null,
)

enum class UpdatePhase {
    IDLE,
    CHECKING,
    CURRENT,
    AVAILABLE,
    DOWNLOADING,
    VERIFYING,
    READY,
    ERROR,
}

data class UpdateState(
    val visible: Boolean = false,
    val phase: UpdatePhase = UpdatePhase.IDLE,
    val release: ReleaseInfo? = null,
    val noRelease: Boolean = false,
    val downloaded: Long = 0L,
    val total: Long = 0L,
    val error: String? = null,
)

class UpdateException(message: String) : Exception(message)
