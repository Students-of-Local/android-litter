package ai.localstudio.litter.ui

import ai.localstudio.kit.Answer
import ai.localstudio.kit.Level
import ai.localstudio.kit.Query
import ai.localstudio.kit.Slash
import ai.localstudio.litter.Draft
import ai.localstudio.litter.R
import ai.localstudio.litter.Store
import ai.localstudio.litter.attach
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PHOTOS = 8
private const val PREVIEW_SAMPLE = 8

@Composable
fun AttachButton(store: Store, draft: Draft) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    val shot = remember { context.cacheDir.resolve("camera/photo.jpg") }

    fun add(photos: List<Uri>) {
        scope.launch {
            photos.take(PHOTOS - draft.photos.size).forEach { photo ->
                try {
                    val target = draft.newPhoto()
                    attach(context, photo, target)
                    draft.photos.add(target)
                } catch (error: IOException) {
                    store.tell(Level.ERROR, error.message ?: "The photo could not be attached.")
                }
            }
        }
    }

    val library = rememberLauncherForActivityResult(PickMultipleVisualMedia(PHOTOS), ::add)
    val camera = rememberLauncherForActivityResult(TakePicture()) { taken -> if (taken) add(listOf(Uri.fromFile(shot))) }

    fun shoot() {
        shot.parentFile?.mkdirs()
        try {
            camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.photos", shot))
        } catch (_: ActivityNotFoundException) {
            store.tell(Level.ERROR, "This phone has no camera app.")
        }
    }

    val permission = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        if (granted) shoot() else store.tell(Level.ERROR, "Litter may not use the camera. Allow it in the system settings.")
    }
    Box {
        SymbolButton(R.drawable.ic_add, "Attach a photo", { open = true }, enabled = draft.photos.size < PHOTOS)
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text("Photo Library") }, {
                open = false
                library.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            }, leadingIcon = { Symbol(R.drawable.ic_photo_library) })
            DropdownMenuItem({ Text("Camera") }, {
                open = false
                val allowed = context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                if (allowed) shoot() else permission.launch(Manifest.permission.CAMERA)
            }, leadingIcon = { Symbol(R.drawable.ic_photo_camera) })
        }
    }
}

@Composable
fun Attached(draft: Draft) {
    if (draft.photos.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = Space.m, top = Space.m, end = Space.m),
        Arrangement.spacedBy(Space.s),
    ) {
        draft.photos.forEachIndexed { index, photo -> AttachedPhoto(photo, index + 1) { draft.remove(photo) } }
    }
}

@Composable
private fun AttachedPhoto(photo: File, number: Int, onRemove: () -> Unit) {
    val picture by produceState<ImageBitmap?>(null, photo) {
        value = withContext(Dispatchers.IO) {
            val options = BitmapFactory.Options().apply { inSampleSize = PREVIEW_SAMPLE }
            BitmapFactory.decodeFile(photo.path, options)?.asImageBitmap()
        }
    }
    Box(Modifier.size(88.dp).clip(RoundedCornerShape(Space.m)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        picture?.let { Image(it, "Photo $number", Modifier.size(88.dp), contentScale = ContentScale.Crop) }
        SymbolButton(
            R.drawable.ic_close,
            "Remove photo $number",
            onRemove,
            Modifier.align(Alignment.TopEnd).padding(Space.xs).clip(CircleShape).background(MaterialTheme.colorScheme.background.copy(alpha = 0.7f)),
        )
    }
}

@Composable
fun SlashCommands(store: Store, host: String, project: String?, text: TextFieldState) {
    val typed = text.text.toString()
    val active = typed.startsWith("/") && typed.none(Char::isWhitespace)
    var commands by remember(host, project) { mutableStateOf<List<Slash>?>(null) }
    var problem by remember(host, project) { mutableStateOf<String?>(null) }
    LaunchedEffect(active, host, project) {
        if (!active || commands != null) return@LaunchedEffect
        store.ask(host, Query.Commands(project)).fold(
            {
                commands = (it as? Answer.Commands)?.commands.orEmpty()
                problem = null
            },
            { problem = it.message },
        )
    }
    if (!active) return
    val name = typed.drop(1)
    val found = commands.orEmpty().filter { it.name.contains(name, ignoreCase = true) }
        .sortedByDescending { it.name.startsWith(name, ignoreCase = true) }
    LazyColumn(
        Modifier
            .fillMaxWidth()
            .padding(bottom = Space.s)
            .heightIn(max = 260.dp)
            .clip(RoundedCornerShape(Size.radius))
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        problem?.let { item { Problem("The commands did not load. $it", Modifier.padding(Space.m)) } }
        if (commands == null && problem == null) item {
            Quiet(if (store.isOnline(host)) "Loading commands…" else "Commands load once connected.", Modifier.padding(Space.m))
        }
        items(found, Slash::name) { command ->
            Line("/${command.name}", { text.setTextAndPlaceCursorAtEnd("/${command.name} ") }, detail = command.description)
        }
    }
}
