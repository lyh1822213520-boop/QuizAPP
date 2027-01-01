package com.example.quizapp

import com.example.quizapp.data.BankParser
import com.example.quizapp.model.Subjects
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 题库资产（app/src/main/assets/questions.json）的数据质量守护测试：
 * - 参考解析必须覆盖全部题目（里程碑 4）
 * - 题号唯一、答案与选项合法、科目合法
 */
class BankAssetTest {

    private val json: String by lazy {
        val candidates = listOf(
            File("src/main/assets/questions.json"),
            File("app/src/main/assets/questions.json"),
        )
        candidates.firstOrNull { it.isFile }?.readText(Charsets.UTF_8)
            ?: error("找不到 questions.json，当前目录: ${File(".").absolutePath}")
    }

    @Test
    fun bankVersion_isAtLeast3_andAllQuestionsHaveExplanation() {
        assertTrue("题库 version 应不低于 3（含参考解析）", VERSION_REGEX.find(json)?.groupValues?.get(1)?.toInt() ?: 0 >= 3)

        val questions = BankParser.parse(json)
        assertEquals("题库题目总数", 677, questions.size)
        assertTrue("应有 4 门科目", questions.map { it.subject }.toSet().containsAll(Subjects.ALL))

        val missing = questions.filter { it.explanation.isBlank() }
        assertTrue("缺少参考解析的题: ${missing.map { "${it.year}-${it.number}" }}", missing.isEmpty())

        val tooShort = questions.filter { it.explanation.trim().length < 20 }
        assertTrue("参考解析过短（<20 字）: ${tooShort.map { "${it.year}-${it.number}" }}", tooShort.isEmpty())

        val withToken = questions.filter { it.explanation.contains("{{figure}}") || it.explanation.contains("```") }
        assertTrue("参考解析不应包含题干占位符/围栏: ${withToken.map { "${it.year}-${it.number}" }}", withToken.isEmpty())
    }

    @Test
    fun everyQuestion_hasValidIdOptionsAndAnswer() {
        val questions = BankParser.parse(json)
        val ids = questions.map { it.id }
        assertEquals("题目 id 不应重复", ids.size, ids.toSet().size)

        questions.forEach { q ->
            assertEquals("${q.year}-${q.number} 的 id 规则", q.year * 100L + q.number, q.id)
            val options = listOf(q.optionA, q.optionB, q.optionC, q.optionD)
            assertEquals("${q.year}-${q.number} 应有 4 个选项", 4, options.size)
            assertTrue("${q.year}-${q.number} 存在空选项", options.all { it.isNotBlank() })
            assertTrue("${q.year}-${q.number} 答案下标越界: ${q.answer}", q.answer in 0..3)
            assertTrue("${q.year}-${q.number} 题干为空", q.stem.isNotBlank())
            assertFalse("${q.year}-${q.number} 科目未知: ${q.subject}", q.subject.isBlank())
        }
    }

    @Test
    fun explanation_isPlainProseWithOptionalInlineCode() {
        val questions = BankParser.parse(json)
        // 解析文本不应包含 Markdown 标题、粗体等未渲染标记，也不应有未闭合的反引号
        val bad = questions.filter { q ->
            val e = q.explanation
            e.lineSequence().any { it.trimStart().startsWith("#") } ||
                e.contains("**") ||
                e.count { it == '`' } % 2 != 0
        }
        assertTrue("解析含未渲染的标记: ${bad.map { "${it.year}-${it.number}" }}", bad.isEmpty())
    }

    private companion object {
        val VERSION_REGEX = Regex("\"version\"\\s*:\\s*(\\d+)")
    }
}
