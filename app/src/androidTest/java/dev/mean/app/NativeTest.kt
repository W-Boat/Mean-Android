package dev.mean.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test

class NativeTest {
    @get:Rule val compose = createComposeRule()
    @Test fun eachKitOpensAndReturns(){
        compose.setContent{MeanTheme(Prefs(theme=2,reduce=true)){NativeLab{}}}
        listOf("导航与日尺","浮层与反馈","阅读与纸片","书写与输入","数字与品牌","Agent 执行","交互卡片").forEach { group ->
            compose.onNodeWithText(group).performScrollTo().performClick()
            compose.onNodeWithText(group).assertIsDisplayed()
            compose.onAllNodesWithContentDescription("返回").onFirst().performClick()
            compose.onNodeWithText("控件实验室").assertIsDisplayed()
        }
    }
    @Test fun laboratoryKeepsControlsInteractive(){
        compose.setContent{MeanTheme(Prefs(reduce=true)){NativeLab{}}}
        compose.onNodeWithText("基础与触感").performClick()
        compose.onNodeWithText("加入收藏").performClick()
        compose.onNodeWithText("已收藏").assertIsDisplayed()
        compose.onNodeWithText("本周").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("控件实验室").assertIsDisplayed()
    }
}
