/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.flaccore

import java.util.logging.Level
import java.util.logging.Logger

class FlacLogger(private val tag: String) {
    private val logger = Logger.getLogger(tag)

    fun d(message: String) {
        logger.log(Level.FINE, message)
        sink?.invoke(PRIORITY_DEBUG, tag, message)
    }

    fun i(message: String) {
        logger.log(Level.INFO, message)
        sink?.invoke(PRIORITY_INFO, tag, message)
    }

    fun w(message: String) {
        logger.log(Level.WARNING, message)
        sink?.invoke(PRIORITY_WARN, tag, message)
    }

    fun e(message: String) {
        logger.log(Level.SEVERE, message)
        sink?.invoke(PRIORITY_ERROR, tag, message)
    }

    companion object {
        // Android log priority values, mirrored here: flaccore is pure Kotlin/JVM.
        private const val PRIORITY_DEBUG = 3
        private const val PRIORITY_INFO = 4
        private const val PRIORITY_WARN = 5
        private const val PRIORITY_ERROR = 6

        @Volatile
        var sink: ((priority: Int, tag: String, message: String) -> Unit)? = null
    }
}
