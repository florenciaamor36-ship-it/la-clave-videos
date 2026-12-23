package com.github.libretube.helpers

import com.github.libretube.api.poToken.PoTokenGenerator
import com.github.libretube.util.NewPipeDownloaderImpl
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.StreamingService
import org.schabi.newpipe.extractor.services.youtube.YoutubePoTokenResult
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper

object NewPipeExtractorInstance {
    val extractor: StreamingService by lazy {
        NewPipe.getService(ServiceList.YouTube.serviceId)
    }

    fun init() {
        NewPipe.init(NewPipeDownloaderImpl())
        NewPipe.setYoutubePlayerClient("mweb")

        val poTokenGenerator = PoTokenGenerator()
        NewPipe.setYoutubePoTokenResolver { videoId ->
            val token = poTokenGenerator.getWebClientPoToken(videoId)
                ?: return@setYoutubePoTokenResolver null
            YoutubePoTokenResult(
                token.visitorData,
                YoutubeParsingHelper.getClientVersion(),
                token.playerRequestPoToken
            )
        }
    }
}
