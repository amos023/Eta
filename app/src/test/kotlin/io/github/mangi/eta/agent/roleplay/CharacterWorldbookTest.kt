package io.github.mangi.eta.agent.roleplay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CharacterWorldbookTest {
    @Test
    fun keywordsSecondaryKeysAndRecursionProduceOrderedUniqueEntries() {
        val card = card(""""recursive_scanning":true,"scan_depth":2,"entries":[
          {"id":1,"keys":["小镇"],"content":"灯塔","enabled":true,"insertion_order":2},
          {"id":1,"keys":["灯塔"],"content":"小镇与海","enabled":true,"insertion_order":1,"position":"before_char"},
          {"keys":["小镇"],"secondary_keys":["夜晚"],"selective":true,"content":"夜景","enabled":true,"insertion_order":3},
          {"constant":true,"content":"禁用","enabled":false},
          {"keys":["不存在"],"content":"不出现","enabled":true}
        ]""")
        val result = CharacterWorldbook.resolve(card, listOf("我走进小镇", "夜晚"), 1000) { it.length }
        assertEquals("小镇与海", result.beforeCharacter)
        assertEquals("灯塔\n\n夜景", result.afterCharacter)
    }

    @Test
    fun disabledRecursionAndEmptySecondaryKeysDoNotActivateEntries() {
        val card = card(""""entries":[
          {"keys":["入口"],"content":"暗号","enabled":true},
          {"keys":["暗号"],"content":"隐藏","enabled":true},
          {"keys":["入口"],"secondary_keys":[],"selective":true,"content":"空条件","enabled":true}
        ]""")
        assertEquals("暗号", CharacterWorldbook.resolve(card, listOf("入口"), 100) { it.length }.afterCharacter)
    }

    @Test
    fun budgetKeepsCompleteConstantEntriesAndHonorsExplicitZero() {
        val body = """"token_budget":6,"entries":[
          {"constant":true,"content":"常驻","enabled":true,"insertion_order":9},
          {"keys":["x"],"content":"过长的完整条目","enabled":true,"priority":100},
          {"keys":["x"],"content":"短句","enabled":true,"insertion_order":1}
        ]"""
        val result = CharacterWorldbook.resolve(card(body), listOf("x"), 100) { it.length }
        assertEquals("短句\n\n常驻", result.afterCharacter)
        assertFalse(result.afterCharacter.contains("过长"))
        assertEquals("", CharacterWorldbook.resolve(card(body.replace("\"token_budget\":6", "\"token_budget\":0")), listOf("x"), 100) { it.length }.afterCharacter)
    }

    @Test
    fun ordinaryWordsRemainLiteralEvenWithRegexFlagAndAliasesAreRead() {
        val card = card(""""entries":[
          {"keys":["A.B"],"use_regex":true,"content":"字面词","enabled":true,"extensions":{"position":0,"case_sensitive":true}},
          {"keys":["/hello/i"],"content":"表达式","enabled":true},
          {"keys":["/[bad/"],"content":"无效","enabled":true}
        ]""")
        val result = CharacterWorldbook.resolve(card, listOf("A.B HELLO"), 100) { it.length }
        assertEquals("字面词", result.beforeCharacter)
        assertEquals("表达式", result.afterCharacter)
        assertEquals(listOf(2), CharacterWorldbook.unsupportedEntries(card).map { it.index })
        assertTrue(CharacterWorldbook.resolve(card, listOf("a.b"), 100) { it.length }.beforeCharacter.isEmpty())
    }

    @Test
    fun advancedWorldbookConditionsAreSupportedInsteadOfSkipped() {
        val card = card(
            """
            "entries":[
              {"constant":true,"content":"深度设定","enabled":true,"position":"at_depth","extensions":{"position":4,"depth":1}},
              {"constant":true,"content":"组内优先","enabled":true,"priority":10,"extensions":{"group":"g1"}},
              {"constant":true,"content":"组内较低","enabled":true,"priority":1,"extensions":{"group":"g1"}},
              {"constant":true,"content":"概率为零不出现","enabled":true,"extensions":{"probability":0}},
              {"constant":true,"content":"无效位置","enabled":true,"extensions":{"position":99}}
            ]
            """.trimIndent(),
        )
        val result = CharacterWorldbook.resolve(card, listOf("开场", "继续"), 10000) { it.length }
        assertTrue(result.afterCharacter.contains("组内优先"))
        assertFalse(result.afterCharacter.contains("组内较低"))
        assertFalse(result.afterCharacter.contains("概率为零不出现"))
        assertFalse(result.afterCharacter.contains("无效位置"))
        assertEquals(listOf("深度设定"), result.depthInjections.map { it.content })
        assertEquals(1, CharacterWorldbook.unsupportedEntries(card).size)
    }

    @Test
    fun stickyAndDelayWindowFollowHistoryTurns() {
        val delayed = CharacterWorldbook.resolve(
            card("""{"entries":[{"keys":["词"],"content":"延迟设定","delay":2,"enabled":true}]}"""),
            listOf("词", "词"),
            1000,
        ) { it.length }
        assertEquals("", delayed.afterCharacter)
        val active = CharacterWorldbook.resolve(
            card("""{"entries":[{"keys":["词"],"content":"延迟设定","delay":2,"enabled":true}]}"""),
            listOf("词", "无关", "第三句带词"),
            1000,
        ) { it.length }
        assertEquals("延迟设定", active.afterCharacter)
        val sticky = CharacterWorldbook.resolve(
            card("""{"entries":[{"keys":["触发"],"content":"粘性设定","sticky":3,"enabled":true}]}"""),
            listOf("触发一次", "后来没提", "依旧没提"),
            1000,
        ) { it.length }
        assertEquals("粘性设定", sticky.afterCharacter)
    }

    private fun card(book: String) = CharacterCardCodec.decodeJson(
        """{"spec":"chara_card_v2","data":{"name":"角色","character_book":{$book}}}""",
    )
}
