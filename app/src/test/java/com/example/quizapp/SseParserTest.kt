package com.example.quizapp

import com.example.quizapp.ai.AiStreamEvent
import com.example.quizapp.ai.SseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SseParserTest {

    @Test
    fun parseLine_extractsDeltaContent() {
        val line = """data: {"choices":[{"delta":{"content":"先看循环次数"}}]}"""
        assertEquals(AiStreamEvent.Delta("先看循环次数"), SseParser.parseLine(line))
    }

    @Test
    fun parseLine_acceptsDataWithoutSpaceAfterColon() {
        val line = """data:{"choices":[{"delta":{"content":"O(n)"}}]}"""
        assertEquals(AiStreamEvent.Delta("O(n)"), SseParser.parseLine(line))
    }

    @Test
    fun parseLine_parsesDoneMarker() {
        assertEquals(AiStreamEvent.Done, SseParser.parseLine("data: [DONE]"))
        assertEquals(AiStreamEvent.Done, SseParser.parseLine("  data:[DONE]  "))
    }

    @Test
    fun parseLine_parsesErrorObject() {
        val line = """data: {"error":{"message":"访问口令不正确"}}"""
        assertEquals(AiStreamEvent.Error("访问口令不正确"), SseParser.parseLine(line))
    }

    @Test
    fun parseLine_parsesErrorStringAndFallbackMessage() {
        assertEquals(AiStreamEvent.Error("上游超时"), SseParser.parseLine("""data: {"error":"上游超时"}"""))
        assertEquals(AiStreamEvent.Error("AI 服务返回了错误"), SseParser.parseLine("""data: {"error":{}}"""))
    }

    @Test
    fun parseLine_ignoresNonDataAndMalformedLines() {
        assertNull(SseParser.parseLine(""))
        assertNull(SseParser.parseLine(": keep-alive"))
        assertNull(SseParser.parseLine("event: message"))
        assertNull(SseParser.parseLine("data: "))
        assertNull(SseParser.parseLine("data: not json"))
        assertNull(SseParser.parseLine("data: [DONE"))
    }

    @Test
    fun parseLine_skipsChunksWithoutTextContent() {
        // 只带 role 的首块
        assertNull(SseParser.parseLine("""data: {"choices":[{"delta":{"role":"assistant"}}]}"""))
        // content 为 null 或空串
        assertNull(SseParser.parseLine("""data: {"choices":[{"delta":{"content":null}}]}"""))
        assertNull(SseParser.parseLine("""data: {"choices":[{"delta":{"content":""}}]}"""))
        // 只有 reasoning_content（思考过程），App 端不展示
        assertNull(SseParser.parseLine("""data: {"choices":[{"delta":{"reasoning_content":"想一想"}}]}"""))
        // 空 choices（部分模型的用量统计块）
        assertNull(SseParser.parseLine("""data: {"choices":[],"usage":{"total_tokens":10}}"""))
    }

    @Test
    fun parseLine_keepsWhitespaceAndNewlinesInsideContent() {
        val line = """data: {"choices":[{"delta":{"content":"第一行\n  缩进 **加粗**"}}]}"""
        assertEquals(AiStreamEvent.Delta("第一行\n  缩进 **加粗**"), SseParser.parseLine(line))
    }
}
