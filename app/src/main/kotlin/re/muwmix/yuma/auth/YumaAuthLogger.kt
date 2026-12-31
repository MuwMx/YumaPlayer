/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.auth

import android.util.Log
import re.muwmix.yuma.utils.GlobalLog

object YumaAuthLogger {
    const val TAG = "YumaAuth"

    fun log(isWarning: Boolean, message: String) {
        val safeMessage = message.replace('\n', ' ').replace('\r', ' ').take(512)
        if (isWarning) {
            Log.w(TAG, safeMessage)
            GlobalLog.append(Log.WARN, TAG, safeMessage)
        } else {
            Log.i(TAG, safeMessage)
            GlobalLog.append(Log.INFO, TAG, safeMessage)
        }
    }
}
