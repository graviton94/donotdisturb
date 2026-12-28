package com.graviton94.notificationcleaner.core

import kotlin.test.*
import kotlinx.serialization.json.*

class SeasonPreviewTest {
    private fun players(n:Int)=(1..n).associate { "$it" to SeasonPreview.Standing(2,(11-it).toLong()) }
    @Test fun tiesAcrossBothCuts() {
        val p=players(10).toMutableMap()
        p["3"]=p.getValue("2");p["9"]=p.getValue("8")
        val result=SeasonPreview.settle(p,1,true)
        for(i in listOf("2","3","8","9")) assertEquals("tieAcrossCut",result[i]!!.reason)
        assertEquals(3,result["1"]!!.next);assertEquals(1,result["10"]!!.next)
    }
    @Test fun newAndAbsent() {
        val small=players(4)+("out" to SeasonPreview.Standing(9,null))
        assertEquals(2,SeasonPreview.settle(small,1,true)["1"]!!.next)
        val res=SeasonPreview.settle(small+("new" to SeasonPreview.Standing(0,100)),2,true)
        assertEquals(1,res["new"]!!.next);assertEquals(9,res["out"]!!.next)
    }
    @Test fun replacesOnce() {
        val p=players(5)
        assertNull(SeasonPreview.settle(p,0,false)["1"]!!.next)
        val res=SeasonPreview.settle(p,1,true)
        assertEquals(res,SeasonPreview.settle(p,1,true,res))
        val changed=p+("1" to SeasonPreview.Standing(3,0))
        assertEquals(1,SeasonPreview.settle(changed,2,true,res)["1"]!!.next)
        assertEquals(res,SeasonPreview.settle(changed,2,true,res,true))
    }
    @Test fun milestone() {
        assertEquals("240",SeasonPreview.next(21260)!!["remaining"]!!.jsonPrimitive.content)
        assertEquals("5500",SeasonPreview.next(4500)!!["target"]!!.jsonPrimitive.content)
        assertNull(SeasonPreview.next(Int.MAX_VALUE))
    }
}
