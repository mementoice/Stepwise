package dev.stepwise.app

import org.junit.Assert.*
import org.junit.Test

class ToolsTest {
    private val leaf = Step("Sort laundry")
    private val tasks = listOf(Step("Clean", children = listOf(leaf)))

    @Test fun treeRoundTrip() {
        assertEquals(tasks, decode(tasks.encode()))
    }

    @Test fun foldedStateIsSaved() {
        val folded = listOf(tasks.single().copy(collapsed = true))
        assertEquals(folded, decode(folded.encode()))
    }

    @Test fun completionMovesBothWays() {
        val finished = tasks.change(leaf.id) { it.toggle(true) }
        assertTrue(finished.single().done)
        assertEquals(tasks, finished.change(tasks.single().id) { it.toggle(false) })
    }

    @Test fun deletionKeepsParent() {
        assertTrue(tasks.change(leaf.id) { null }.single().children.isEmpty())
    }

    @Test fun fencedOutput() {
        assertEquals("Pack", parseSteps("```json\n[\"Pack\"]\n```").single().text)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectInvalidOutput() {
        parseSteps("[\"valid\",42]")
    }
}
