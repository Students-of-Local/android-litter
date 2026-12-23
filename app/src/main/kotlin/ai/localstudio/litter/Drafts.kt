package ai.localstudio.litter

import ai.localstudio.kit.Picture
import ai.localstudio.kit.Prompt
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import java.io.File
import java.security.MessageDigest

@Stable
class Draft(private val folder: File) {
    private val file = folder.resolve("text")
    val text = TextFieldState(if (file.exists()) file.readText() else "")
    val photos = mutableStateListOf<File>().apply {
        addAll(folder.listFiles { file -> file.extension == "jpg" }.orEmpty().sortedBy(File::getName))
    }
    val isEmpty: Boolean get() = text.text.isBlank() && photos.isEmpty()

    fun newPhoto(): File {
        folder.mkdirs()
        return folder.resolve("${System.nanoTime()}.jpg")
    }

    fun remove(photo: File) {
        photos.remove(photo)
        photo.delete()
    }

    fun prompt() = Prompt(text.text.toString().trim(), photos.map { Picture("image/jpeg", it.readBytes()) })

    fun giveBack(prompt: Prompt) {
        val now = text.text.toString()
        if (now.trim() != prompt.text) {
            text.setTextAndPlaceCursorAtEnd(listOf(prompt.text, now).filter(String::isNotBlank).joinToString("\n\n"))
        }
        if (photos.isEmpty()) prompt.images.forEach { photos.add(newPhoto().apply { writeBytes(it.data) }) }
        save()
    }

    fun sent(prompt: Prompt) {
        val rest = text.text.toString().trimStart().removePrefix(prompt.text).trimStart()
        clear()
        if (rest.isNotEmpty()) text.setTextAndPlaceCursorAtEnd(rest)
    }

    fun clear() {
        text.clearText()
        photos.clear()
        folder.deleteRecursively()
    }

    fun save() {
        if (isEmpty) {
            folder.deleteRecursively()
        } else {
            folder.mkdirs()
            file.writeText(text.text.toString())
        }
    }
}

class Drafts(private val folder: File) {
    private val open = HashMap<String, Draft>()

    fun of(key: String): Draft = open.getOrPut(key) { Draft(folder.resolve(name(key))) }

    fun drop(key: String) = of(key).clear()

    fun save() = open.values.forEach(Draft::save)

    private fun name(key: String) =
        MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }

    companion object {
        const val NEW = "new"

        fun key(host: String, thread: String) = "$host/$thread"
    }
}
