package dev.mean.app

import java.time.LocalDate
import java.time.ZoneId

// Negative keys are reserved for these bundled works. Showing the gallery never seeds SQLite.
internal val sampleNotes: List<Note> by lazy {
    val date = LocalDate.now().minusDays(1)
    listOf(
        "湖畔来信" to "一间小屋，两重山影。\n\n窗台上的信纸铺了一夜。早晨推开窗，先看见水里的山，再抬头看见云沿着屋脊往远处走。\n\n这里没有邮筒。等下一班船到了，我就把信交给船长。",
        "风经过书页" to "风把书翻到我喜欢的那一页，又替我读了一遍。\n\n—— 窗边札记",
        "暮色落在水上" to "山和水之间，最后一束光。\n\n鸟群贴着远山飞，一点一点，把傍晚缝在了湖上。",
        "散步时想的事" to "沿河往北走。\n\n记下桥下的回声，卖花人摊前的三种颜色，还有拐角那家永远比别人先开灯的店。",
        "山的那一边" to "外婆说，山的那一边还有一个夏天。\n\n我沿着小路找了半天，翻过山只看见一座关门的小学。窗台上摆着一排搪瓷杯，杯底有几颗干瘪的凤仙花籽。\n\n我装了两颗，带回家种在外婆窗下。",
        "在博物馆里看海" to "展厅尽头，海浪卷起一角。\n\n隔着一根细绳，听见脚下的地板轻响。看画的人都往前挪了半步，像在等潮水退去。",
        "傍晚的公路" to "路过最后一个站牌，车窗里只剩一小截晚霞。",
        "山谷来信" to "天刚亮时，渡口有两条小船。\n\n一条朝山谷里去，一条留在岸边，船舱里盛着昨夜的雨。"
    ).mapIndexed { index, (title, body) ->
        val stamp = date.minusDays(index / 2L).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()
        Note(-1L - index, title, body, stamp.toEpochMilli(), false)
    }
}

internal fun sampleCover(id: Long) = when (id) {
    -1L -> R.drawable.lake
    -3L -> R.drawable.sunset
    -5L -> R.drawable.hills
    -6L -> R.drawable.sea
    -7L -> R.drawable.road
    -8L -> R.drawable.valley
    else -> null
}
