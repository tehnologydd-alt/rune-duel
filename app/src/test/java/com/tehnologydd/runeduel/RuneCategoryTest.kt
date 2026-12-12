package com.tehnologydd.runeduel

import com.tehnologydd.runeduel.domain.*
import org.junit.Assert.*
import org.junit.Test

class RuneCategoryTest {
    @Test fun everyRuneBelongsToExactlyOneCategory() {
        assertEquals(24,RuneCatalog.all.size)
        RuneCatalog.all.forEach { r ->
            assertEquals(r.name,1,RuneCategory.entries.count{it.accepts(r)})
        }
    }
    @Test fun categoriesFollowActualMagicKinds() {
        assertEquals(5,RuneCatalog.all.count{RuneCategory.ATTACK.accepts(it)})
        assertEquals(4,RuneCatalog.all.count{RuneCategory.DEFENSE.accepts(it)})
        assertEquals(11,RuneCatalog.all.count{RuneCategory.SUPPORT.accepts(it)})
        assertEquals(4,RuneCatalog.all.count{RuneCategory.SPECIAL.accepts(it)})
        assertTrue(RuneCategory.SUPPORT.accepts(RuneCatalog.get("ᛒ")))
        assertTrue(RuneCategory.SPECIAL.accepts(RuneCatalog.get("ᚨ")))
    }
}
