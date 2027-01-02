package com.kcorena.gpsjoystick.location

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ModeAdviceTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun neverAssumeRootOnAnUnknownDevice() {
        assertNull(recommendMode(false, RootStatus.CHECKING))
        assertEquals(LocationMode.ANDROID, recommendMode(false, RootStatus.NOT_SEEN))
        assertEquals(LocationMode.ANDROID, recommendMode(false, RootStatus.FAILED))
        assertEquals(LocationMode.ROOT, recommendMode(false, RootStatus.VISIBLE))
        assertEquals(LocationMode.ANDROID, initialLocationMode(null, false))
    }

    @Test fun anExistingGrantTakesPrecedenceOverAnUnverifiedTool() {
        for (status in RootStatus.entries - RootStatus.RUNNING) {
            assertEquals(LocationMode.ANDROID, recommendMode(true, status))
        }
        assertEquals(LocationMode.ROOT, recommendMode(true, RootStatus.RUNNING))
    }

    @Test fun checksOnlyFilesOnTheSearchPath() {
        assertFalse(rootToolVisible(null))
        assertFalse(rootToolVisible(""))
        val folder = temp.newFolder()
        val tool = temp.newFile("su")
        assertFalse(rootToolVisible(folder.absolutePath))
        if (!tool.canExecute()) assertTrue(tool.setExecutable(true))
        assertTrue(rootToolVisible(folder.absolutePath + File.pathSeparator + temp.root.absolutePath))
    }
}
