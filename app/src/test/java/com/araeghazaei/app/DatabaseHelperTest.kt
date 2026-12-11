package com.araeghazaei.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DatabaseHelperTest {

    @Test
    fun `extractArticleNumbers returns null for null input`() {
        assertNull(DatabaseHelper.extractArticleNumbers(null))
    }

    @Test
    fun `extractArticleNumbers returns null for empty string`() {
        assertNull(DatabaseHelper.extractArticleNumbers(""))
    }

    @Test
    fun `extractArticleNumbers extracts single article number`() {
        assertEquals("358", DatabaseHelper.extractArticleNumbers("ماده 358 قانون مجازات اسلامی"))
    }

    @Test
    fun `extractArticleNumbers extracts multiple article numbers`() {
        assertEquals("304 302", DatabaseHelper.extractArticleNumbers("ماده 304 و ماده 302 قانون مجازات اسلامی"))
    }

    @Test
    fun `extractArticleNumbers extracts numbers with Persian digits`() {
        assertEquals("۲ ۳", DatabaseHelper.extractArticleNumbers("ماده ۲ و ماده ۳ قانون مدنی"))
    }

    @Test
    fun `extractArticleNumbers deduplicates numbers`() {
        assertEquals("۲", DatabaseHelper.extractArticleNumbers("ماده ۲ ماده ۲ قانون مدنی"))
    }

    @Test
    fun `extractArticleNumbers handles text without articles`() {
        assertNull(DatabaseHelper.extractArticleNumbers("این متن شامل شماره مواد نیست"))
    }

    @Test
    fun `extractArticleNumbers extracts from tabnote format`() {
        assertEquals("۵", DatabaseHelper.extractArticleNumbers("تبصره 1 ماده 5 قانون"))
    }
}
