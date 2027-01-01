package com.xadar.app.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.annotation.StringRes
import com.xadar.app.BuildConfig
import com.xadar.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val latestTag: String?) : UpdateState
    data class Available(val release: ReleaseInfo) : UpdateState
    /** [progress] 0..1, or null when the size is unknown. */
    data class Downloading(val release: ReleaseInfo, val progress: Float?) : UpdateState
    /** Android shows its own "Update this app?" screen and replaces the app when accepted. */
    data class Installing(val release: ReleaseInfo) : UpdateState
    /** The user must allow this app to install apps (Android setting), then it carries on. */
    data class NeedsInstallPermission(val release: ReleaseInfo) : UpdateState
    /** [message] may take [detail] as its %1$s. */
    data class Failed(@StringRes val message: Int, val detail: String = "", val release: ReleaseInfo? = null) : UpdateState
}

/** True when there is something to act on, not just the outcome of a check. */
val UpdateState.isActionable: Boolean
    get() = this is UpdateState.Available || this is UpdateState.Downloading || this is UpdateState.Installing ||
        this is UpdateState.NeedsInstallPermission || (this is UpdateState.Failed && release != null)

/**
 * Checks GitHub releases of [BuildConfig.UPDATE_REPO] for a newer version, downloads its APK
 * and hands it to Android's package installer. Android itself verifies that the new APK is
 * signed with the same key as the installed app, so only genuine releases can update it.
 */
