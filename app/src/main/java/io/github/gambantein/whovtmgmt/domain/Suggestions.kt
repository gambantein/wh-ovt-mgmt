package io.github.gambantein.whovtmgmt.domain

import java.text.Normalizer

/**
 * メーカー名・アドレスの入力候補（設計書 5.5）。
 * - 1文字以上入力したら、登録済みの値のうち入力した文字を含むものを出す。
 * - 前方一致を先に並べ、最大5件。入力と同じ値は出さない。
 * - 全角・半角、大文字・小文字、ひらがな・カタカナの違いは区別しない。
 */
object Suggestions {
    const val LIMIT = 5

    fun filter(candidates: List<String>, input: String, limit: Int = LIMIT): List<String> {
        val key = normalize(input)
        if (key.isEmpty()) return emptyList()
        return candidates.asSequence()
            .map { it to normalize(it) }
            .filter { (_, n) -> n.contains(key) && n != key }
            .sortedBy { (_, n) -> if (n.startsWith(key)) 0 else 1 } // 安定ソートなので元の並びは保つ
            .map { it.first }
            .distinct()
            .take(limit)
            .toList()
    }

    fun normalize(value: String): String {
        val nfkc = Normalizer.normalize(value.trim(), Normalizer.Form.NFKC).lowercase()
        return buildString(nfkc.length) {
            for (c in nfkc) append(if (c in 'ぁ'..'ゖ') c + 0x60 else c) // ひらがな → カタカナ
        }
    }
}
