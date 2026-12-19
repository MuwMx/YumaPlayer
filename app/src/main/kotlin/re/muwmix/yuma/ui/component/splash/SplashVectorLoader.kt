/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.ui.component.splash

import android.content.Context
import android.graphics.Path
import androidx.core.graphics.PathParser
import org.xmlpull.v1.XmlPullParser

object SplashVectorLoader {
    private val pathCache = HashMap<Int, Path>()

    fun loadPath(context: Context, resId: Int): Path {
        pathCache[resId]?.let { return it }

        val combinedPath = Path()
        val parser = try {
            context.resources.getXml(resId)
        } catch (_: Exception) {
            pathCache[resId] = combinedPath
            return combinedPath
        }
        try {
            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG && parser.name == "path") {
                    for (i in 0 until parser.attributeCount) {
                        val attrName = parser.getAttributeName(i)
                        if (attrName == "pathData" || attrName == "android:pathData") {
                            val pathData = parser.getAttributeValue(i)
                            if (!pathData.isNullOrBlank()) {
                                try {
                                    combinedPath.addPath(PathParser.createPathFromPathData(pathData))
                                } catch (_: Exception) {
                                }
                            }
                            break
                        }
                    }
                }
                eventType = parser.next()
            }
        } catch (_: Exception) {
        } finally {
            parser.close()
        }

        pathCache[resId] = combinedPath
        return combinedPath
    }
}
