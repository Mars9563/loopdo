package app.loopdo.connector

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import kotlin.test.Test
import kotlin.test.assertEquals

class DataDirTest {
    @Test
    fun `the data folder, which holds the session and a copy of everything, is the owner's alone`() {
        val base = Files.createTempDirectory("loopdo-dir").toFile()
        try {
            val dir = File(base, "a/b")
            fun perms() = PosixFilePermissions.toString(Files.getPosixFilePermissions(dir.toPath()))
            assertEquals(dir, privateDir(dir))
            assertEquals("rwx------", perms())
            Files.setPosixFilePermissions(dir.toPath(), PosixFilePermissions.fromString("rwxr-xr-x"))
            privateDir(dir)
            assertEquals("rwx------", perms(), "an existing folder is tightened too")
        } finally {
            base.deleteRecursively()
        }
    }
}
