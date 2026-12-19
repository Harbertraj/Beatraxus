package com.beatraxus.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricWordLocateTest {
    /** Mirrors the loop in buildWords: each word is searched from the end of the one before it. */
    private fun starts(text: String, words: List<String>): List<Int> {
        var idx = 0
        return words.map { w ->
            val s = locateWordStart(text, w, idx)
            idx = (s + w.length).coerceAtMost(text.length)
            s
        }
    }

    @Test fun repeatedTextWithoutSpacesIsMappedInOrder() {
        // "abcd-abcd" timed as ab / cd / - / ab / cd. Skipping a character after "ab" used to send "cd" to the LATER cd.
        assertEquals(listOf(0, 2, 4, 5, 7), starts("abcd-abcd", listOf("ab", "cd", "-", "ab", "cd")))
    }

    @Test fun tamilLineWithRepeatedWordMapsEachWordToItsOwnPlace() {
        // The line from the bug report: the same word twice, joined by a hyphen, timed in pieces.
        val text = "\u0BAA\u0BB0\u0BB5\u0B9A\u0BAE\u0BBE\u0B95-\u0BAA\u0BB0\u0BB5\u0B9A\u0BAE\u0BBE\u0B95"
        val words = listOf(
            "\u0BAA\u0BB0\u0BB5\u0B9A", "\u0BAE\u0BBE\u0B95", "-", "\u0BAA\u0BB0\u0BB5\u0B9A", "\u0BAE\u0BBE\u0B95"
        )
        assertEquals(listOf(0, 4, 7, 8, 12), starts(text, words))
    }

    @Test fun spaceSeparatedWordsStillFindTheirStart() {
        assertEquals(listOf(0, 4, 8), starts("foo bar foo", listOf("foo", "bar", "foo")))
    }

    @Test fun aWordThatIsNotInTheTextStartsWhereThePreviousOneEnded() {
        assertEquals(1, locateWordStart("abc", "zz", 1))
    }
}
