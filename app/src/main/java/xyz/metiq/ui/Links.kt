package xyz.metiq.ui

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import xyz.metiq.BuildConfig

const val SUPPORT_URL = "https://metiq-xyz.github.io/android-app/support.html"
const val FEEDBACK_URL =
    "https://github.com/metiq-xyz/android-app/issues/new?template=feedback.yml"
const val DEVELOPER_NAME = "Federico Luzzi"
const val DEVELOPER_X_HANDLE = "fedeluz_"
const val DESIGNER_NAME = "Cristina Gatti"
const val DESIGNER_X_HANDLE = "gattic_"

private fun viewIntent(url: String): Intent =
    Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(viewIntent(url))
    }
}

fun openUrlWithFallback(context: Context, primary: String, fallback: String) {
    val ok = runCatching { context.startActivity(viewIntent(primary)) }.isSuccess
    if (!ok) runCatching { context.startActivity(viewIntent(fallback)) }
}

fun openXProfile(context: Context, handle: String) = openUrl(context, "https://x.com/$handle")

fun openStoreRating(context: Context) {
    openUrlWithFallback(
        context,
        BuildConfig.STORE_RATE_URL,
        BuildConfig.STORE_RATE_FALLBACK_URL,
    )
}
