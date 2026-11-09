package com.danimorph.markdowner

import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.widget.ArrayAdapter
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.isVisible
import com.danimorph.markdowner.databinding.ActivitySettingsBinding
import com.google.android.material.color.DynamicColors

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding

    private val providers = listOf(
        ProviderRow("Gemini (Google AI Studio)", "gemini"),
        ProviderRow("OpenAI-compatible", "openai"),
    )

    private data class ProviderRow(val label: String, val id: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DynamicColors.applyIfAvailable(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        binding.providerInput.setAdapter(
            ArrayAdapter(this, android.R.layout.simple_list_item_1, providers.map { it.label })
        )

        load()

        binding.providerInput.setOnItemClickListener { _, _, position, _ ->
            val id = providers[position].id
            prefs().edit().putString(KEY_PROVIDER, id).apply()
            applyProviderDependentFields(id)
        }
        binding.apiKeyInput.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) saveText(KEY_API_KEY, binding.apiKeyInput)
        }
        binding.modelInput.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) saveText(KEY_MODEL, binding.modelInput)
        }
        binding.baseUrlInput.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) saveText(KEY_BASE_URL, binding.baseUrlInput)
        }
        bindSwitch(binding.switchFrontMatter, KEY_FRONT_MATTER)
        bindSwitch(binding.switchImages, KEY_IMAGES)
        bindSwitch(binding.switchPreview, KEY_PREVIEW)
        bindSwitch(binding.switchExcerpt, KEY_EXCERPT)
        bindSwitch(binding.switchBody, KEY_BODY)
    }

    private fun prefs() = getSharedPreferences(PREFS, MODE_PRIVATE)

    private fun load() {
        val provider = prefs().getString(KEY_PROVIDER, "gemini") ?: "gemini"
        binding.apiKeyInput.setText(prefs().getString(KEY_API_KEY, ""))
        binding.modelInput.setText(prefs().getString(KEY_MODEL, Summarizer.defaultModel(provider)))
        binding.baseUrlInput.setText(prefs().getString(KEY_BASE_URL, Summarizer.defaultBaseUrl(provider)))
        binding.switchFrontMatter.isChecked = prefs().getBoolean(KEY_FRONT_MATTER, false)
        binding.switchImages.isChecked = prefs().getBoolean(KEY_IMAGES, true)
        binding.switchPreview.isChecked = prefs().getBoolean(KEY_PREVIEW, false)
        binding.switchExcerpt.isChecked = prefs().getBoolean(KEY_EXCERPT, false)
        binding.switchBody.isChecked = prefs().getBoolean(KEY_BODY, true)
        applyProviderDependentFields(provider)
        val position = providers.indexOfFirst { it.id == provider }.coerceAtLeast(0)
        binding.providerInput.setText(providers[position].label, false)
    }

    private fun applyProviderDependentFields(provider: String) {
        binding.baseUrlLayout.isVisible = provider == "openai"
        binding.providerHint.text =
            if (provider == "openai") getString(R.string.openai_hint) else getString(R.string.gemini_hint)
        if (prefs().getString(KEY_MODEL, "").isNullOrBlank()) {
            binding.modelInput.setText(Summarizer.defaultModel(provider))
        }
    }

    private fun saveText(key: String, field: com.google.android.material.textfield.TextInputEditText) {
        prefs().edit().putString(key, field.text?.toString()?.trim()).apply()
    }

    private fun bindSwitch(button: com.google.android.material.switchmaterial.SwitchMaterial, key: String) {
        button.setOnCheckedChangeListener { _, checked ->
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
        private const val KEY_PROVIDER = "summarizeProvider"
        private const val KEY_API_KEY = "summarizeApiKey"
        private const val KEY_MODEL = "summarizeModel"
        private const val KEY_BASE_URL = "summarizeBaseUrl"
        private const val KEY_FRONT_MATTER = "includeFrontMatter"
        private const val KEY_IMAGES = "includeImages"
        private const val KEY_PREVIEW = "showPreview"
        private const val KEY_EXCERPT = "includeExcerpt"
        private const val KEY_BODY = "includeBody"
    }
}
