package com.example.quizapp.data

import com.example.quizapp.data.db.QuestionEntity
import org.json.JSONObject

/**
 * 解析 assets/questions.json（由 tools/extract_bank.py 生成）。
 * 用 Android 内置的 org.json，不额外引入序列化库。
 */
object BankParser {

    fun parse(json: String): List<QuestionEntity> {
        val root = JSONObject(json)
        val array = root.getJSONArray("questions")
        val result = ArrayList<QuestionEntity>(array.length())
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            val options = o.getJSONArray("options")
            require(options.length() == 4) { "第 $i 题选项数量不是 4" }
            val year = o.getInt("year")
            val number = o.getInt("number")
            result += QuestionEntity(
                id = year * 100L + number,
                year = year,
                number = number,
                subject = o.getString("subject"),
                stem = o.getString("stem"),
                optionA = options.getString(0),
                optionB = options.getString(1),
                optionC = options.getString(2),
                optionD = options.getString(3),
                answer = o.getInt("answer"),
                hasFigure = o.optBoolean("hasFigure", false),
                explanation = o.optString("explanation", ""),
            )
        }
        return result
    }
}
