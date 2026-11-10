package com.danimorph.markdowner

import android.os.Bundle
import android.view.MenuItem
import android.widget.CheckBox
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.danimorph.markdowner.databinding.ActivitySettingsBinding
import com.google.android.material.color.DynamicColors
import com.google.android.material.textfield.TextInputEditText

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DynamicColors.applyIfAvailable(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        load()

        binding.endpointInput.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) saveText(KEY_ENDPOINT, binding.endpointInput)
        }
        binding.apiKeyInput.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) saveText(KEY_API_KEY, binding.apiKeyInput)
        }
        binding.modelInput.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) saveText(KEY_MODEL, binding.modelInput)
        }
        bindCheck(binding.checkFrontMatter, KEY_FRONT_MATTER)
        bindCheck(binding.checkImages, KEY_IMAGES)
        bindCheck(binding.checkPreview, KEY_PREVIEW)
        bindCheck(binding.checkExcerpt, KEY_EXCERPT)
        bindCheck(binding.checkBody, KEY_BODY)
    }

    override fun onResume() {
        super.onResume()
        // Re-read in case another editor changed the values.
        load()
    }

    private fun prefs() = getSharedPreferences(PREFS, MODE_PRIVATE)

    private fun load() {
        binding.endpointInput.setText(prefs().getString(KEY_ENDPOINT, Summarizer.DEFAULT_ENDPOINT))
        binding.apiKeyInput.setText(prefs().getString(KEY_API_KEY, ""))
        binding.modelInput.setText(prefs().getString(KEY_MODEL, "gpt-4o-mini"))
        binding.checkFrontMatter.isChecked = prefs().getBoolean(KEY_FRONT_MATTER, false)
        binding.checkImages.isChecked = prefs().getBoolean(KEY_IMAGES, true)
        binding.checkPreview.isChecked = prefs().getBoolean(KEY_PREVIEW, false)
        binding.checkExcerpt.isChecked = prefs().getBoolean(KEY_EXCERPT, false)
        binding.checkBody.isChecked = prefs().getBoolean(KEY_BODY, true)
    }

    private fun saveText(key: String, field: TextInputEditText) {
        prefs().edit().putString(key, field.text?.toString()?.trim()).apply()
    }

    private fun bindCheck(box: CheckBox, key: String) {
        box.setOnCheckedChangeListener { _, checked ->
            prefs().edit().putBoolean(key, checked).apply()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return if (item.itemId == android.R.id.home) {
            finish()
            true
        } else {
            super.onOptionsItemSelected(item)
        }
    }

    companion object {
        private const val PREFS = "settings"
        private const val KEY_ENDPOINT = "summarizeEndpoint"
        private const val KEY_API_KEY = "summarizeApiKey"
        private const val KEY_MODEL = "summarizeModel"
        private const val KEY_FRONT_MATTER = "includeFrontMatter"
        private const val KEY_IMAGES = "includeImages"
        private const val KEY_PREVIEW = "showPreview"
        private const val KEY_EXCERPT = "includeExcerpt"
        private const val KEY_BODY = "includeBody"
    }
}
