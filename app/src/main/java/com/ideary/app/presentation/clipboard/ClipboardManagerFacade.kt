package com.ideary.app.presentation.clipboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

/**
 * Abstraction over Android system clipboard to enable deterministic JVM testing
 * and seamless Android runtime integration.
 */
interface ClipboardManagerFacade {
    /**
     * Copies the given [text] to the clipboard with an optional [label].
     */
    fun copyText(text: String, label: String = "Ideary Note")

    /**
     * Retrieves the primary clip text from the clipboard if available.
     */
    fun getText(): String?
}

/**
 * Production implementation delegating to Android system [ClipboardManager].
 */
class DefaultClipboardManagerFacade(
    private val context: Context
) : ClipboardManagerFacade {

    private val clipboardManager: ClipboardManager? by lazy {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }

    override fun copyText(text: String, label: String) {
        val clip = ClipData.newPlainText(label, text)
        clipboardManager?.setPrimaryClip(clip)
    }

    override fun getText(): String? {
        val item = clipboardManager?.primaryClip?.getItemAt(0)
        return item?.text?.toString()
    }
}

/**
 * In-memory test fixture for pure JVM tests without Android system service dependencies.
 */
class TestClipboardManagerFacade(
    private var currentText: String? = null
) : ClipboardManagerFacade {

    override fun copyText(text: String, label: String) {
        currentText = text
    }

    override fun getText(): String? = currentText
}
