package com.questionbank.app.ui.paper

import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.questionbank.app.data.local.entity.PaperImagesEntity
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A picture kept inside a paper (stimulus or solution), read from the paper's own folder only; shared by the editor and the preview. */
@Composable
internal fun PaperImageThumbnail(asset: PaperImagesEntity) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, asset.relativePath) {
        value = withContext(Dispatchers.IO) {
            val paperRoot = File(context.filesDir, "paper_media").canonicalFile
            val file = File(context.filesDir, asset.relativePath).canonicalFile
            if (!file.path.startsWith(paperRoot.path + File.separator) || !file.isFile) null else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null else {
                    var sample = 1
                    while (bounds.outWidth / sample > 900 || bounds.outHeight / sample > 900) sample *= 2
                    BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
                }
            }
        }
    }
    bitmap?.let { image ->
        androidx.compose.foundation.Image(
            bitmap = image,
            contentDescription = "Paper snapshot image",
            modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp),
        )
    } ?: Text("ছবিটি পাওয়া যায়নি: ${asset.paperImageId}", style = MaterialTheme.typography.bodySmall)
}
