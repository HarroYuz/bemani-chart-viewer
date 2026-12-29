package com.harroyuz.iidxchartviewer.data.remote.bjm

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** WebView's persistent CookieManager is the sole authority for BJM credentials. */
class BjmSessionManager private constructor(context: Context) {
    companion object {
        const val ORIGIN = "https://u.bjmania.com"
        const val HOST = "u.bjmania.com"

        private const val DEFAULT_REFERER = "$ORIGIN/"
        private const val XSRF_COOKIE_NAME = "XSRF-TOKEN"
        private const val COOKIE_SYNC_RETRY_COUNT = 8
        private const val COOKIE_SYNC_RETRY_DELAY_MS = 120L

        @Volatile private var instance: BjmSessionManager? = null

        fun getInstance(context: Context): BjmSessionManager =
            instance ?: synchronized(this) {
                instance ?: BjmSessionManager(context.applicationContext).also { instance = it }
            }
    }

    private val webViewCookieManager = CookieManager.getInstance().apply {
        setAcceptCookie(true)
    }
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val webViewRefreshLock = Any()
    private val sessionGate = BjmSessionGate()
    private val status = MutableStateFlow(BjmSessionStatus.UNVERIFIED)
    internal val sessionStatus = status.asStateFlow()
    internal fun updateStatus(next: BjmSessionStatus) { status.value = next }
    // All native authenticated operations, including cookie refresh and logout, share this lock.
    // Never wait for it on the UI thread: a refresh can require WebView main-thread callbacks.
    internal fun <T> withSession(block: () -> T): T {
        check(Looper.myLooper() != Looper.getMainLooper())
        return sessionGate.run(block)
    }
    internal fun beginLoginActivity(): Long = sessionGate.beginLogin()
    internal fun finishLoginActivity(token: Long) = sessionGate.finishLogin(token)
    internal fun allowsProbe(token: Long?): Boolean = sessionGate.allowsProbe(token)
    internal fun allowsScoreRequest(): Boolean = sessionGate.allowsScoreRequest()
    @Volatile private var referer = DEFAULT_REFERER
    @Volatile private var userAgent = ""

    private val interceptor = Interceptor { chain ->
        val original = chain.request()
        val builder = original.newBuilder()
        if (userAgent.isNotBlank() && original.header("User-Agent") == null) {
            builder.header("User-Agent", userAgent)
        }
        if (original.url.host == HOST && original.header("Referer") == null) {
            builder.header("Referer", referer)
        }
        if (original.url.host == HOST && original.url.isHttps && original.header("Cookie") == null) {
            // getCookie(url) applies the server's path, domain and expiry rules. Flattening a
            // root cookie string into a native jar loses those rules and can reintroduce stale values.
            webViewCookieManager.getCookie(original.url.toString())?.takeIf(String::isNotBlank)?.let {
                builder.header("Cookie", it)
            }
        }
        if (original.url.host == HOST && requiresCsrfHeaders(original.method)) {
            if (original.header("X-Requested-With") == null) {
                builder.header("X-Requested-With", "XMLHttpRequest")
            }
            if (original.header("X-XSRF-TOKEN") == null) {
                xsrfToken(original.url)?.takeIf(String::isNotBlank)?.let {
                    builder.header("X-XSRF-TOKEN", it)
                }
            }
        }
        val request = builder.build()
        val response = chain.proceed(request)
        BjmAuthDiagnostics.response(response)
        if (request.url.host == HOST) persistResponseCookies(request.url, response)
        response
    }

    private val client = OkHttpClient.Builder()
        // Do not forward the manually attached Cookie header to a redirected origin.
        // A login redirect is classified explicitly by the caller instead.
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor(interceptor)
        .build()

    /** A probe must use the cookies currently held by WebView, even before a request sync. */
    private val probeClient = client

    fun client(): OkHttpClient = client

    fun setUserAgent(value: String) {
        if (value.isNotBlank()) userAgent = value
    }

