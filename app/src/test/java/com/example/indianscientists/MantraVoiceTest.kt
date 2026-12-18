package com.example.indianscientists

import com.example.indianscientists.playback.MantraVoice
import org.junit.Assert.assertEquals
import org.junit.Test

class MantraVoiceTest {
    @Test
    fun `om is spelled out and each line ends with one pause`() = assertEquals(
        "ओम् त्र्यम्बकं यजामहे सुगन्धिं पुष्टिवर्धनम्। उर्वारुकमिव बन्धनान्मृत्योर्मुक्षीय मामृतात्।",
        MantraVoice.speakable("ॐ त्र्यम्बकं यजामहे सुगन्धिं पुष्टिवर्धनम्।\nउर्वारुकमिव बन्धनान्मृत्योर्मुक्षीय माऽमृतात्॥"),
    )

    @Test
    fun `a line without a verse mark gets a short pause`() =
        assertEquals("शान्ताकारं भुजगशयनं, विश्वाधारं।", MantraVoice.speakable("शान्ताकारं भुजगशयनं\nविश्वाधारं।"))
}
