package app.lody.android.runtime

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SystemNoticeEventsTest {
    @Test
    fun parsesValidSettledNoticeWithTargetsSourceAndTurn() {
        val item = JSONObject()
            .put("itemId", "notice-1")
            .put("type", "system_notice")
            .put("name", "session_settled")
            .put(
                "meta",
                JSONObject()
                    .put(
                        "targets",
                        JSONArray().put(
                            JSONObject()
                                .put("sessionId", " child-1 ")
                                .put("title", " Child Title ")
                                .put("settledAt", 1700000000000.0)
                                .put("deferred", true),
                        ),
                    )
                    .put(
                        "sourceSession",
                        JSONObject()
                            .put("sessionId", " parent-1 ")
                            .put("title", " Parent Title "),
                    )
                    .put("sourceTurnId", " turn-1 "),
            )

        val parsed = SystemNoticeEvents.parse(item) as SystemNotice.Settled
        assertEquals("notice-1", parsed.itemId)
        assertEquals(
            listOf(SystemNotice.SettledTarget("child-1", "Child Title", 1700000000000L, true)),
            parsed.targets,
        )
        assertEquals(SystemNotice.SettledSource("parent-1", "Parent Title"), parsed.sourceSession)
        assertEquals("turn-1", parsed.sourceTurnId)
    }

    @Test
    fun rejectsEmptyTargetsAndSkipsBlankIdsAndNonFiniteTimestamps() {
        val emptyTargets = JSONObject()
            .put("itemId", "n1")
            .put("type", "system_notice")
            .put("name", "session_settled")
            .put("meta", JSONObject().put("targets", JSONArray()))
        assertNull(SystemNoticeEvents.parse(emptyTargets))

        val blankIdOnly = JSONObject()
            .put("itemId", "n2")
            .put("type", "system_notice")
            .put("name", "session_settled")
            .put(
                "meta",
                JSONObject().put(
                    "targets",
                    JSONArray().put(JSONObject().put("sessionId", "   ")),
                ),
            )
        assertNull(SystemNoticeEvents.parse(blankIdOnly))

        val mixed = JSONObject()
            .put("itemId", "n3")
            .put("type", "system_notice")
            .put("name", "session_settled")
            .put(
                "meta",
                JSONObject()
                    .put(
                        "targets",
                        JSONArray()
                            .put(JSONObject().put("sessionId", ""))
                            .put(
                                JSONObject()
                                    .put("sessionId", "s2")
                                    .put("title", "   ")
                                    .put("settledAt", "bad")
                                    .put("deferred", false),
                            ),
                    )
                    .put("sourceSession", JSONObject().put("sessionId", "  ").put("title", "Ignored")),
            )

        val parsed = SystemNoticeEvents.parse(mixed) as SystemNotice.Settled
        assertEquals(listOf(SystemNotice.SettledTarget("s2", null, null, false)), parsed.targets)
        assertNull(parsed.sourceSession)
        assertNull(parsed.sourceTurnId)
    }
}
