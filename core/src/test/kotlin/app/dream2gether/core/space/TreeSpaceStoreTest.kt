package app.dream2gether.core.space

import app.dream2gether.core.model.Member
import app.dream2gether.core.model.Space
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A document tree in memory, behaving like Android's picker tree: names, no paths. */
class MemNode(override val name: String, override val isDirectory: Boolean) : DocNode {
    private val kids = mutableListOf<MemNode>()
    var parent: MemNode? = null
    var bytes = ByteArray(0)
    var writes = 0

    override fun child(name: String) = kids.firstOrNull { it.name == name }
    override fun children(): List<DocNode> = kids.toList()
    override fun createDirectory(name: String) = add(MemNode(name, true))
    override fun createFile(name: String) = add(MemNode(name, false))
    override fun readBytes() = bytes
    override fun writeBytes(bytes: ByteArray) { this.bytes = bytes; writes++ }
    override fun delete() { parent?.kids?.remove(this) }

    private fun add(n: MemNode): MemNode {
        check(child(n.name) == null) { "duplicate ${n.name}" }
        n.parent = this
        kids += n
        return n
    }
}

class TreeSpaceStoreTest {
    @Test
    fun `writes create folders on the way, rewrites replace content`() {
        val root = MemNode("space", true)
        val store = TreeSpaceStore(root)
        store.writeText("moments/2026-10/m-1.md", "one")
        store.writeText("moments/2026-10/m-1.md", "uno")
        store.writeText("moments/2026-11/m-2.md", "two")
        assertEquals("uno", store.readText("moments/2026-10/m-1.md"))
        assertEquals(listOf("moments/2026-10/m-1.md", "moments/2026-11/m-2.md"), store.listFiles("moments"))
        assertEquals(1, root.child("moments")!!.children().count { it.name == "2026-10" }, "no duplicate folders")
    }

    @Test
    fun `missing things, folders and deletes`() {
        val store = TreeSpaceStore(MemNode("space", true))
        assertNull(store.readText("nope.md"))
        assertFalse(store.exists("moments"))
        store.ensureDir("moments")
        assertTrue(store.exists("moments"))
        assertNull(store.readText("moments"), "a folder isn't text")
        assertEquals(emptyList(), store.listFiles("moments"))
        store.writeText("a.md", "x")
        store.delete("a.md")
        assertFalse(store.exists("a.md"))
        assertFailsWith<IllegalArgumentException> { store.writeText("../escape.md", "x") }
    }

    @Test
    fun `a whole space and demo can live in a tree`() {
        val store = TreeSpaceStore(MemNode("space", true))
        DemoSpace.create(store)
        assertEquals(12, SpaceReader.nights(store).size)
        assertEquals(12, SpaceReader.moments(store).size)
        assertEquals("Alex & Sam (demo)", SpaceReader.space(store).name)
        assertFailsWith<SpaceInit.AlreadyASpace> {
            SpaceInit.create(store, Space("x", listOf(Member("a", "A")), timezone = "UTC"))
        }
    }

    @Test
    fun `member ids from names`() {
        assertEquals("noah", Member.idFrom("Noah"))
        assertEquals("noah-b", Member.idFrom(" Noah B. "))
        assertEquals("me", Member.idFrom("😊"))
        Member(Member.idFrom("Ana-María"), "Ana-María")
    }
}