    fun setReferer(value: String) {
        val uri = Uri.parse(value.trim())
        val normalized = value.trim().takeIf { uri.getScheme() == "https" && uri.getHost() == HOST }
        if (!normalized.isNullOrBlank()) referer = normalized
    }

    fun syncFromWebViewCookieManager() { webViewCookieManager.flush() }

    fun hasWebViewCookies(): Boolean = listOf("/", "/api/auth/me", "/api/WebUI/GetIidxScores")
        .any { !webViewCookieManager.getCookie(ORIGIN + it).isNullOrBlank() }

    fun clearAllSession() {
        BjmAuthDiagnostics.event("session_clear explicit_logout=true")
        val paths = listOf("/", "/login", "/api", "/api/auth", "/api/auth/me", "/api/WebUI",
            "/api/WebUI/GetIidxScores", "/api/WebUI/GetDdrScores", "/api/WebUI/GetSdvxScores",
            "/api/WebUI/GetSdvxProfile", "/api/WebUI/GetGitadoraMBestScoreEx")
        val names = paths.flatMap { path -> webViewCookieManager.getCookie(ORIGIN + path).orEmpty().split(';') }
            .asSequence()
            .map(String::trim)
            .mapNotNull { item -> item.indexOf('=').takeIf { it > 0 }?.let { item.substring(0, it).trim() } }
            .distinct().toList()
        names.forEach { name ->
            paths.forEach { path ->
                val expiry = "$name=; Expires=Wed, 31 Dec 2000 23:59:59 GMT; Path=$path; Secure"
                webViewCookieManager.setCookie(ORIGIN, expiry)
                webViewCookieManager.setCookie(ORIGIN, "$expiry; Domain=$HOST")
                webViewCookieManager.setCookie(ORIGIN, "$expiry; Domain=bjmania.com")
            }
        }
        webViewCookieManager.flush()
        updateStatus(BjmSessionStatus.UNVERIFIED)
    }

    fun probeAuthMeWithWebViewCookies(): AuthCheckResult {
        BjmAuthDiagnostics.cookies("probe_before")
        val cookieHeader = readWebViewCookieHeaderWithWarmup("$ORIGIN/api/auth/me")
        BjmAuthDiagnostics.event("probe cookiePresent=${!cookieHeader.isNullOrBlank()}")
        if (cookieHeader.isNullOrBlank()) {
            BjmAuthDiagnostics.event("probe result=NO_COOKIE networkRequest=false")
            return AuthCheckResult(false, 0, 0, false, "")
        }
        val request = Request.Builder()
            .url("$ORIGIN/api/auth/me")
            .header("Accept", "application/json")
            .header("Cookie", cookieHeader)
            .get()
            .build()
        probeClient.newCall(request).execute().use { response ->
            webViewCookieManager.flush()
            syncFromWebViewCookieManager()
            return AuthCheckResult(
                success = response.isSuccessful,
                statusCode = response.code,
                cookieLength = cookieHeader.length,
                hadCookie = true,
                body = response.body?.string().orEmpty(),
                loginRedirect = isBjmLoginRedirect(request.url, response.header("Location"), response.code),
            )
        }
    }

