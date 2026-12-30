package io.github.mangi.eta.agent.roleplay

import io.github.mangi.eta.agent.model.AgentMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CharacterCompatLayer12Test {
    @Test
    fun variableMacrosReplayHistoryAndResolveGetvarWithoutMutatingCard() {
        val card = CharacterCardCodec.decodeJson(
            """{"spec":"chara_card_v2","data":{"name":"旅人","description":"初始设定{{setvar::好感度::10}}"}}""",
        )
        val persona = RoleplayRunContext("c1", card, "你", "", contextWindow = 32_000)
        val source = listOf(
            persona.personaMessage(),
            AgentMessage.userText("{{setvar::好感度::25}}初次见面"),
            AgentMessage.assistant(content = "好感是{{getvar::好感度}}，{{addvar::好感度::5}}继续相处"),
            AgentMessage.userText("现在好感={{getvar::好感度}}"),
        )
        val projected = persona.projectMessages(source)
        val texts = projected.mapNotNull { m ->
            when (m) {
                is AgentMessage.User -> m.plainText()
                is AgentMessage.Assistant -> m.textContent
                is AgentMessage.System -> m.content
                else -> null
            }
        }.joinToString("\n")

        assertFalse(texts.contains("setvar"))
        assertFalse(texts.contains("addvar"))
        assertFalse(texts.contains("{{getvar"))
        assertTrue(texts.contains("好感是25"))
        assertTrue(texts.contains("现在好感=30"))
        assertTrue(projected.filterIsInstance<AgentMessage.System>().any { it.content.contains("好感度") || it.content.contains("初始设定") })
        // 原始角色卡没有被改写
        assertTrue(card.description.contains("{{setvar::好感度::10}}"))
    }

    @Test
    fun promptRegexAppliesByPlacementAndSkipsDisplayOnlyRules() {
        val card = CharacterCardCodec.decodeJson(
            """{"spec":"chara_card_v2","data":{"name":"猫娘","description":"设定","extensions":{
              "regex_scripts":[
                {"scriptName":"AI猫改狗","findRegex":"/猫/g","replaceString":"狗","placement":[2],"promptOnly":true},
                {"scriptName":"用户猫改虎","findRegex":"猫","replaceString":"虎","placement":[1],"promptOnly":true},
                {"scriptName":"纯显示替换","findRegex":"喵","replaceString":"呜","markdownOnly":true,"promptOnly":false,"placement":[2]}
              ]
            }}}""",
        )
        val context = RoleplayRunContext("c1", card, "用户", "", contextWindow = 32_000)
        val projected = context.projectMessages(
            listOf(
                context.personaMessage(),
                AgentMessage.userText("用户说猫和喵"),
                AgentMessage.assistant(content = "角色说猫和喵"),
            ),
        )
        val userText = projected.filterIsInstance<AgentMessage.User>().last().plainText()
        val assistantText = projected.filterIsInstance<AgentMessage.Assistant>().last().textContent
        assertEquals("用户说虎和喵", userText)
        assertEquals("角色说狗和喵", assistantText)
    }

    @Test
    fun atDepthWorldbookEntriesInjectIntoDialogueDepth() {
        val card = CharacterCardCodec.decodeJson(
            """{"name":"旅人","character_book":{"entries":[
              {"constant":true,"content":"深处世界设定","enabled":true,"position":"at_depth","extensions":{"position":4,"depth":1,"role":1}}
            ]}}""",
        )
        val context = RoleplayRunContext("c1", card, "用户", "", contextWindow = 32_000)
        val source = listOf(
            context.personaMessage(),
            AgentMessage.userText("第一句"),
            AgentMessage.assistant(content = "第二句"),
            AgentMessage.userText("第三句"),
        )
        val projected = context.projectMessages(source)
        val indices = projected.indices.map { idx ->
            when (val m = projected[idx]) {
                is AgentMessage.User -> "U:" + m.plainText()
                is AgentMessage.Assistant -> "A:" + m.textContent
                is AgentMessage.System -> "S:" + m.content.take(10)
            }
        }
        val injectedIdx = projected.indices.first { idx ->
            val m = projected[idx]
            m is AgentMessage.User && m.plainText() == "深处世界设定"
        }
        val lastUserIdx = indices.lastIndex { it == "U:第三句" }
        assertEquals(lastUserIdx - 1, injectedIdx)
    }
}
