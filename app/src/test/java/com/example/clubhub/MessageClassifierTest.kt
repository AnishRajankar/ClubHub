package com.example.clubhub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageClassifierTest {
    @Test
    fun meetingAnnouncementIsHighlighted() {
        val result = MessageClassifier.classify("The meeting is tomorrow at 5 PM in AB1-204.")
        assertTrue(result.important)
        assertEquals("Meetings", result.category)
    }

    @Test
    fun deadlineAnnouncementIsHighlighted() {
        val result = MessageClassifier.classify("Deadline: submit the form by tonight.")
        assertTrue(result.important)
        assertEquals("Deadlines", result.category)
    }

    @Test
    fun casualConversationIsNotAutomaticallyImportant() {
        val result = MessageClassifier.classify("Hey everyone, hope you are doing well!")
        assertFalse(result.important)
        assertEquals("General", result.category)
    }
}
