/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.lyrics.language

import android.content.Context
import androidx.datastore.preferences.core.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import re.muwmix.yuma.ai.AiLyricsTranslator
import re.muwmix.yuma.ai.AiServiceConfig
import re.muwmix.yuma.constants.AiApiKeyKey
import re.muwmix.yuma.constants.AiApiValidationStatus
import re.muwmix.yuma.constants.AiApiValidationStatusKey
import re.muwmix.yuma.constants.AiCustomEndpointKey
import re.muwmix.yuma.constants.AiCustomModelKey
import re.muwmix.yuma.constants.AiProvider
import re.muwmix.yuma.constants.AiProviderKey
import re.muwmix.yuma.constants.AiSelectedModelKey
import re.muwmix.yuma.extensions.toEnum
import re.muwmix.yuma.utils.dataStore
import javax.inject.Inject
import javax.inject.Singleton

interface LyricsTranslationUseCase {
    suspend fun translateAi(lyrics: String, targetLanguage: String): String
    suspend fun onAiTranslationFailed()
    suspend fun translateStandard(lyrics: String, targetLanguage: String, trackId: String? = null): String
}

@Singleton
class LyricsTranslationUseCaseImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : LyricsTranslationUseCase {
    override suspend fun translateAi(lyrics: String, targetLanguage: String): String = withContext(Dispatchers.IO) {
        val prefs = context.dataStore.data.first()
        val config = AiServiceConfig(
            provider = prefs[AiProviderKey].toEnum(AiProvider.NONE),
            apiKey = prefs[AiApiKeyKey].orEmpty(),
            customEndpoint = prefs[AiCustomEndpointKey].orEmpty(),
            model = if (prefs[AiProviderKey].toEnum(AiProvider.NONE) == AiProvider.CUSTOM) {
                prefs[AiCustomModelKey].orEmpty()
            } else {
                prefs[AiSelectedModelKey].orEmpty()
            },
        )
        val translatedLyrics = AiLyricsTranslator().translate(
            config = config,
            lyrics = lyrics,
            targetLanguage = targetLanguage.ifBlank { "ENGLISH" },
        )
        context.dataStore.edit { settings ->
            settings[AiApiValidationStatusKey] = AiApiValidationStatus.SUCCESS.name
        }
        translatedLyrics
    }

    override suspend fun onAiTranslationFailed(): Unit = withContext(Dispatchers.IO) {
        context.dataStore.edit { settings ->
            settings[AiApiValidationStatusKey] = AiApiValidationStatus.FAILED.name
        }
    }

    override suspend fun translateStandard(
        lyrics: String,
        targetLanguage: String,
        trackId: String?,
    ): String = withContext(Dispatchers.IO) {
        val resolvedTarget = targetLanguage.ifBlank {
            context.resources.configuration.locales[0]?.toLanguageTag().orEmpty().ifBlank { "en" }
        }
        val cacheKey = if (!trackId.isNullOrBlank()) {
            "${trackId}_${lyrics.hashCode()}"
        } else {
            lyrics.hashCode().toString()
        }
        LyricsTranslator.translate(
            lyrics = lyrics,
            targetLanguage = resolvedTarget,
            cacheDir = context.cacheDir,
            cacheKey = cacheKey,
        )
    }
}
