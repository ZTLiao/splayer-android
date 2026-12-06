package com.splayer.android

import com.splayer.android.data.model.firstBool
import com.splayer.android.data.model.firstInt
import com.splayer.android.data.model.firstLong
import com.splayer.android.data.model.firstObject
import com.splayer.android.data.model.firstString
import com.splayer.android.data.model.long
import com.splayer.android.data.model.objList
import com.splayer.android.data.model.parseJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonExtTest {

    @Test
    fun firstString_skipsBlankAndNull_fallsBackToNextKey() {
        val o = parseJson("""{"name":"  ","title":"Real","nickname":null}""")
        assertEquals("Real", o.firstString("name", "title", "nickname"))
        assertEquals("", o.firstString("missing", "nickname"))
    }

    @Test
    fun firstLong_handlesNumericStringsAndNull() {
        val o = parseJson("""{"id":"347230","fallback":9,"bad":"abc","nul":null}""")
        assertEquals(347230L, o.firstLong("id", "fallback"))
        // key 存在但值非法时走 long() 的默认值 0，不回退到后续 key
        assertEquals(0L, o.firstLong("bad", "fallback"))
        assertEquals(9L, o.firstLong("missing", "fallback"))
        assertEquals(0L, o.firstLong("nul", "missing"))
    }

    @Test
    fun firstInt_and_firstBool_tolerateTypeMismatch() {
        val o = parseJson("""{"count":"12","flag":"true","other":false}""")
        assertEquals(12, o.firstInt("count"))
        assertTrue(o.firstBool("flag"))
        assertFalse(o.firstBool("other"))
        assertFalse(o.firstBool("missing"))
    }

    @Test
    fun firstObject_and_objList_skipWrongTypes() {
        val o = parseJson("""{"al":{"id":1},"artists":[{"name":"A"},null,7,{"name":"B"}],"ar":"wrong"}""")
        assertEquals(1L, o.firstObject("ar", "al")?.long("id"))
        assertEquals(2, o.objList("artists").size)
        assertTrue(o.objList("ar").isEmpty())
        assertNull(o.firstObject("missing"))
    }

    @Test
    fun parseJson_rejectsInvalidInput() {
        assertEquals("{}", parseJson("{}").toString())
        var threw = false
        try {
            parseJson("not json")
        } catch (t: Throwable) {
            threw = true
        }
        assertTrue(threw)
    }
}
