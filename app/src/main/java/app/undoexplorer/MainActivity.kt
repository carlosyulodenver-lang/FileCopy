package app.undoexplorer

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.documentfile.provider.DocumentFile
import org.json.JSONObject
import rikka.shizuku.Shizuku
import java.io.InputStream
import java.io.OutputStream

/**
 * Undo Explorer
 *
 * File access is based on Android's Storage Access Framework (SAF), so the user
 * explicitly chooses a folder and grants persistent access to it.
 *
 * Shizuku integration in this starter project detects/requests Shizuku permission
 * and displays its state. It does not silently bypass Android storage permissions.
 */
class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("undo_explorer", MODE_PRIVATE) }
    private var root: DocumentFile? = null
    private var current: DocumentFile? = null
    private var selected: DocumentFile? = null
    private var transferSource: DocumentFile? = null
    private var pendingAction: String? = null

    private lateinit var pathLabel: TextView
    private lateinit var statusLabel: TextView
    private lateinit var list: ListView
    private lateinit var adapter: ArrayAdapter<String>
    private val entries = mutableListOf<DocumentFile>()

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == SHIZUKU_REQUEST) {
            updateShizukuStatus()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        buildUi()
        updateShizukuStatus()
        restoreFolder()
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        super.onDestroy()
    }

    private fun buildUi() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(12))
            setBackgroundColor(0xFFF6F7FB.toInt())
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "Undo Explorer"
            textSize = 25f
            setTextColor(0xFF172033.toInt())
            typeface = Typeface.DEFAULT_BOLD
        }
        header.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        val shizukuButton = button("Shizuku") { requestShizuku() }
        header.addView(shizukuButton)
        page.addView(header)

        statusLabel = TextView(this).apply {
            textSize = 12f
            setTextColor(0xFF64748B.toInt())
            setPadding(0, dp(5), 0, dp(12))
        }
        page.addView(statusLabel)

        pathLabel = TextView(this).apply {
            text = "Choose a folder to begin"
            textSize = 13f
            setTextColor(0xFF475569.toInt())
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = rounded(0xFFFFFFFF.toInt(), 14)
        }
        page.addView(pathLabel, matchWrap())

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, dp(8))
        }
        nav.addView(button("Choose folder") { chooseFolder() }, LinearLayout.LayoutParams(0, dp(44), 1f))
        nav.addView(button("Up") { goUp() }, LinearLayout.LayoutParams(dp(72), dp(44)).apply { leftMargin = dp(8) })
        page.addView(nav)

        list = ListView(this).apply {
            dividerHeight = dp(1)
            divider = android.graphics.drawable.ColorDrawable(0xFFE8ECF3.toInt())
            setBackground(rounded(0xFFFFFFFF.toInt(), 14))
            setPadding(dp(6), dp(4), dp(6), dp(4))
            clipToOutline = true
        }
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        list.adapter = adapter
        list.onItemClickListener = AdapterView.OnItemClickListener { _, _, position, _ ->
            val item = entries.getOrNull(position) ?: return@OnItemClickListener
            if (item.isDirectory) {
                current = item
                selected = null
                refresh()
            } else {
                selected = item
                pendingAction = null
                refresh()
            }
        }
        list.onItemLongClickListener = AdapterView.OnItemLongClickListener { _, _, position, _ ->
            selected = entries.getOrNull(position)
            pendingAction = null
            refresh()
            true
        }
        page.addView(list, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            topMargin = dp(10)
            bottomMargin = dp(10)
        })

        val selectedInfo = TextView(this).apply {
            text = "Tap a file to select it • Tap a folder to open"
            textSize = 12f
            setTextColor(0xFF64748B.toInt())
            setPadding(dp(2), dp(3), dp(2), dp(8))
        }
        page.addView(selectedInfo)

        val actions1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions1.addView(button("Copy") { prepare("copy") }, weightButton())
        actions1.addView(button("Move") { prepare("move") }, weightButton())
        actions1.addView(button("Paste here") { pasteHere() }, weightButton())
        page.addView(actions1)

        val actions2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        actions2.addView(button("Undo last") { undoLast() }, weightButton())
        actions2.addView(button("History") { showHistory() }, weightButton())
        actions2.addView(button("New folder") { newFolder() }, weightButton())
        page.addView(actions2)

        setContentView(page)
    }

    private fun button(label: String, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(0xFF24324A.toInt())
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = rounded(0xFFE8EEF9.toInt(), 12)
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun matchWrap() = LinearLayout.LayoutParams(-1, -2)
    private fun weightButton() = LinearLayout.LayoutParams(0, dp(46), 1f).apply {
        rightMargin = dp(5)
    }

    private fun chooseFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, PICK_FOLDER)
    }

    @Deprecated("Uses the platform document-tree picker for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK_FOLDER && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val flags = data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            contentResolver.takePersistableUriPermission(uri, flags)
            root = DocumentFile.fromTreeUri(this, uri)
            current = root
            prefs.edit().putString("root_uri", uri.toString()).apply()
            selected = null
            refresh()
        }
    }

    private fun restoreFolder() {
        val saved = prefs.getString("root_uri", null) ?: return
        runCatching {
            val uri = Uri.parse(saved)
            root = DocumentFile.fromTreeUri(this, uri)
            current = root
            refresh()
        }.onFailure { showMessage("Please choose your folder again.") }
    }

    private fun goUp() {
        val here = current ?: return
        if (here.uri == root?.uri) return
        val parent = here.parentFile
        if (parent != null) {
            current = parent
            selected = null
            refresh()
        } else {
            current = root
            refresh()
        }
    }

    private fun refresh() {
        val folder = current
        pathLabel.text = folder?.uri?.lastPathSegment?.replace("%2F", "/")
            ?: "Choose a folder to begin"
        entries.clear()
        if (folder != null && folder.canRead()) {
            entries.addAll(folder.listFiles().sortedWith(
                compareByDescending<DocumentFile> { it.isDirectory }
                    .thenBy { it.name?.lowercase() ?: "" }
            ))
        }
        adapter.clear()
        entries.forEach { item ->
            val mark = if (item.uri == selected?.uri) "✓  " else ""
            val icon = if (item.isDirectory) "▰" else "▤"
            adapter.add("$mark$icon  ${item.name ?: "Unnamed"}")
        }
        adapter.notifyDataSetChanged()
        if (selected != null) {
            pathLabel.text = "${pathLabel.text}\nSelected: ${selected?.name}"
        }
    }

    private fun prepare(action: String) {
        val item = selected
        if (item == null) {
            showMessage("Select a file or folder first.")
            return
        }
        if (item.uri == root?.uri) {
            showMessage("You can't operate on the selected root folder.")
            return
        }
        transferSource = item
        pendingAction = action
        showMessage("${action.replaceFirstChar { it.uppercase() }} ready. Open the destination folder, then tap Paste here.")
    }

    private fun pasteHere() {
        val source = transferSource
        val action = pendingAction
        val destination = current
        if (source == null || action == null) {
            showMessage("Choose a file, tap Copy or Move, then open a destination and tap Paste here.")
            return
        }
        if (destination == null || !destination.isDirectory) {
            showMessage("Choose a destination folder first.")
            return
        }
        if (source.uri == destination.uri || isInside(source, destination)) {
            showMessage("A folder can't be copied or moved into itself.")
            return
        }
        if (destination.findFile(source.name ?: "") != null) {
            AlertDialog.Builder(this)
                .setTitle("File already exists")
                .setMessage("Choose a different destination, or rename the existing item first. Undo Explorer keeps the original safe.")
                .setPositiveButton("OK", null).show()
            return
        }
        try {
            val created = copyDocument(source, destination, source.name ?: "Copied item")
            if (action == "move") {
                if (!source.delete()) {
                    created.delete()
                    throw IllegalStateException("Could not remove the original item. The copy was rolled back.")
                }
            }
            saveUndo(
                action = action,
                sourceUri = source.uri.toString(),
                originalParentUri = source.parentFile?.uri?.toString() ?: root?.uri.toString(),
                createdUri = created.uri.toString(),
                originalName = source.name ?: "Item"
            )
            selected = null
            transferSource = null
            pendingAction = null
            refresh()
            showMessage(if (action == "move") "Moved. You can undo this move." else "Copied. You can undo this copy.")
        } catch (e: Exception) {
            showMessage("Operation failed: ${e.message ?: "unknown error"}")
        }
    }

    private fun isInside(source: DocumentFile, destination: DocumentFile): Boolean {
        var cursor: DocumentFile? = destination
        repeat(80) {
            if (cursor?.uri == source.uri) return true
            cursor = cursor?.parentFile
        }
        return false
    }

    private fun copyDocument(source: DocumentFile, parent: DocumentFile, name: String): DocumentFile {
        if (parent.findFile(name) != null) throw IllegalStateException("An item with that name already exists.")
        if (source.isDirectory) {
            val dir = parent.createDirectory(name) ?: throw IllegalStateException("Couldn't create folder.")
            try {
                source.listFiles().forEach { child ->
                    copyDocument(child, dir, child.name ?: "Item")
                }
                return dir
            } catch (e: Exception) {
                dir.delete() // Best-effort cleanup of a partial folder copy.
                throw e
            }
        }
        val mime = contentResolver.getType(source.uri) ?: "application/octet-stream"
        val target = parent.createFile(mime, name) ?: throw IllegalStateException("Couldn't create file.")
        try {
            contentResolver.openInputStream(source.uri).use { input ->
                if (input == null) throw IllegalStateException("Couldn't read source file.")
                contentResolver.openOutputStream(target.uri, "w").use { output ->
                    if (output == null) throw IllegalStateException("Couldn't write destination file.")
                    input.copyTo(output)
                }
            }
            return target
        } catch (e: Exception) {
            target.delete() // Best-effort cleanup of a partial file.
            throw e
        }
    }

    private fun saveUndo(action: String, sourceUri: String, originalParentUri: String, createdUri: String, originalName: String) {
        val record = JSONObject().apply {
            put("action", action)
            put("source", sourceUri)
            put("parent", originalParentUri)
            put("created", createdUri)
            put("name", originalName)
            put("time", System.currentTimeMillis())
        }
        prefs.edit().putString("last_undo", record.toString()).apply()
    }

    private fun undoLast() {
        val raw = prefs.getString("last_undo", null)
        if (raw == null) {
            showMessage("Nothing to undo yet.")
            return
        }
        try {
            val record = JSONObject(raw)
            val action = record.getString("action")
            val created = DocumentFile.fromSingleUri(this, Uri.parse(record.getString("created")))
                ?: throw IllegalStateException("The affected item is no longer available.")
            if (action == "copy") {
                if (!created.delete()) throw IllegalStateException("Couldn't remove the copied item.")
            } else {
                val originalParent = DocumentFile.fromSingleUri(this, Uri.parse(record.getString("parent")))
                    ?: throw IllegalStateException("Original folder is unavailable.")
                val originalName = record.getString("name")
                if (originalParent.findFile(originalName) != null) {
                    throw IllegalStateException("The original name is already taken. Rename that item, then retry Undo.")
                }
                copyDocument(created, originalParent, originalName)
                if (!created.delete()) {
                    throw IllegalStateException("Restored the original, but couldn't remove the moved copy. Check both locations.")
                }
            }
            prefs.edit().remove("last_undo").apply()
            selected = null
            refresh()
            showMessage("Undo complete.")
        } catch (e: Exception) {
            showMessage("Undo failed: ${e.message ?: "unknown error"}")
        }
    }

    private fun showHistory() {
        val raw = prefs.getString("last_undo", null)
        if (raw == null) {
            showMessage("No completed operations in this session yet.")
            return
        }
        val record = JSONObject(raw)
        val action = record.optString("action").replaceFirstChar { it.uppercase() }
        val name = record.optString("name")
        val time = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(record.optLong("time")))
        AlertDialog.Builder(this)
            .setTitle("Last operation")
            .setMessage("$action • $name\n$time\n\nOnly the latest operation is currently stored.")
            .setPositiveButton("Undo now") { _, _ -> undoLast() }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun newFolder() {
        val parent = current ?: return showMessage("Choose a folder first.")
        val input = EditText(this).apply { hint = "Folder name" }
        AlertDialog.Builder(this)
            .setTitle("Create folder")
            .setView(input)
            .setPositiveButton("Create") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isEmpty()) return@setPositiveButton
                if (parent.findFile(name) != null) showMessage("That name already exists.")
                else if (parent.createDirectory(name) == null) showMessage("Couldn't create folder.")
                else refresh()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun requestShizuku() {
        try {
            if (Shizuku.isPreV11()) {
                showMessage("This app requires Shizuku v11 or newer.")
                return
            }
            if (Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                showMessage("Shizuku permission is already granted.")
            } else {
                Shizuku.requestPermission(SHIZUKU_REQUEST)
            }
            updateShizukuStatus()
        } catch (_: Exception) {
            showMessage("Shizuku isn't running. Start Shizuku, then try again.")
            updateShizukuStatus()
        }
    }

    private fun updateShizukuStatus() {
        val state = try {
            when {
                Shizuku.isPreV11() -> "Shizuku: unsupported version"
                !Shizuku.pingBinder() -> "Shizuku: not running"
                Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED ->
                    "Shizuku: connected • permission granted"
                else -> "Shizuku: connected • permission needed"
            }
        } catch (_: Exception) {
            "Shizuku: not connected"
        }
        if (::statusLabel.isInitialized) statusLabel.text = "$state\nStorage access: choose a folder below (Android SAF)."
    }

    private fun showMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    companion object {
        private const val PICK_FOLDER = 41
        private const val SHIZUKU_REQUEST = 100
    }
}
