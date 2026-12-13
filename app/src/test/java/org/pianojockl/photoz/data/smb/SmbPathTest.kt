package org.pianojockl.photoz.data.smb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmbPathTest {

    @Test
    fun `empty and slash parse to root`() {
        assertEquals("/", SmbPath.parse("").value)
        assertEquals("/", SmbPath.parse("/").value)
        assertTrue(SmbPath.parse("/").isRoot)
    }

    @Test
    fun `redundant separators are normalised`() {
        assertEquals("/new/photos", SmbPath.parse("/new//photos/").value)
        assertEquals("/new/photos", SmbPath.parse("new/./photos").value)
    }

    @Test
    fun `dot dot resolves and cannot escape the root`() {
        assertEquals("/b", SmbPath.parse("a/../b").value)
        assertEquals("/a", SmbPath.parse("../../a").value)
        assertEquals("/", SmbPath.parse("..").value)
    }

    @Test
    fun `child and parent round trip`() {
        val parent = SmbPath.parse("/new")
        val child = parent.child("250731 Italien")
        assertEquals("/new/250731 Italien", child.value)
        assertEquals(parent, child.parent())
        assertNull(SmbPath.Root.parent())
        assertFalse(child.isRoot)
    }

    @Test
    fun `name is the last segment`() {
        assertEquals("Italien", SmbPath.parse("/new/Italien").name)
        assertEquals("", SmbPath.Root.name)
    }

    @Test
    fun `walk yields ancestors down to the root`() {
        val walked = SmbPath.parse("/new/Italien").walk().map { it.value }.toList()
        assertEquals(listOf("/new/Italien", "/new", "/"), walked)
    }
}