class Updater private constructor(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val prefs = context.getSharedPreferences("app_update", Context.MODE_PRIVATE)
    private var job: Job? = null
    private var opening: Job? = null

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _autoCheck = MutableStateFlow(prefs.getBoolean(KEY_AUTO, true))
    /** The user's "Check automatically" switch. */
    val autoCheck: StateFlow<Boolean> = _autoCheck.asStateFlow()

    fun setAutoCheck(on: Boolean) {
        _autoCheck.value = on
        prefs.edit().putBoolean(KEY_AUTO, on).apply()
    }

    /**
     * The check each time the app is opened, if switched on. It works in the background: an update
     * already found stays on offer meanwhile, and being offline is not reported.
     */
    fun checkOnOpen() {
        val before = _state.value
        if (!_autoCheck.value || job?.isActive == true || opening?.isActive == true) return
        if (before.isActionable && before !is UpdateState.Available) return
        opening = scope.launch {
            try {
                // Unless the user has started something else by now.
                _state.compareAndSet(before, find())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "check failed", e)
            }
        }
    }

    private var leftBriefly = 0L

    /** The app itself opens another one, such as the browser; coming back soon is not a new opening. */
    fun leavingBriefly() {
        leftBriefly = SystemClock.elapsedRealtime()
    }

    /** True once after [leavingBriefly], if that was less than ten minutes ago. */
    fun isBackSoon(): Boolean {
        val left = leftBriefly
        leftBriefly = 0L
        return left != 0L && SystemClock.elapsedRealtime() - left < 10 * 60_000L
    }

    fun check() {
        if (job?.isActive == true) return
        opening?.cancel()
        job = scope.launch {
            _state.value = UpdateState.Checking
            _state.value = try {
                find()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "check failed", e)
                UpdateState.Failed(R.string.update_check_failed, reason(e))
            }
        }
    }

    private suspend fun find(): UpdateState {
        val release = withContext(Dispatchers.IO) { latest() }
        return when {
            release == null -> UpdateState.UpToDate(null)
            Releases.isNewer(release, BuildConfig.VERSION_CODE) -> UpdateState.Available(release)
            else -> UpdateState.UpToDate(release.tag)
        }
    }

    fun downloadAndInstall(release: ReleaseInfo) {
        if (job?.isActive == true) return
        opening?.cancel()
        if (!canInstall()) {
            _state.value = UpdateState.NeedsInstallPermission(release)
            return
        }
        job = scope.launch {
            _state.value = UpdateState.Downloading(release, 0f)
            try {
                withContext(Dispatchers.IO) {
                    val apk = persistently { download(release) }
                    _state.value = UpdateState.Installing(release)
                    install(apk)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "update failed", e)
                _state.value = UpdateState.Failed(R.string.update_failed, reason(e), release)
            }
        }
    }

    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** The Android screen where the user allows this app to install its updates. */
    fun installPermissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))

    /** Back from that screen: carry on if the permission was granted. */
    fun resumeAfterPermission() {
        (state.value as? UpdateState.NeedsInstallPermission)?.let { if (canInstall()) downloadAndInstall(it.release) }
    }

    /** Called by [InstallResultReceiver] with the installer's result. */
    internal fun onInstallResult(status: Int, message: String?) {
        val release = (state.value as? UpdateState.Installing)?.release
        _state.value = when (status) {
            PackageInstaller.STATUS_SUCCESS -> return // the process is replaced by the new version
            PackageInstaller.STATUS_FAILURE_ABORTED -> release?.let { UpdateState.Available(it) } ?: UpdateState.Idle
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                UpdateState.Failed(R.string.update_signature_conflict, release = release)
            else -> UpdateState.Failed(R.string.update_install_failed, message ?: "status $status", release)
        }
    }

    private suspend fun download(release: ReleaseInfo): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // only ever keep one downloaded APK
        val target = File(dir, "update-${release.versionCode}.apk")
        val part = File(dir, target.name + ".part")
        val conn = Http.open(release.apkUrl)
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSize.takeIf { it > 0 }
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var lastPct = -1
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val pct = total?.let { (done * 100 / it).toInt() } ?: -1
                        if (pct != lastPct) {
                            lastPct = pct
                            _state.value = UpdateState.Downloading(release, total?.let { done.toFloat() / it })
                        }
                    }
                    if (total != null && done != total) throw IOException("Download incomplete ($done of $total bytes)")
                }
            }
        } finally {
            conn.disconnect()
        }
        if (!part.renameTo(target)) throw IOException("Could not save the download")
        return target
    }

    private fun install(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            // Mutable, because the installer adds the result to the intent.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val intent = Intent(context, InstallResultReceiver::class.java).setPackage(context.packageName)
            session.commit(PendingIntent.getBroadcast(context, sessionId, intent, flags).intentSender)
        }
    }

    /**
     * GitHub's API answers only 60 times an hour per internet address, and mobile networks share one
     * between many phones. The website has no such limit, so it is asked when the API refuses.
     */
    private suspend fun latest(): ReleaseInfo? = try {
        Releases.parseLatest(latestReleaseJson())
    } catch (e: IOException) {
        Log.w(TAG, "API did not answer, asking the website", e)
        persistently { Releases.fromPage(latestPageTarget(), BuildConfig.UPDATE_REPO) }
    }

    /** Where the website forwards "latest" to. */
    private fun latestPageTarget(): String? {
        val conn = Http.open(LATEST_PAGE)
        try {
            conn.instanceFollowRedirects = false
            return when (val code = conn.responseCode) {
                HttpURLConnection.HTTP_MOVED_PERM, HttpURLConnection.HTTP_MOVED_TEMP -> conn.getHeaderField("Location")
                HttpURLConnection.HTTP_NOT_FOUND -> null
                else -> throw IOException("GitHub answered HTTP $code")
            }
        } finally {
            conn.disconnect()
        }
    }

    /** Tries three times, as mobile connections drop now and then. */
    private suspend fun <T> persistently(attempt: suspend () -> T): T {
        repeat(2) { i ->
            try {
                return attempt()
            } catch (e: IOException) {
                Log.w(TAG, "trying again", e)
                delay(1_500L * (i + 1))
            }
        }
        return attempt()
    }

    private fun reason(e: Exception): String = when (e) {
        is UnknownHostException -> context.getString(R.string.update_no_connection)
        is SocketTimeoutException -> context.getString(R.string.update_slow)
        else -> e.message ?: e.javaClass.simpleName
    }

    private fun latestReleaseJson(): String {
        val conn = Http.open(LATEST_URL)
        try {
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            return when (val code = conn.responseCode) {
                HttpURLConnection.HTTP_OK -> conn.inputStream.use { it.readBytes().decodeToString() }
                HttpURLConnection.HTTP_NOT_FOUND -> "{}" // no release published yet
                else -> throw IOException("GitHub answered HTTP $code")
            }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val TAG = "Updater"
        private const val KEY_AUTO = "auto_check"
        private const val LATEST_PAGE = "https://github.com/${BuildConfig.UPDATE_REPO}/releases/latest"
        private const val LATEST_URL = "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest"

        @Volatile private var instance: Updater? = null

        /** One per process, so a download survives leaving the screen. */
        fun get(context: Context): Updater = instance ?: synchronized(this) {
            instance ?: Updater(context.applicationContext).also { instance = it }
        }
    }
}

internal object Http {
    fun open(url: String): HttpURLConnection {
        require(url.startsWith("https://")) { "Refusing a non-HTTPS URL" }
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true // GitHub redirects downloads to its CDN (HTTPS → HTTPS)
            setRequestProperty("User-Agent", "Xadar-Android/${BuildConfig.VERSION_NAME}")
        }
    }
}

/** Receives the package installer's result and asks the user to confirm when Android needs it. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                intent.getParcelableExtra(Intent.EXTRA_INTENT)
            }
            confirm?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return
        }
        Updater.get(context).onInstallResult(status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
    }
}
