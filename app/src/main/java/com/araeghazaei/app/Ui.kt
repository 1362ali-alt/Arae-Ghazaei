package com.araeghazaei.app

import android.content.Context
import android.content.Intent
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.StyleSpan
import android.graphics.Typeface
import android.text.style.ForegroundColorSpan

object Ui {
    fun highlight(text: String, query: String): CharSequence {
        if (query.isBlank()) return text
        val terms = query.split(' ', '\u200c', '،', ',').map { it.trim() }
            .filter { it.length >= 2 }.distinct()
        if (terms.isEmpty()) return text
        val spanned = SpannableString(text)
        for (t in terms) {
            var from = text.indexOf(t)
            var guard = 0
            while (from >= 0 && guard < 200) {
                spanned.setSpan(
                    BackgroundColorSpan(0xFFFFE082.toInt()), from, from + t.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                spanned.setSpan(
                    StyleSpan(Typeface.BOLD), from, from + t.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                from = text.indexOf(t, from + t.length)
                guard++
            }
        }
        return spanned
    }

    fun shareText(context: Context, text: String, chooser: String = "اشتراک‌گذاری رای") {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(i, chooser))
    }

    fun faNumber(n: Int): String = String.format("%,d", n)
        .replace(',', '٬')
        .map { if (it in '0'..'9') '۰' + (it - '0') else it }
        .joinToString("")
}
