package ai.localstudio.litter.ui

import ai.localstudio.kit.Answer
import ai.localstudio.kit.ImageSource
import ai.localstudio.kit.Query
import ai.localstudio.kit.Thumbnail
import ai.localstudio.litter.R
import ai.localstudio.litter.Store
import ai.localstudio.litter.counted
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val FULL_SIDE = 2560
private const val MAX_ZOOM = 6f

private fun decode(data: ByteArray, side: Int): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
    val options = BitmapFactory.Options().apply {
        inSampleSize = Integer.highestOneBit(maxOf(maxOf(bounds.outWidth, bounds.outHeight) / side, 1))
    }
    return BitmapFactory.decodeByteArray(data, 0, data.size, options)?.asImageBitmap()
}

@Composable
fun Thumbnails(thumbnails: List<Thumbnail>, count: UInt, onOpen: (Int) -> Unit) {
    if (count == 0u && thumbnails.isEmpty()) return
    FlowOfImages {
        thumbnails.forEachIndexed { index, thumbnail ->
            val picture by produceState<ImageBitmap?>(null, thumbnail) {
                value = withContext(Dispatchers.Default) { decode(thumbnail.data, FULL_SIDE) }
            }
            val shape = RoundedCornerShape(Space.s)
            val place = Modifier
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(role = Role.Image) { onOpen(index) }
            val shown = picture
            if (shown == null) {
                val scale = minOf(160f / maxOf(thumbnail.width, thumbnail.height, 1u).toFloat(), 1f)
                Box(place.size((thumbnail.width.toFloat() * scale).dp, (thumbnail.height.toFloat() * scale).dp))
            } else {
                Image(
                    shown,
                    "Image ${index + 1} of ${thumbnails.size}",
                    place.widthIn(min = Size.touch, max = Size.thumbnail).heightIn(min = Size.touch, max = Size.thumbnail),
                )
            }
        }
        val missing = count.toInt() - thumbnails.size
        if (missing > 0) Quiet(counted(missing, "image") + " not loaded on the computer")
    }
}

@Composable
fun ImageDialog(store: Store, host: String, thread: String, source: ImageSource, onDismiss: () -> Unit) {
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(source) {
        store.ask(host, Query.Image(thread, source))
            .onSuccess { answer ->
                val data = (answer as? Answer.Image)?.image?.data
                picture = data?.let { withContext(Dispatchers.Default) { decode(it, FULL_SIDE) } }
                if (picture == null) problem = "This image cannot be shown."
            }
            .onFailure { problem = it.message }
    }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            val shown = picture
            val failure = problem
            when {
                shown != null -> Zoomable(shown)
                failure != null -> Problem(failure, Modifier.align(Alignment.Center).padding(Space.xl))
                else -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
            SymbolButton(R.drawable.ic_close, "Close", onDismiss, Modifier.safeDrawingPadding().align(Alignment.TopEnd))
        }
    }
}

@Composable
private fun Zoomable(picture: ImageBitmap) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Image(
        picture,
        "Full size image",
        Modifier
            .fillMaxSize()
            .pointerInput(picture) {
                detectTransformGestures { centre, pan, change, _ ->
                    val next = (zoom * change).coerceIn(1f, MAX_ZOOM)
                    val middle = Offset(size.width / 2f, size.height / 2f)
                    val moved = (offset + middle - centre) * (next / zoom) + centre - middle + pan
                    val reach = Offset(size.width * (next - 1) / 2, size.height * (next - 1) / 2)
                    zoom = next
                    offset = Offset(moved.x.coerceIn(-reach.x, reach.x), moved.y.coerceIn(-reach.y, reach.y))
                }
            }
            .graphicsLayer {
                scaleX = zoom
                scaleY = zoom
                translationX = offset.x
                translationY = offset.y
            },
    )
}
