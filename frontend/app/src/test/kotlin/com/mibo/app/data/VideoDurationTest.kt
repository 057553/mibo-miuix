package com.mibo.app.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** 视频时长外显：封面角标的数据来源，各种字段形态都要认。 */
class VideoDurationTest {

    @Test
    fun parsesSecondsNumber() {
        val page = JSONObject("""{"media_info":{"duration":83.6}}""")
        assertEquals(84, videoDurationSec(page, page.optJSONObject("media_info")))
    }

    @Test
    fun parsesColonString() {
        val page = JSONObject("""{"video_duration":"1:23"}""")
        assertEquals(83, videoDurationSec(page, null))
        val hour = JSONObject("""{"duration":"1:02:03"}""")
        assertEquals(3723, videoDurationSec(hour, null))
    }

    @Test
    fun parsesMillis() {
        val page = JSONObject("""{"media_info":{"duration_ms":83000}}""")
        assertEquals(83, videoDurationSec(page, page.optJSONObject("media_info")))
    }

    @Test
    fun missingOrGarbageIsZero() {
        assertEquals(0, videoDurationSec(JSONObject("{}"), null))
        assertEquals(0, videoDurationSec(JSONObject("""{"duration":"abc"}"""), null))
        assertEquals(0, videoDurationSec(JSONObject("""{"duration":0}"""), null))
    }
}
