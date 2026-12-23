package ai.localstudio.litter.ui

import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraUnavailableException
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.InitializationException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BinaryBitmap
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.Executors
import kotlinx.coroutines.awaitCancellation

private const val NO_CAMERA = "This phone's camera did not start. Use Paste Link."

@Composable
fun Scanner(onProblem: (String) -> Unit, onCode: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val found by rememberUpdatedState(onCode)
    var request by remember { mutableStateOf<SurfaceRequest?>(null) }
    LaunchedEffect(owner) {
        val main = ContextCompat.getMainExecutor(context)
        val worker = Executors.newSingleThreadExecutor()
        var cameras: ProcessCameraProvider? = null
        try {
            cameras = ProcessCameraProvider.awaitInstance(context)
            val preview = Preview.Builder().build().apply { setSurfaceProvider { request = it } }
            val analysis = ImageAnalysis.Builder().build()
            val reader = QRCodeReader()
            var last = ""
            analysis.setAnalyzer(worker) { image ->
                val code = image.use { read(reader, it) } ?: return@setAnalyzer
                main.execute {
                    if (code != last) {
                        last = code
                        found(code)
                    }
                }
            }
            cameras.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            awaitCancellation()
        } catch (_: IllegalArgumentException) {
            onProblem(NO_CAMERA)
        } catch (_: InitializationException) {
            onProblem(NO_CAMERA)
        } catch (_: CameraUnavailableException) {
            onProblem(NO_CAMERA)
        } finally {
            cameras?.unbindAll()
            worker.shutdown()
        }
    }
    request?.let { CameraXViewfinder(it, Modifier.fillMaxSize()) }
}

private fun read(reader: QRCodeReader, image: ImageProxy): String? {
    val plane = image.planes.first()
    val bytes = ByteArray(plane.buffer.remaining()).also(plane.buffer::get)
    val rows = bytes.size / plane.rowStride
    val height = minOf(image.height, rows)
    val source = PlanarYUVLuminanceSource(bytes, plane.rowStride, rows, 0, 0, image.width, height, false)
    return try {
        reader.decode(BinaryBitmap(HybridBinarizer(source))).text
    } catch (_: ReaderException) {
        null
    }
}
