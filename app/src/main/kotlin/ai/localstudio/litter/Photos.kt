package ai.localstudio.litter

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val LONG_SIDE = 2048
private const val QUALITY = 85

suspend fun attach(context: Context, source: Uri, target: File) = withContext(Dispatchers.IO) {
    fun <T> read(use: (InputStream) -> T): T =
        context.contentResolver.openInputStream(source)?.use(use) ?: throw IOException("The photo could not be opened.")

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    read { BitmapFactory.decodeStream(it, null, bounds) }
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    if (longest <= 0) throw IOException("This file is not a picture.")
    val options = BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit(maxOf(longest / LONG_SIDE, 1)) }
    val decoded = read { BitmapFactory.decodeStream(it, null, options) } ?: throw IOException("This file is not a picture.")
    val exif = read(::ExifInterface)
    val scale = minOf(LONG_SIDE.toFloat() / maxOf(decoded.width, decoded.height), 1f)
    val matrix = Matrix().apply {
        postScale(if (exif.isFlipped) -scale else scale, scale)
        postRotate(exif.rotationDegrees.toFloat())
    }
    val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    target.outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
}
