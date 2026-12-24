package tech.hawkon.pinshift.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

object AppLinks {
    const val REPOSITORY = "https://github.com/HawkonS/PinShift"
    const val RELEASES = "https://github.com/HawkonS/PinShift/releases"
    const val README = "$REPOSITORY/blob/main/README.md"
    const val ISSUES = "$REPOSITORY/issues"
    const val CONTACT_EMAIL = "pinshift@mail.hawkon.tech"
    const val CONTRIBUTING = "$REPOSITORY/blob/main/CONTRIBUTING.md"
    const val THIRD_PARTY_NOTICES = "$REPOSITORY/blob/main/docs/THIRD_PARTY_NOTICES.md"
    const val BAIDU_MAP_HOME = "https://lbsyun.baidu.com/"
    const val BAIDU_MAP_ANDROID_GUIDE = "https://lbsyun.baidu.com/faq/api?title=androidsdk"
    const val LICENSE = "https://www.gnu.org/licenses/agpl-3.0.txt"
}

fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // No browser is available; the link stays visible as text where relevant.
    } catch (_: Throwable) {
        // Never crash because an external app is unavailable.
    }
}
