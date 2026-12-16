/*
 * YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License
 */

package re.muwmix.yuma.constants

enum class VideoQuality(val maxHeight: Int?) {
    AUTO(null),
    Q_360P(360),
    Q_480P(480),
    Q_720P(720),
    Q_1080P(1080),
}

enum class VideoResizeMode {
    FIT,
    FILL,
}