    /**
     * Gives WebView one silent request to receive any refreshed session
     * cookies. This is intentionally blocking only the calling worker thread;
     * WebView creation and callbacks remain on the main thread.
     */
    fun refreshWebViewCookiesBlocking(timeoutMillis: Long = 8_000L): Boolean {
        if (Looper.myLooper() == Looper.getMainLooper()) return false
        BjmAuthDiagnostics.event("refresh start=true")
        synchronized(webViewRefreshLock) {
            val latch = CountDownLatch(1)
            val refreshed = AtomicBoolean(false)
            val finished = AtomicBoolean(false)
            val webViewRef = AtomicReference<WebView?>(null)
            val currentUserAgent = userAgent

            fun finish(success: Boolean) {
                if (!finished.compareAndSet(false, true)) return
                if (success) webViewCookieManager.flush()
                webViewRef.getAndSet(null)?.let { webView ->
                    webView.stopLoading()
                    webView.destroy()
                }
                BjmAuthDiagnostics.event("refresh finished=$success")
                BjmAuthDiagnostics.cookies("refresh_finished")
                refreshed.set(success)
                latch.countDown()
            }

            mainHandler.post {
                if (finished.get()) return@post
                try {
                    val webView = WebView(appContext)
                    webViewRef.set(webView)
                    webView.settings.javaScriptEnabled = true
                    webView.settings.domStorageEnabled = true
                    if (currentUserAgent.isNotBlank()) {
                        webView.settings.userAgentString = currentUserAgent
                    }
                    webViewCookieManager.setAcceptCookie(true)
                    webViewCookieManager.setAcceptThirdPartyCookies(webView, true)
                    webView.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String) {
                            super.onPageFinished(view, url)
                            BjmAuthDiagnostics.event("refresh pageFinished=${BjmAuthDiagnostics.page(url)}")
                            mainHandler.postDelayed({ finish(true) }, 200L)
                        }

                        override fun onReceivedError(
                            view: WebView,
                            request: WebResourceRequest,
                            error: WebResourceError,
                        ) {
                            super.onReceivedError(view, request, error)
                            if (request.isForMainFrame) {
                                BjmAuthDiagnostics.event("refresh mainFrameError=${error.errorCode}")
                                finish(false)
                            }
                        }
                    }
                    webView.loadUrl("$ORIGIN/api/auth/me", mapOf("Accept" to "application/json"))
                } catch (_: Throwable) {
                    finish(false)
                }
            }

            try {
                if (!latch.await(timeoutMillis, TimeUnit.MILLISECONDS)) {
                    BjmAuthDiagnostics.event("refresh timeout=true")
                    mainHandler.post { finish(false) }
                }
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
                mainHandler.post { finish(false) }
            }
            syncFromWebViewCookieManager()
            return refreshed.get()
        }
    }

    private fun requiresCsrfHeaders(method: String): Boolean =
        !method.equals("GET", ignoreCase = true) && !method.equals("HEAD", ignoreCase = true)

    private fun xsrfToken(url: HttpUrl): String? {
        val header = webViewCookieManager.getCookie(url.toString()) ?: return null
        return extractCookieValue(header, XSRF_COOKIE_NAME)
            ?.let { runCatching { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }.getOrNull() }
    }

    private fun persistResponseCookies(url: HttpUrl, response: Response) {
        response.headers("Set-Cookie").forEach { cookie ->
            webViewCookieManager.setCookie(url.toString(), cookie)
        }
        if (response.headers("Set-Cookie").isNotEmpty()) {
            webViewCookieManager.flush()
            BjmAuthDiagnostics.cookies("response_flushed")
        }
    }

    private fun readWebViewCookieHeaderWithWarmup(url: String): String? {
        repeat(COOKIE_SYNC_RETRY_COUNT + 1) { attempt ->
            webViewCookieManager.getCookie(url)?.takeIf(String::isNotBlank)?.let { return it }
            if (attempt < COOKIE_SYNC_RETRY_COUNT) SystemClock.sleep(COOKIE_SYNC_RETRY_DELAY_MS)
        }
        return null
    }

    private fun extractCookieValue(header: String, name: String): String? =
        header.split(';')
            .asSequence()
            .map(String::trim)
            .mapNotNull { item ->
                val separator = item.indexOf('=')
                if (separator > 0 && item.substring(0, separator).trim() == name) {
                    item.substring(separator + 1).trim()
                } else null
            }
            .firstOrNull()

    data class AuthCheckResult(
        val success: Boolean,
        val statusCode: Int,
        val cookieLength: Int,
        val hadCookie: Boolean,
        val body: String,
        val loginRedirect: Boolean = false,
    )
}
