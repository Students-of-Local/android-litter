package ai.localstudio.litter.ui

import ai.localstudio.kit.Level
import ai.localstudio.kit.Offer
import ai.localstudio.litter.Pairing
import ai.localstudio.litter.R
import ai.localstudio.litter.Store
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun PairScreen(store: Store) {
    val pairing = store.pairing
    DisposableEffect(Unit) { onDispose(store::clearPairing) }
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        Bar("Pair", if (store.navigator.stack.size > 1) store.navigator::back else null)
        if (pairing is Pairing.Offered) OfferPart(pairing.offer, { store.pair(pairing.link) }, store::clearPairing)
        else ScanPart(store, pairing)
    }
}

@Composable
private fun ColumnScope.ScanPart(store: Store, pairing: Pairing) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    Text(
        "Scan the code from Local Studio: Settings > Phone > Pair a Phone.",
        Modifier.padding(horizontal = Space.l),
        style = MaterialTheme.typography.bodyLarge,
    )
    Box(
        Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(Space.l)
            .clip(RoundedCornerShape(Size.radius))
            .background(MaterialTheme.colorScheme.surfaceContainer),
        Alignment.Center,
    ) {
        CameraArea { code -> if ((store.pairing as? Pairing.Failed)?.link != code) store.pair(code) }
    }
    when (pairing) {
        Pairing.Idle, is Pairing.Offered -> Unit
        Pairing.Working -> Row(
            Modifier.padding(horizontal = Space.l),
            Arrangement.spacedBy(Space.m),
            Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Text("Pairing…")
        }
        is Pairing.Failed -> Row(Modifier.padding(horizontal = Space.l), verticalAlignment = Alignment.CenterVertically) {
            Problem(pairing.message, Modifier.weight(1f))
            TextButton({ store.pair(pairing.link) }) { Text("Try Again") }
        }
    }
    OutlinedButton(
        {
            scope.launch {
                val clip = clipboard.getClipEntry()?.clipData
                val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                if (text.isNullOrBlank()) store.tell(Level.ERROR, "There is no link on the clipboard.")
                else store.pair(text)
            }
        },
        Modifier.fillMaxWidth().padding(Space.l),
        enabled = pairing != Pairing.Working,
    ) {
        Symbol(R.drawable.ic_content_paste, size = Size.mark)
        Text("Paste Link", Modifier.padding(start = Space.s))
    }
}

@Composable
private fun OfferPart(offer: Offer, onPair: () -> Unit, onCancel: () -> Unit) =
    Column(Modifier.padding(Space.l), Arrangement.spacedBy(Space.m)) {
        Text(offer.name, style = MaterialTheme.typography.titleLarge)
        offer.routes.forEach { Quiet(it) }
        Text(
            "A link asked to pair this phone. Pair only if you made that link on your own computer: " +
                "it receives everything you send to it.",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            OutlinedButton(onCancel) { Text("Cancel") }
            Button(onPair) { Text("Pair") }
        }
    }

@Composable
private fun CameraArea(onCode: (String) -> Unit) {
    val context = LocalContext.current
    var allowed by remember {
        mutableStateOf(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var problem by remember { mutableStateOf<String?>(null) }
    val permission = rememberLauncherForActivityResult(RequestPermission()) { allowed = it }
    LaunchedEffect(Unit) { if (!allowed) permission.launch(Manifest.permission.CAMERA) }
    val failure = problem
    when {
        failure != null -> Problem(failure, Modifier.padding(Space.xl))
        allowed -> Scanner({ problem = it }, onCode)
        else -> Column(Modifier.padding(Space.xl), horizontalAlignment = Alignment.CenterHorizontally) {
            Quiet("Litter needs the camera to scan the code.")
            TextButton({ permission.launch(Manifest.permission.CAMERA) }) { Text("Allow Camera") }
        }
    }
}
