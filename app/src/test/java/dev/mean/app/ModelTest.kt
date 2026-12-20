package dev.mean.app
import org.junit.Assert.*
import org.junit.Test

class ModelTest {
    @Test fun clockRoundTrip(){for(i in 0..1439)assertEquals(i,parseClock(clockTime(i)))}
    @Test fun wideColon(){assertEquals(545,parseClock("9：05"));for(s in listOf("25:12","10:90","12:4","-2:03",""))assertNull(parseClock(s))}
    @Test fun textAndStars(){
        val a=Note(1L,"","清晨，船还没有来。\n灯火。",4L,true)
        assertEquals("清晨，船还没有来。",a.displayTitle)
        val b=a.copy(id=2L,starred=false)
        assertEquals(listOf(a),listOf(a,b).matching("灯火",true)); assertTrue(listOf(a).matching("山顶",false).isEmpty())
    }
}
