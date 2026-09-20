package com.echo.yatra

import android.content.Context
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.echo.yatra.utils.LocaleHelper

open class BaseActivity : AppCompatActivity() {

    fun applySystemBarInsets(
        view: View?,
        applyTop: Boolean = true,
        applyBottom: Boolean = true,
        applyIme: Boolean = false
    ) {
        if (view == null) return
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val top = if (applyTop) systemBars.top else 0
            val bottom = when {
                applyIme && applyBottom -> maxOf(systemBars.bottom, ime.bottom)
                applyBottom -> systemBars.bottom
                else -> 0
            }
            v.setPadding(systemBars.left, top, systemBars.right, bottom)
            insets
        }
    }

    private var activeLanguageCode: String? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.onAttach(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        activeLanguageCode = LocaleHelper.getLanguage(this)
        super.onCreate(savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        val currentLang = LocaleHelper.getLanguage(this)
        if (activeLanguageCode != null && activeLanguageCode != currentLang) {
            activeLanguageCode = currentLang
            recreate()
        }
    }

    fun showLanguageSelectionDialog(onSelected: (() -> Unit)? = null) {
        val languages = LocaleHelper.SUPPORTED_LANGUAGES
        val currentLang = LocaleHelper.getLanguage(this)

        val items = languages.map { "${it.nativeName} (${it.englishName})" }.toTypedArray()
        val checkedIndex = languages.indexOfFirst { it.code == currentLang }.coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.choose_language_title))
            .setSingleChoiceItems(items, checkedIndex) { dialog, which ->
                val selected = languages[which]
                if (selected.code != currentLang) {
                    LocaleHelper.setLocale(this, selected.code)
                    activeLanguageCode = selected.code
                    dialog.dismiss()
                    onSelected?.invoke() ?: recreate()
                } else {
                    dialog.dismiss()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
