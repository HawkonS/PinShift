package tech.hawkon.pinshift.updates

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tech.hawkon.pinshift.BuildConfig
import java.io.File
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

private const val UPDATE_DIRECTORY = "updates"
private const val APK_MIME = "application/vnd.android.package-archive"

class UpdateViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Context = application.applicationContext
    private val source = GitHubReleaseSource()
    private val _state = MutableStateFlow(UpdateState())
    val state = _state.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    fun open() {
        _state.update { it.copy(visible = true) }
        check()
    }

    fun dismiss() {
        _state.update { it.copy(visible = false) }
    }

    fun check() {
        if (checkJob?.isActive == true || downloadJob?.isActive == true) return
        val previousPhase = _state.value.phase
        val previousRelease = _state.value.release
        _state.update {
            it.copy(
                phase = UpdatePhase.CHECKING,
                release = null,
                noRelease = false,
                error = null,
                downloaded = 0L,
                total = 0L,
            )
        }
        checkJob = viewModelScope.launch {
            try {
                val latest = withContext(Dispatchers.IO) { source.latest() }
                val newer = latest != null && latest.version > currentVersion()
                val readyFile = if (
                    newer &&
                    previousPhase == UpdatePhase.READY &&
                    previousRelease != null &&
                    latest.version == previousRelease.version
                ) {
                    apkFile(latest.version).takeIf { it.isFile }
                } else {
                    null
                }
                _state.update {
                    it.copy(
                        phase = when {
                            !newer -> UpdatePhase.CURRENT
                            readyFile != null -> UpdatePhase.READY
                            else -> UpdatePhase.AVAILABLE
                        },
                        release = latest.takeIf { newer },
                        noRelease = latest == null,
                        error = null,
                        downloaded = readyFile?.length() ?: 0L,
                        total = readyFile?.length() ?: 0L,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                val readyRelease = previousRelease
                if (
                    previousPhase == UpdatePhase.READY &&
                    readyRelease != null &&
                    apkFile(readyRelease.version).isFile
                ) {
                    val readyFile = apkFile(readyRelease.version)
                    _state.update {
                        it.copy(
                            phase = UpdatePhase.READY,
                            release = readyRelease,
                            downloaded = readyFile.length(),
                            total = readyFile.length(),
                            error = null,
                        )
                    }
                    return@launch
                }
                _state.update {
                    it.copy(
                        phase = UpdatePhase.ERROR,
                        release = null,
                        error = failure.message ?: "检查更新失败，请稍后重试。",
                    )
                }
            }
        }
    }

    fun download() {
        val release = _state.value.release ?: return
        val apk = release.apk ?: return
        if (downloadJob?.isActive == true) return
        _state.update {
            it.copy(
                phase = UpdatePhase.DOWNLOADING,
                downloaded = 0L,
                total = apk.size,
                error = null,
            )
        }
        downloadJob = viewModelScope.launch {
            val directory = File(appContext.cacheDir, UPDATE_DIRECTORY).apply { mkdirs() }
            val partial = File(directory, "PinShift-${release.version}.apk.part")
            val target = apkFile(release.version)
            try {
                withContext(Dispatchers.IO) { downloadApk(apk, partial) }
                _state.update { it.copy(phase = UpdatePhase.VERIFYING) }
                withContext(Dispatchers.IO) { verifyApk(partial, release) }
                withContext(Dispatchers.IO) {
                    if (target.exists()) target.delete()
                    if (!partial.renameTo(target)) throw UpdateException("无法保存安装包，请重试。")
                }
                _state.update {
                    it.copy(
                        phase = UpdatePhase.READY,
                        downloaded = target.length(),
                        total = target.length(),
                        error = null,
                    )
                }
            } catch (cancelled: CancellationException) {
                withContext(Dispatchers.IO) { partial.delete() }
                throw cancelled
            } catch (failure: Throwable) {
                withContext(Dispatchers.IO) { partial.delete() }
                _state.update {
                    it.copy(
                        phase = UpdatePhase.ERROR,
                        downloaded = 0L,
                        error = failure.message ?: "下载安装包失败，请重试。",
                    )
                }
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        val release = _state.value.release
        if (release != null) {
            with(appContext) {
                File(File(cacheDir, UPDATE_DIRECTORY), "PinShift-${release.version}.apk.part").delete()
            }
        }
        _state.update {
            it.copy(
                phase = if (it.release != null) UpdatePhase.AVAILABLE else UpdatePhase.IDLE,
                downloaded = 0L,
                total = 0L,
                error = null,
            )
        }
    }

    fun install() {
        val release = _state.value.release ?: return
        val file = apkFile(release.version)
        if (!file.isFile) {
            _state.update { it.copy(phase = UpdatePhase.ERROR, error = "安装包不存在，请重新下载。") }
            return
        }
        try {
            if (!appContext.packageManager.canRequestPackageInstalls()) {
                _state.update {
                    it.copy(error = "请先允许「移点」安装未知来源应用，返回后再次点击“安装”。")
                }
                appContext.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${appContext.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                return
            }
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.updates",
                file,
            )
            _state.update { it.copy(error = null) }
            appContext.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, APK_MIME)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (failure: Throwable) {
            _state.update {
                it.copy(error = "无法启动安装：${failure.message ?: "未知错误"}")
            }
        }
    }

    private fun apkFile(version: UpdateVersion): File =
        File(File(appContext.cacheDir, UPDATE_DIRECTORY), "PinShift-$version.apk")

    private suspend fun downloadApk(apk: ReleaseApk, target: File) {
        val connection = URL(apk.url).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "PinShift/${BuildConfig.VERSION_NAME}")
            connection.setRequestProperty("Accept", "application/octet-stream")
            val code = connection.responseCode
            if (code !in 200..299) {
                throw UpdateException(
                    when (code) {
                        403, 429 -> "GitHub 暂时限制了下载请求，请稍后再试。"
                        404 -> "找不到安装包下载地址。"
                        else -> "下载失败（HTTP $code）。"
                    },
                )
            }
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: apk.size
            _state.update { it.copy(total = total) }
            if (target.exists()) target.delete()
            var lastPublished = 0L
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloaded += count
                        if (downloaded - lastPublished >= 256 * 1024) {
                            lastPublished = downloaded
                            _state.update { it.copy(downloaded = downloaded) }
                        }
                    }
                    output.flush()
                    _state.update { it.copy(downloaded = downloaded, total = total) }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyApk(file: File, release: ReleaseInfo) {
        val apk = release.apk ?: throw UpdateException("该版本没有可下载的安装包。")
        if (!file.isFile) throw UpdateException("下载的安装包不存在。")
        if (apk.size > 0 && file.length() != apk.size) {
            throw UpdateException("安装包大小不一致，请重新下载。")
        }
        apk.sha256?.let { expected ->
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(expected, ignoreCase = true)) {
                throw UpdateException("安装包校验失败，请重新下载。")
            }
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val pm = appContext.packageManager
        val installed = pm.getPackageInfo(appContext.packageName, flags)
        val candidate = pm.getPackageArchiveInfo(file.absolutePath, flags)
            ?: throw UpdateException("下载的文件不是有效的安装包。")
        if (candidate.packageName != appContext.packageName) {
            throw UpdateException("安装包的应用包名与当前应用不一致。")
        }
        val installedCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            installed.longVersionCode
        } else {
            installed.versionCode.toLong()
        }
        val candidateCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            candidate.longVersionCode
        } else {
            candidate.versionCode.toLong()
        }
        val installedVersion = UpdateVersion.parse(installed.versionName.orEmpty().substringBefore("-"))
            ?: throw UpdateException("无法识别当前应用版本。")
        val candidateVersion = UpdateVersion.parse(candidate.versionName.orEmpty())
            ?: throw UpdateException("无法识别安装包版本。")
        if (candidateVersion != release.version ||
            candidateVersion <= installedVersion ||
            candidateCode <= installedCode
        ) {
            throw UpdateException("安装包版本不匹配或低于当前版本。")
        }
        if (signerDigests(installed).isEmpty() || signerDigests(installed) != signerDigests(candidate)) {
            throw UpdateException("安装包签名与当前应用不一致。")
        }
    }

    private fun signerDigests(info: PackageInfo): Set<String> {
        @Suppress("DEPRECATION")
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        }
        return signatures.orEmpty().map { signature ->
            MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
                .joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    private fun currentVersion(): UpdateVersion =
        UpdateVersion.parse(
            BuildConfig.VERSION_NAME.substringBefore('-').substringBefore('+'),
        ) ?: UpdateVersion(1, 0, 0)
}
