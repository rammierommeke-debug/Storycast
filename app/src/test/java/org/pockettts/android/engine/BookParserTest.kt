package org.pockettts.android.engine

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry

class BookParserTest {
    @Test fun attributesSpeakersAndPreservesNarration() {
        val parts = DialogueDetector.detect("A door opened. “Hello,” said Alice.\n\nBob asked: \"Who is there?\"")
        assertEquals(listOf("Narrator", "Alice", "Narrator", "Narrator", "Bob"), parts.map { it.speaker })
        assertEquals("Hello,", parts[1].text)
    }
    @Test fun ambiguousDialogueIsNotInvented() {
        assertEquals("Dialogue", DialogueDetector.detect("\"Hello\"").single().speaker)
    }
    @Test fun doesNotTruncateLongBooks() {
        val source = "a".repeat(15001)
        val parts = DialogueDetector.detect(source)
        assertTrue(parts.all { it.text.length <= 1500 })
        assertEquals(source, parts.joinToString("") { it.text })
    }
    @Test fun readsUtf16() {
        val bytes = byteArrayOf(0xff.toByte(), 0xfe.toByte()) + "Hello".toByteArray(Charsets.UTF_16LE)
        assertEquals("Hello", BookParser.txt(ByteArrayInputStream(bytes)))
    }
    private fun epub(vararg entries: Pair<String, String>): ByteArrayInputStream {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip -> entries.forEach { (name, value) ->
            zip.putNextEntry(ZipEntry(name)); zip.write(value.toByteArray()); zip.closeEntry()
        } }
        return ByteArrayInputStream(output.toByteArray())
    }
    @Test fun epubFollowsSpineRatherThanArchiveOrder() {
        val input = epub(
            "META-INF/container.xml" to "<container><rootfiles><rootfile full-path='OPS/book.opf'/></rootfiles></container>",
            "OPS/book.opf" to "<package><manifest><item id='a' href='a.xhtml'/><item id='b' href='b.xhtml'/></manifest><spine><itemref idref='b'/><itemref idref='a'/></spine></package>",
            "OPS/a.xhtml" to "<html><body><p>Second</p></body></html>",
            "OPS/b.xhtml" to "<html><body><p>First</p><script>hidden</script></body></html>"
        )
        assertEquals("First\n\nSecond", BookParser.epub(input))
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsTraversal() {
        BookParser.epub(epub("../escape" to "bad"))
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsEncryptedBooks() {
        BookParser.epub(epub("META-INF/encryption.xml" to "<encryption/>"))
    }
}
