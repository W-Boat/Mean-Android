package dev.mean.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Rule
import org.junit.Test

class ClientTest {
    @get:Rule val compose=createAndroidComposeRule<MainActivity>()
    private fun capture(label:String){
        val folder=InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)?:return
        compose.waitForIdle()
        val image=compose.onRoot().captureToImage().asAndroidBitmap()
        File(folder,"$label.png").outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
    }
    @Test fun landingAndTabs(){
        compose.waitUntil(12000){compose.onAllNodesWithContentDescription("日池").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithContentDescription("日池").assertIsSelected();capture("01-day")
        compose.onNodeWithContentDescription("新建").performClick()
        compose.onNodeWithText("随手记").assertExists();capture("02-quick")
        compose.onNodeWithText("和 AI 对话").performClick()
        compose.onNodeWithText("从哪里读起？").assertExists();capture("09-agent")
        compose.onNodeWithText("看本周阅读数据").performScrollTo().performClick()
        compose.onNodeWithText("近七天阅读").assertExists()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithContentDescription("返回").performClick()
        listOf("收藏","书桌","我的").forEachIndexed{i,name->
            compose.onNode(hasContentDescription(name) and hasClickAction()).performClick().assertIsSelected()
            capture("0${i+3}-space")
        }
        compose.onNodeWithText("控件实验室").assertIsDisplayed().performClick()
        compose.onNodeWithText("基础与触感").assertExists();capture("06-lab")
    }
    @Test fun writeAndReopenFromLibrary(){
        compose.waitUntil(12000){compose.onAllNodesWithContentDescription("新建").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithContentDescription("新建").performClick()
        compose.onNodeWithText("随手记").performClick()
        compose.onNodeWithContentDescription("文稿标题").performTextInput("渡口来信")
        compose.onNodeWithContentDescription("正文").performTextInput("清晨，船还没有来。\n\n卖早点的人推车走过石阶，竹屉上升起一阵薄雾。")
        compose.onNodeWithContentDescription("收藏文稿").performClick()
        compose.activityRule.scenario.onActivity { activity ->
            androidx.core.view.WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime())
        }
        compose.waitForIdle()
        capture("07-editor")
        compose.onNodeWithText("文稿").performClick()
        compose.onNodeWithContentDescription("收藏").assertIsSelected()
        capture("08-shelf")
        compose.onNodeWithText("渡口来信").assertExists()
        compose.onNodeWithText("渡口来信").performClick()
        compose.onNodeWithText("清晨，船还没有来。",substring=true).assertExists()
        capture("10-read")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithContentDescription("日池").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("收藏").performClick().assertIsSelected()
        compose.onNodeWithText("渡口来信").assertExists()
    }
}
