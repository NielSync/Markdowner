package com.nielsync.markdowner

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.HapticFeedbackConstants
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.nielsync.markdowner.databinding.ActivityMainBinding
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.noties.markwon.Markwon
import io.noties.markwon.core.CorePlugin
import io.noties.markwon.image.ImagesPlugin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var article: MarkdownArticle? = null
    private var markdown = ""
    private var dialOpen = false
    private var titleHoldRunnable: Runnable? = null
    private val recents = mutableListOf<String>()

    // Legacy (Android 8.x) save path needs a runtime storage permission.
    private var pendingSave: (() -> Unit)? = null
    private val savePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val run = pendingSave
            pendingSave = null
            if (granted) run?.invoke() else toast("Storage permission is needed to save")
        }

    // Built once: CorePlugin renders markdown, ImagesPlugin loads remote
    // images for the preview (downloads asynchronously off the main thread).
    private val markwon: Markwon by lazy {
        Markwon.builder(this)
            .usePlugin(CorePlugin.create())
            .usePlugin(ImagesPlugin.create())
            .build()
    }

    private var includeFrontMatter = false
    private var includeImages = true
    private var includeExcerpt = false
    private var includeBody = true
    private var showPreview = false

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        DynamicColors.applyIfAvailable(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        // Hidden: long-pressing the toolbar title resets the screen (home).
        binding.toolbar.post { attachTitleLongPress() }

        includeFrontMatter = prefs().getBoolean(KEY_FRONT_MATTER, false)
        includeImages = prefs().getBoolean(KEY_IMAGES, true)
        includeExcerpt = prefs().getBoolean(KEY_EXCERPT, false)
        includeBody = prefs().getBoolean(KEY_BODY, true)
        showPreview = prefs().getBoolean(KEY_PREVIEW, false)
        recents.addAll(loadRecents())
        renderRecents()
        updateEmptyState()

        binding.fabMain.setOnClickListener { toggleDial() }
        binding.fabConvert.setOnClickListener { closeDial(); convert() }
        binding.fabSummarize.setOnClickListener { closeDial(); summarize() }
        binding.fabShare.setOnClickListener { closeDial(); share() }
        binding.fabSave.setOnClickListener { closeDial(); save() }
        binding.recentClear.setOnClickListener { clearRecents() }
        binding.urlInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_GO) {
                convert()
                true
            } else {
                false
            }
        }

        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        // Settings may have changed while the SettingsActivity was open.
        includeFrontMatter = prefs().getBoolean(KEY_FRONT_MATTER, false)
        includeImages = prefs().getBoolean(KEY_IMAGES, true)
        includeExcerpt = prefs().getBoolean(KEY_EXCERPT, false)
        includeBody = prefs().getBoolean(KEY_BODY, true)
        showPreview = prefs().getBoolean(KEY_PREVIEW, false)
        updateMarkdown()
    }

    private fun prefs() = getSharedPreferences(PREFS, MODE_PRIVATE)

    private fun handleIntent(intent: Intent?) {
        val shared = intent?.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (shared.isEmpty()) return
        // Pre-fill and convert only — the share sheet must never appear
        // automatically; sharing is explicit via the FAB.
        binding.urlInput.setText(shared)
        convert()
    }

    private fun toggleDial() {
        dialOpen = !dialOpen
        binding.dialContainer.isVisible = dialOpen
        binding.dialContainer.animate().alpha(if (dialOpen) 1f else 0f).setDuration(180).start()
        binding.fabMain.animate().rotation(if (dialOpen) 45f else 0f).setDuration(180).start()
    }

    private fun closeDial() {
        if (dialOpen) toggleDial()
    }

    private fun convert() {
        val raw = binding.urlInput.text?.toString()?.trim().orEmpty()
        if (raw.isEmpty()) {
            toast(getString(R.string.url_hint))
            return
        }
        val url = if (raw.contains("://")) raw else "https://$raw"
        binding.progress.isVisible = true
        lifecycleScope.launch {
            try {
                article = Converter.convertPage(url)
                updateMarkdown()
                addRecent(url)
            } catch (e: Exception) {
                article = null
                markdown = ""
                binding.markdownView.text = ""
                toast("Conversion failed: ${e.message}")
            } finally {
                binding.progress.isVisible = false
            }
        }
    }

    private fun summarize() {
        val a = article
        if (a == null || a.content.isBlank()) {
            toast("Convert a page first")
            return
        }
        val config = SummarizerConfig(
            endpoint = prefs().getString(KEY_ENDPOINT, "").orEmpty()
                .ifBlank { Summarizer.DEFAULT_ENDPOINT },
            apiKey = prefs().getString(KEY_API_KEY, "").orEmpty(),
            model = prefs().getString(KEY_MODEL, "").orEmpty()
                .ifBlank { "gpt-4o-mini" },
        )
        if (config.apiKey.isBlank()) {
            toast(getString(R.string.need_api_key))
            openSettings()
            return
        }
        binding.progress.isVisible = true
        lifecycleScope.launch {
            try {
                // Summarize the body text itself (no front matter/excerpt noise).
                val source = a.assembleDocument(false, includeImages, false, true)
                a.summary = Summarizer.summarize(config, source)
                updateMarkdown()
                toast(getString(R.string.summarize_toast))
            } catch (e: Exception) {
                toast("Summarize failed: ${e.message}")
            } finally {
                binding.progress.isVisible = false
            }
        }
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private fun updateMarkdown() {
        val a = article ?: return
        markdown = a.assembleDocument(includeFrontMatter, includeImages, includeExcerpt, includeBody)
        if (showPreview) {
            markwon.setMarkdown(
                binding.markdownView,
                a.assembleDocument(false, includeImages, includeExcerpt, includeBody),
            )
        } else {
            binding.markdownView.text = markdown
        }
        updateEmptyState()
    }

    /// The recent list is only relevant while there is no converted text to show.
    private fun updateEmptyState() {
        binding.recentContainer.isVisible = markdown.isEmpty() && recents.isNotEmpty()
    }

    private fun loadRecents(): List<String> =
        prefs().getString(KEY_RECENT, "")
            ?.split('\n')
            ?.filter { it.isNotBlank() }
            .orEmpty()

    private fun addRecent(url: String) {
        recents.remove(url)
        recents.add(0, url)
        while (recents.size > MAX_RECENTS) recents.removeAt(recents.lastIndex)
        prefs().edit().putString(KEY_RECENT, recents.joinToString("\n")).apply()
        renderRecents()
        updateEmptyState()
    }

    private fun clearRecents() {
        recents.clear()
        prefs().edit().remove(KEY_RECENT).apply()
        renderRecents()
        updateEmptyState()
    }

    private fun renderRecents() {
        binding.recentList.removeAllViews()
        val density = resources.displayMetrics.density
        recents.forEach { url ->
            val item = TextView(this).apply {
                text = url
                textSize = 14f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
                setTextColor(
                    MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant)
                )
                setPadding(
                    (16 * density).toInt(),
                    (12 * density).toInt(),
                    (16 * density).toInt(),
                    (12 * density).toInt(),
                )
                setOnClickListener {
                    binding.urlInput.setText(url)
                    convert()
                }
            }
            binding.recentList.addView(item)
        }
    }

    private fun share() {
        val a = article ?: run { toast("Convert a page first"); return }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, a.title)
            // The receiving app derives its own title from the share subject,
            // so the title heading is left out of the shared text.
            putExtra(Intent.EXTRA_TEXT, removeDuplicateTitleHeadings(markdown, a.title))
        }
        startActivity(Intent.createChooser(send, getString(R.string.share_chooser)))
    }

    private fun save() {
        val a = article
        if (a == null || markdown.isEmpty()) {
            toast("Convert a page first")
            return
        }
        if (Build.VERSION.SDK_INT >= 29) {
            writeMarkdown(a)
        } else if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            writeMarkdown(a)
        } else {
            pendingSave = { writeMarkdown(a) }
            savePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    private fun writeMarkdown(a: MarkdownArticle) {
        val fileName = sanitizeFileName(a.title)
        lifecycleScope.launch {
            try {
                val location = withContext(Dispatchers.IO) { saveToFile(fileName, markdown) }
                toast(getString(R.string.saved_toast, location))
            } catch (e: Exception) {
                toast("Save failed: ${e.message}")
            }
        }
    }

    /// Android 9+: MediaStore Downloads (no permission needed). Android 8.x:
    /// public Downloads folder with the legacy runtime permission.
    private fun saveToFile(fileName: String, content: String): String {
        return if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/markdown")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Could not create the file")
            contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
                ?: throw IOException("Could not open the file")
            "Download/$fileName"
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists()) dir.mkdirs()
            var target = File(dir, fileName)
            var n = 1
            while (target.exists()) {
                target = File(dir, fileName.removeSuffix(".md") + " ($n).md")
                n++
            }
            target.outputStream().use { it.write(content.toByteArray()) }
            target.absolutePath
        }
    }

    private fun sanitizeFileName(title: String): String {
        // Derived exactly from the page title: dashes and characters that are
        // invalid in file names are removed; everything else (including
        // spaces and accented letters) is kept as-is.
        val base = title.replace("-", "")
            .replace(Regex("[\\\\/:*?\"<>|]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('.')
            .ifEmpty { "converted-page" }
        return base.take(100) + ".md"
    }

    private fun toast(message: String) =
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_settings -> openSettings()
            R.id.action_about -> showAbout()
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    /// Hidden feature: pressing and holding the "Markdowner" toolbar title for
    /// 1 second acts as a home button — resets the screen to its initial empty
    /// state. The 1-second threshold (with a haptic tick at activation) guards
    /// against accidental taps; short taps do nothing.
    private fun attachTitleLongPress() {
        val holdThresholdMillis = 1000L
        fun scan(view: View) {
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) scan(view.getChildAt(i))
            }
            if (view is TextView && view.text == getString(R.string.app_name)) {
                view.setOnTouchListener { titleView, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            val trigger = Runnable {
                                titleView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                clearScreen()
                            }
                            titleHoldRunnable = trigger
                            titleView.postDelayed(trigger, holdThresholdMillis)
                            true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            titleHoldRunnable?.let { titleView.removeCallbacks(it) }
                            titleHoldRunnable = null
                            true
                        }
                        else -> true
                    }
                }
            }
        }
        scan(binding.toolbar)
    }

    private fun clearScreen() {
        closeDial()
        article = null
        markdown = ""
        binding.urlInput.setText("")
        binding.markdownView.text = ""
        updateEmptyState()
        toast("Screen cleared")
    }

    private fun showAbout() {
        val version = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull().orEmpty()
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.app_name))
            .setMessage(getString(R.string.about_text, version))
            .setPositiveButton(R.string.about_github) { _, _ ->
                startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/NielSync/Markdowner"),
                    )
                )
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    companion object {
        private const val PREFS = "settings"
        private const val KEY_FRONT_MATTER = "includeFrontMatter"
        private const val KEY_IMAGES = "includeImages"
        private const val KEY_EXCERPT = "includeExcerpt"
        private const val KEY_BODY = "includeBody"
        private const val KEY_PREVIEW = "showPreview"
        private const val KEY_RECENT = "recentUrls"
        private const val MAX_RECENTS = 10
        private const val KEY_ENDPOINT = "summarizeEndpoint"
        private const val KEY_API_KEY = "summarizeApiKey"
        private const val KEY_MODEL = "summarizeModel"
    }
}
