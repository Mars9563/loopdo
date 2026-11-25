package app.loopdo.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Quick add (a transparent window) is a pure black box when Skia draws through NVIDIA's OpenGL (owner's laptop, 2026-11-25). */
class RenderApiTest {
    @Test fun `software drawing unless the user chose something`() {
        assertEquals("SOFTWARE", renderApiToSet(env = emptyMap(), property = null))
        assertNull(renderApiToSet(env = mapOf("SKIKO_RENDER_API" to "OPENGL"), property = null), "the environment's choice stands")
        assertNull(renderApiToSet(env = emptyMap(), property = "OPENGL"), "so does -Dskiko.renderApi")
        assertEquals("SOFTWARE", renderApiToSet(env = mapOf("SKIKO_RENDER_API" to " "), property = ""))
    }
}
