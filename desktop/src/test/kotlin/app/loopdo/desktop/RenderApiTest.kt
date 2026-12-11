package app.loopdo.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Quick add (a transparent window) never reaches the screen when Skia draws through NVIDIA's own GLX under XWayland
 * (owner's laptop, 2026-11-25); through Mesa's GLX it is right. Software drawing is the safe fallback but runs at about
 * 27 fps on the 2560x1440 / 165 Hz panel (measured 2026-12-11), so OpenGL is used whenever Mesa's GLX is selected.
 */
class RenderApiTest {
    private val mesa = mapOf("__GLX_VENDOR_LIBRARY_NAME" to "mesa")

    @Test fun `OpenGL when the launcher selected Mesa's GLX`() {
        assertEquals("OPENGL", renderApiToSet(env = mesa, property = null))
        assertEquals("OPENGL", renderApiToSet(env = mesa + ("SKIKO_RENDER_API" to " "), property = ""), "blank choices count as none")
    }

    @Test fun `software when nothing safe is selected`() {
        assertEquals("SOFTWARE", renderApiToSet(env = emptyMap(), property = null), "started without the launcher")
        assertEquals("SOFTWARE", renderApiToSet(env = mapOf("__GLX_VENDOR_LIBRARY_NAME" to "nvidia"), property = null), "NVIDIA's GLX hides the quick-add window")
        assertEquals("SOFTWARE", renderApiToSet(env = mapOf("SKIKO_RENDER_API" to " "), property = ""))
    }

    @Test fun `the user's own choice always stands`() {
        assertNull(renderApiToSet(env = mapOf("SKIKO_RENDER_API" to "OPENGL"), property = null), "the environment's choice stands")
        assertNull(renderApiToSet(env = emptyMap(), property = "OPENGL"), "so does -Dskiko.renderApi")
        assertNull(renderApiToSet(env = mesa + ("SKIKO_RENDER_API" to "SOFTWARE"), property = null))
    }
}
