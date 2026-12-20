package dev.mean.app

import java.time.LocalDate
import java.util.Locale

data class Prefs(val theme: Int=0, val reduce: Boolean=false, val fontSize: Int=18)
data class Task(val id:Long, val day:LocalDate, val minute:Int, val title:String, val done:Boolean) {
    init { require(minute in 0..1439) }
    val time get()=clockTime(minute)
}
fun clockTime(minute:Int):String = String.format(Locale.ROOT,"%02d:%02d", minute/60, minute%60)
fun parseClock(text:String):Int? {
    val m=Regex("([0-9]{1,2})[:：]([0-9]{2})").matchEntire(text.trim())?:return null
    val h=m.groupValues[1].toInt();val min=m.groupValues[2].toInt()
    return if(h<24&&min<60)h*60+min else null
}
data class Note(val id:Long,val title:String,val body:String,val updated:Long,val starred:Boolean) {
    val displayTitle get()=title.trim().ifEmpty {body.trimStart().substringBefore('\n').trim().take(32).ifBlank {"未命名文稿"}}
}
fun List<Note>.matching(query:String,onlyStarred:Boolean)=filter{(!onlyStarred||it.starred)&&(query.isBlank()||it.title.contains(query.trim(),true)||it.body.contains(query.trim(),true))}
