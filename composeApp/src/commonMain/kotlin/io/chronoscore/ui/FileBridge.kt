package io.chronoscore.ui

/**
 * Local file access for backups and CSV exports, through the platform's own picker
 * (Storage Access Framework on Android, a file dialog on desktop). Nothing leaves the device.
 */
interface FileBridge {
    val available: Boolean

    /** Asks where to save [text]; [onResult] gets false if the user cancels or the write fails. */
    fun saveText(suggestedName: String, mimeType: String, text: String, onResult: (Boolean) -> Unit)

    /** Asks for a file to read; [onResult] gets null if the user cancels or the read fails. */
    fun openText(mimeTypes: List<String>, onResult: (String?) -> Unit)

    /** How a result leaves the app; null where it can't. */
    val shareMode: ShareMode? get() = null

    /** Hands [text] on: the share sheet on a phone, the clipboard on a computer. */
    fun shareText(text: String, onResult: (Boolean) -> Unit) = onResult(false)

    /** Hands a PNG on: the share sheet on a phone, a save dialog on a computer. */
    fun shareImage(suggestedName: String, png: ByteArray, onResult: (Boolean) -> Unit) = onResult(false)
}

enum class ShareMode {
    /** The system share sheet (messaging apps, email, …). */
    SHEET,

    /** Copy text to the clipboard and save images as files. */
    DESKTOP,
}

/** No file access (previews and tests); the export and import buttons stay hidden. */
object NoFileBridge : FileBridge {
    override val available = false
    override fun saveText(suggestedName: String, mimeType: String, text: String, onResult: (Boolean) -> Unit) = onResult(false)
    override fun openText(mimeTypes: List<String>, onResult: (String?) -> Unit) = onResult(null)
}
