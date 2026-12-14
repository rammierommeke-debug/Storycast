package org.pockettts.android.engine

import java.io.InputStream
import java.io.ByteArrayInputStream
import java.net.URI
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

data class Passage(val speaker: String, val text: String)

/** Conservative offline attribution: ambiguous dialogue stays with Dialogue. */
object DialogueDetector {
    private val quote = Regex("[\"“]([^\"”]+)[\"”]")
    private val after = Regex("^\\s*[,!.?—–-]*\\s*(?:([A-Z][\\p{L}'-]+)\\s+(?:said|asked|replied|whispered|shouted)|(?:said|asked|replied|whispered|shouted)\\s+([A-Z][\\p{L}'-]+))\\b")
    private val before = Regex("([A-Z][\\p{L}'-]+)\\s+(?:said|asked|replied|whispered|shouted)\\s*[:,]?\\s*$")
    fun detect(text: String): List<Passage> = buildList {
        text.split(Regex("\\n\\s*\\n")).filter { it.isNotBlank() }.forEach { paragraph ->
            var start = 0
            quote.findAll(paragraph).forEach { match ->
                val prefix = paragraph.substring(start, match.range.first)
                if (prefix.isNotBlank()) add(Passage("Narrator", prefix.trim()))
                val attribution = after.find(paragraph.substring(match.range.last + 1))
                val name = attribution?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }
                    ?: before.find(prefix)?.groupValues?.get(1) ?: "Dialogue"
                add(Passage(name, match.groupValues[1].trim()))
                start = match.range.last + 1
            }
            if (start < paragraph.length && paragraph.substring(start).isNotBlank())
                add(Passage("Narrator", paragraph.substring(start).trim()))
        }
    }.flatMap { passage ->
        // Bound each utterance without truncating an entire book at Android's TTS limit.
        passage.text.chunked(1500).map { Passage(passage.speaker, it) }
    }
}

object BookParser {
    private const val LIMIT = 32 * 1024 * 1024
    private fun readLimited(input: InputStream, limit: Int): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (output.size() < limit) {
            val read = input.read(buffer, 0, minOf(buffer.size, limit - output.size()))
            if (read < 0) break
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }
    fun txt(input: InputStream): String {
        val bytes = readLimited(input, LIMIT + 1)
        require(bytes.size <= LIMIT) { "TXT exceeds 32 MB" }
        return when {
            bytes.take(2) == listOf(0xff.toByte(), 0xfe.toByte()) -> String(bytes, Charsets.UTF_16LE).removePrefix("\uFEFF")
            bytes.take(2) == listOf(0xfe.toByte(), 0xff.toByte()) -> String(bytes, Charsets.UTF_16BE).removePrefix("\uFEFF")
            else -> String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        }
    }
    private fun xml(bytes: ByteArray) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        setFeature("http://xml.org/sax/features/external-general-entities", false)
        setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        isExpandEntityReferences = false
    }.newDocumentBuilder().apply { setEntityResolver { _, _ -> org.xml.sax.InputSource(java.io.StringReader("")) } }
        .parse(ByteArrayInputStream(bytes))

    fun epub(input: InputStream): String {
        val files = mutableMapOf<String, ByteArray>()
        var total = 0
        ZipInputStream(input).use { zip ->
            var count = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                require(++count <= 10000) { "Too many EPUB entries" }
                if (entry.isDirectory) continue
                require(!entry.name.startsWith('/') && ".." !in entry.name.split('/')) { "Invalid EPUB path" }
                val bytes = readLimited(zip, LIMIT - total + 1)
                total += bytes.size
                require(total <= LIMIT) { "Expanded EPUB exceeds 32 MB" }
                files[entry.name] = bytes
            }
        }
        require(!files.containsKey("META-INF/encryption.xml")) { "Encrypted EPUB is unsupported" }
        val container = xml(requireNotNull(files["META-INF/container.xml"]) { "Missing EPUB container" })
        val root = container.getElementsByTagNameNS("*", "rootfile").item(0) as? Element
            ?: error("Missing EPUB rootfile")
        val opfPath = root.getAttribute("full-path")
        val opf = xml(requireNotNull(files[opfPath]) { "Missing EPUB package" })
        val items = opf.getElementsByTagNameNS("*", "item")
        val manifest = (0 until items.length).associate {
            val item = items.item(it) as Element
            item.getAttribute("id") to item.getAttribute("href")
        }
        val spine = opf.getElementsByTagNameNS("*", "itemref")
        return (0 until spine.length).mapNotNull { index ->
            val ref = spine.item(index) as Element
            if (ref.getAttribute("linear") == "no") return@mapNotNull null
            val href = manifest[ref.getAttribute("idref")] ?: error("Broken EPUB spine")
            val path = URI("/$opfPath").resolve(href).normalize().path.removePrefix("/")
            val doc = xml(requireNotNull(files[path]) { "Missing EPUB chapter: $path" })
            val bodies = doc.getElementsByTagNameNS("*", "body")
            val body = bodies.item(0) ?: doc.documentElement
            fun walk(node: org.w3c.dom.Node): String {
                if (node.nodeType == org.w3c.dom.Node.TEXT_NODE) return node.nodeValue
                val name = node.localName ?: node.nodeName
                if (name in setOf("script", "style")) return ""
                val content = (0 until node.childNodes.length).joinToString("") { walk(node.childNodes.item(it)) }
                return if (name in setOf("p", "div", "h1", "h2", "h3", "br", "li")) "$content\n\n" else content
            }
            walk(body).trim()
        }.joinToString("\n\n").also { require(it.isNotBlank()) { "EPUB contains no readable text" } }
    }
}

