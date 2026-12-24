package tech.hawkon.pinshift.updates

import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tech.hawkon.pinshift.BuildConfig
import tech.hawkon.pinshift.util.AppLinks
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private const val RELEASE_API = "https://api.github.com/repos/HawkonS/PinShift/releases/latest"

internal class GitHubReleaseSource {
    suspend fun latest(): ReleaseInfo? {
        val connection = URL(RELEASE_API).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "PinShift/${BuildConfig.VERSION_NAME}")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            when (connection.responseCode) {
                404 -> return null
                403, 429 -> throw UpdateException("GitHub 暂时限制了更新请求，请稍后再试。")
                200 -> Unit
                else -> throw UpdateException("检查更新失败（HTTP ${connection.responseCode}）。")
            }
            val body = connection.inputStream.bufferedReader().use { reader ->
                val text = StringBuilder()
                val buffer = CharArray(8192)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    text.append(buffer, 0, count)
                    if (text.length > MAX_RESPONSE_CHARS) {
                        throw UpdateException("更新信息过大，无法解析。")
                    }
                }
                text.toString()
            }
            return parseRelease(body)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (timeout: SocketTimeoutException) {
            throw UpdateException("连接 GitHub 超时，请检查网络后重试。")
        } catch (failure: UpdateException) {
            throw failure
        } catch (_: IOException) {
            throw UpdateException("无法连接 GitHub，请检查网络后重试。")
        } finally {
            connection.disconnect()
        }
    }

    private fun parseRelease(body: String): ReleaseInfo? {
        val release = try {
            releaseJson.decodeFromString<ApiRelease>(body)
        } catch (_: IllegalArgumentException) {
            throw UpdateException("GitHub 返回的更新信息格式有误，请稍后重试。")
        }
        if (release.draft || release.prerelease) return null
        val version = UpdateVersion.parse(release.tag)
            ?: throw UpdateException("最新发布版本号格式无法识别。")
        val pageUrl = release.page.takeIf { it.startsWith("${AppLinks.RELEASES}/tag/") }
            ?: AppLinks.RELEASES
        val candidates = release.assets.filter { asset ->
            asset.name.endsWith(".apk", ignoreCase = true) &&
                asset.size > 0 &&
                !asset.name.contains("debug", ignoreCase = true) &&
                asset.url.startsWith("${AppLinks.RELEASES}/download/")
        }
        val chosenName = chooseApkAsset(
            names = candidates.map { it.name },
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
        )
        val chosen = candidates.firstOrNull { it.name == chosenName }
        val apk = chosen?.let { asset ->
            val sha256 = asset.digest
                ?.takeIf { Regex("sha256:[a-fA-F0-9]{64}").matches(it) }
                ?.substringAfter(':')
            ReleaseApk(
                url = asset.url,
                name = asset.name,
                size = asset.size,
                sha256 = sha256,
            )
        }
        return ReleaseInfo(
            version = version,
            notes = release.body.orEmpty().trim(),
            pageUrl = pageUrl,
            apk = apk,
        )
    }
}

/**
 * Picks an APK that can run on this device. A single asset may be universal
 * (contains all ABIs); when several assets exist, prefer one matching a
 * supported ABI, then an explicitly universal asset, and never guess another
 * ABI's package.
 */
internal fun chooseApkAsset(names: List<String>, supportedAbis: List<String>): String? {
    if (names.isEmpty()) return null
    if (names.size == 1) return names.first()
    for (abi in supportedAbis) {
        names.firstOrNull { assetMatchesAbi(it, abi) }?.let { return it }
    }
    return names.firstOrNull { it.contains("universal", ignoreCase = true) }
}

private fun assetMatchesAbi(name: String, abi: String): Boolean {
    val normalized = name.lowercase()
    return when (abi.lowercase()) {
        "arm64-v8a", "arm64" -> normalized.contains("arm64")
        "armeabi-v7a", "armeabi" -> normalized.contains("armeabi") || normalized.contains("armv7")
        "x86_64", "x64" -> normalized.contains("x86_64") || normalized.contains("x64")
        "x86" -> (normalized.contains("x86") || normalized.contains("x86_32")) &&
            !normalized.contains("x86_64")
        else -> normalized.contains(abi.lowercase())
    }
}

@Serializable
private data class ApiRelease(
    @SerialName("tag_name") val tag: String,
    @SerialName("html_url") val page: String = "",
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<ApiAsset> = emptyList(),
)

@Serializable
private data class ApiAsset(
    val name: String,
    @SerialName("browser_download_url") val url: String,
    val size: Long = 0L,
    val digest: String? = null,
)

private val releaseJson = Json { ignoreUnknownKeys = true }
private const val MAX_RESPONSE_CHARS = 2_000_000
