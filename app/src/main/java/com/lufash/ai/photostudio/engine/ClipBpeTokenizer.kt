package com.lufash.ai.photostudio.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/**
 * Pure-Kotlin CLIP byte-level BPE tokenizer reading Hugging Face tokenizer/vocab.json
 * and tokenizer/merges.txt from an installed local ONNX diffusion model directory.
 */
class ClipBpeTokenizer(
    private val encoder: Map<String, Int>,
    private val bpeRanks: Map<Pair<String, String>, Int>,
    val bosTokenId: Int = DEFAULT_BOS_ID,
    val eosTokenId: Int = DEFAULT_EOS_ID,
    val maxLength: Int = DEFAULT_MAX_LENGTH,
) {
    private val byteEncoder: Map<Int, Char> = buildBytesToUnicode()
    private val bpeCache = HashMap<String, String>()

    fun tokenize(text: String): IntArray {
        val tokens = IntArray(maxLength) { eosTokenId }
        tokens[0] = bosTokenId

        val cleaned = text.trim()
            .replace(Regex("\\s+"), " ")
            .lowercase()

        var pos = 1
        val matches = TOKEN_PATTERN.findAll(cleaned)
        for (match in matches) {
            if (pos >= maxLength - 1) break
            val rawWord = match.value
            val bytes = rawWord.toByteArray(Charsets.UTF_8)
            val mapped = buildString(bytes.size) {
                for (b in bytes) {
                    append(byteEncoder[b.toInt() and 0xFF] ?: ' ')
                }
            }
            val bpeTokens = bpe(mapped).split(' ')
            for (bt in bpeTokens) {
                if (bt.isEmpty()) continue
                if (pos >= maxLength - 1) break
                val id = encoder[bt]
                if (id != null) {
                    tokens[pos++] = id
                }
            }
        }
        tokens[minOf(pos, maxLength - 1)] = eosTokenId
        return tokens
    }

    private fun bpe(token: String): String {
        bpeCache[token]?.let { return it }
        if (token.isEmpty()) return ""

        var word = token.dropLast(1).map { it.toString() } + listOf("${token.last()}</w>")
        if (word.size <= 1) {
            val single = word.joinToString(" ")
            bpeCache[token] = single
            return single
        }

        while (true) {
            val pairs = getPairs(word)
            if (pairs.isEmpty()) break
            var bestPair: Pair<String, String>? = null
            var bestRank = Int.MAX_VALUE
            for (pair in pairs) {
                val rank = bpeRanks[pair] ?: Int.MAX_VALUE
                if (rank < bestRank) {
                    bestRank = rank
                    bestPair = pair
                }
            }
            if (bestPair == null || bestRank == Int.MAX_VALUE) break

            val (first, second) = bestPair
            val newWord = ArrayList<String>(word.size)
            var i = 0
            while (i < word.size) {
                if (i < word.size - 1 && word[i] == first && word[i + 1] == second) {
                    newWord.add(first + second)
                    i += 2
                } else {
                    newWord.add(word[i])
                    i += 1
                }
            }
            word = newWord
            if (word.size == 1) break
        }

        val result = word.joinToString(" ")
        bpeCache[token] = result
        return result
    }

    private fun getPairs(word: List<String>): Set<Pair<String, String>> {
        if (word.size < 2) return emptySet()
        val pairs = HashSet<Pair<String, String>>(word.size)
        for (i in 0 until word.size - 1) {
            pairs.add(word[i] to word[i + 1])
        }
        return pairs
    }

    companion object {
        const val DEFAULT_BOS_ID = 49406
        const val DEFAULT_EOS_ID = 49407
        const val DEFAULT_MAX_LENGTH = 77

        private val TOKEN_PATTERN = Regex(
            """'s|'t|'re|'ve|'m|'ll|'d|[\p{L}]+|[\p{N}]|[^\s\p{L}\p{N}]+""",
            RegexOption.IGNORE_CASE,
        )

        fun fromDirectory(tokenizerDir: File): ClipBpeTokenizer {
            val vocabFile = File(tokenizerDir, "vocab.json")
            val mergesFile = File(tokenizerDir, "merges.txt")
            require(vocabFile.exists() && vocabFile.length() > 0L) {
                "Missing tokenizer/vocab.json in model folder."
            }
            require(mergesFile.exists() && mergesFile.length() > 0L) {
                "Missing tokenizer/merges.txt in model folder."
            }

            val jsonObj = Json.parseToJsonElement(vocabFile.readText(Charsets.UTF_8)).jsonObject
            val encoder = HashMap<String, Int>(jsonObj.size)
            for ((token, value) in jsonObj) {
                encoder[token] = value.jsonPrimitive.int
            }

            val merges = HashMap<Pair<String, String>, Int>(50000)
            var rank = 0
            mergesFile.useLines(Charsets.UTF_8) { lines ->
                var firstLine = true
                for (raw in lines) {
                    if (firstLine) {
                        firstLine = false
                        if (raw.startsWith("#version")) continue
                    }
                    val line = raw.trim()
                    if (line.isEmpty()) continue
                    val sep = line.indexOf(' ')
                    if (sep <= 0 || sep >= line.lastIndex) continue
                    val a = line.substring(0, sep)
                    val b = line.substring(sep + 1)
                    merges[a to b] = rank++
                }
            }

            val bos = encoder["<|startoftext|>"] ?: DEFAULT_BOS_ID
            val eos = encoder["<|endoftext|>"] ?: DEFAULT_EOS_ID
            return ClipBpeTokenizer(
                encoder = encoder,
                bpeRanks = merges,
                bosTokenId = bos,
                eosTokenId = eos,
                maxLength = DEFAULT_MAX_LENGTH,
            )
        }

        private fun buildBytesToUnicode(): Map<Int, Char> {
            val bs = mutableListOf<Int>()
            for (c in '!'.code..'~'.code) bs.add(c)
            for (c in '¡'.code..'¬'.code) bs.add(c)
            for (c in '®'.code..'ÿ'.code) bs.add(c)
            val cs = bs.toMutableList()
            var n = 0
            for (b in 0..255) {
                if (b !in bs) {
                    bs.add(b)
                    cs.add(256 + n)
                    n++
                }
            }
            val map = HashMap<Int, Char>(256)
            for (i in bs.indices) {
                map[bs[i]] = cs[i].toChar()
            }
            return map
        }
    }
}
