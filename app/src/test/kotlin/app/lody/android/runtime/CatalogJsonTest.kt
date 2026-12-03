package app.lody.android.runtime

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CatalogJsonTest {
    private fun session(baseBranch: String? = null) = CatalogSession(
        id = "s", machineId = "m", projectId = "p", title = "t", status = "idle",
        archived = false, pinned = false, createdAt = "2026-01-01T00:00:00Z",
        branchName = "feat/x", baseBranch = baseBranch,
    )

    @Test fun `the catalog row carries the base branch the Copy menu offers`() {
        val read = CatalogJson.session(session(), JSONObject().put("branchName", "feat/x").put("baseBranch", "main"))
        assertEquals("feat/x", read.branchName)
        assertEquals("main", read.baseBranch)
    }

    @Test fun `the base branch survives the disk cache round trip`() {
        val cached = CatalogJson.putSession(JSONObject(), session(baseBranch = "main"))
        assertEquals("main", cached.optString("baseBranch"))
        assertEquals("main", CatalogJson.session(session(), cached).baseBranch)
    }

    @Test fun `a row without a base branch reads null and writes nothing`() {
        assertNull(CatalogJson.session(session(), JSONObject()).baseBranch)
        assertEquals(false, CatalogJson.putSession(JSONObject(), session()).has("baseBranch"))
    }
}
