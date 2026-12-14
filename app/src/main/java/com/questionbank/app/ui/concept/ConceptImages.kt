package com.questionbank.app.ui.concept

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.media.ImageScope
import com.questionbank.app.ui.question.MediaFullWidthImage
import kotlinx.coroutines.CancellationException

/** Where the pictures of one scope's concepts live. A Type CQ screen gets TYPE_CQ, a Chapter CQ screen CHAPTER_CQ. */
data class ConceptImages(val pipeline: ImagePipeline, val scope: ImageScope)

/** The whole picture at full width; its stored size reserves the frame before the file is decoded. */
@Composable
internal fun ConceptPicture(images: ConceptImages, imageId: String) {
    val size by produceState(initialValue = 0L to 0L, images, imageId) {
        value = try {
            images.pipeline.imageSize(imageId, images.scope) ?: (0L to 0L)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            0L to 0L
        }
    }
    MediaFullWidthImage(images.pipeline, imageId, images.scope, size.first, size.second, description = "কনসেপ্টের ছবি")
}
