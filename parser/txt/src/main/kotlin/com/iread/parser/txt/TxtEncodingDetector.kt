package com.iread.parser.txt

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** 文本编码检测。 */
internal object TxtEncodingDetector {

    private const val SAMPLE_BYTES = 512 * 1024

    private const val HIGH_FREQ_THRESHOLD = 0.25

    private const val AMBIGUOUS_GAP = 0.15

    private const val MAX_UTF8_ERROR_RATIO = 0.005

    internal val HIGH_FREQ_CHARS: Set<Char> = (
        "的一是不了在人有我他这中大为上个国到以说时要就出会可也对生能而子那得于着下自之年过发后作里用道行" +
            "所然家种事成方多经么去法学如都同现当没动面起看定天分还进好小部其些主样理心她本前开但因只从想" +
            "实日军者意无力它与长把机十民第公此已工使情明性知全三又关点正业外将两高间由问很最重并物手应战" +
            "向头文体政美相见被利什二等产或新己制身果加西斯月话合回特代内信表化老给世位次度门任常先海通教" +
            "儿原东声提立及比员解水名真论处走义各入几口认条平系气题活尔更别打女变四神总何电数安少报才结反" +
            "受目太量再感建务做接必场件计管期市直德资命山金指克许统区保至队形社便空决治展马科司五基眼书非" +
            "则听白却界达光放强即像难且权思王象完设式色路记南品住告类求据程北边死张该交规万取拉格望觉术领" +
            "共确传师观清今切院让识候带导争运笑飞风步改收根干造言联持组每济车亲极林服快办议往元英士证近失" +
            "转夫令准布始怎呢存未远叫台单影具罗字爱击流备兵连调深商算质团集百需价花党华城石级整府离况亚请" +
            "技际约示复病息究线似官火断精满支视消越器容照须九增研写称企八功吗包片史委乎查轻易早曾除农找装" +
            "广显吧阿李标谈吃图念六引历首医局突专费号尽另周较注语仅考落青随选列武红响虽推势参希古众构房半" +
            "节土投某案黑维革划敌致陈律足态护七兴派孩验责营星够章音跟志底站严巴例防族供效续施留讲型料终答" +
            "紧黄绝奇察母京段依批群项故按河米围江织害斗双境客纪采举杀攻父苏密低朝友诉止细愿千值仍男钱破网"
        ).toSet()

    private val CANDIDATES: List<Pair<TxtEncoding, Charset>> = listOf(
        TxtEncoding.GB18030 to Charset.forName("GB18030"),
        TxtEncoding.UTF16_LE to Charsets.UTF_16LE,
        TxtEncoding.UTF16_BE to Charsets.UTF_16BE,
    )

    fun detect(input: TxtInput): TxtDetection {
        val head = input.openStream().use { readSample(it) }
        if (head.isEmpty()) {
            return TxtDetection(TxtEncoding.UTF8, 1.0, DetectMethod.BOM)
        }

        when {
            head.size >= 3 && head[0] == 0xEF.toByte() && head[1] == 0xBB.toByte() && head[2] == 0xBF.toByte() ->
                return TxtDetection(TxtEncoding.UTF8_BOM, 1.0, DetectMethod.BOM)
            head.size >= 2 && head[0] == 0xFF.toByte() && head[1] == 0xFE.toByte() ->
                return TxtDetection(TxtEncoding.UTF16_LE, 1.0, DetectMethod.BOM)
            head.size >= 2 && head[0] == 0xFE.toByte() && head[1] == 0xFF.toByte() ->
                return TxtDetection(TxtEncoding.UTF16_BE, 1.0, DetectMethod.BOM)
        }

        val probe = trimToLastNewline(head)

        if (strictDecode(probe, Charsets.UTF_8) != null) {
            return TxtDetection(TxtEncoding.UTF8, 1.0, DetectMethod.UTF8_STRICT)
        }

        val lenientUtf8 = lenientDecode(probe, Charsets.UTF_8)
        if (lenientUtf8 != null) {
            val replaced = lenientUtf8.count { it == '\uFFFD' }
            val ratio = replaced.toDouble() / lenientUtf8.length
            if (ratio < MAX_UTF8_ERROR_RATIO && highFrequencyRatio(lenientUtf8) >= HIGH_FREQ_THRESHOLD) {
                return TxtDetection(TxtEncoding.UTF8, 1.0 - ratio, DetectMethod.UTF8_STRICT)
            }
        }

        val scored = CANDIDATES.map { (enc, cs) ->
            val ratio = when (enc) {
                TxtEncoding.UTF16_LE, TxtEncoding.UTF16_BE ->
                    highFrequencyRatio(decodeUtf16(probe, littleEndian = enc == TxtEncoding.UTF16_LE))
                else -> strictDecode(probe, cs)?.let { highFrequencyRatio(it) } ?: -1.0
            }
            enc to ratio
        }
        val best = scored.maxByOrNull { it.second }
        if (best == null || best.second < 0) {
            return TxtDetection(TxtEncoding.UNKNOWN, 0.0, DetectMethod.FALLBACK, ambiguous = true)
        }

        val passed = scored.filter { it.second >= HIGH_FREQ_THRESHOLD }.sortedByDescending { it.second }
        val chosen = passed.firstOrNull() ?: best
        val gap = if (passed.size >= 2) passed[0].second - passed[1].second else 1.0
        return TxtDetection(
            encoding = chosen.first,
            confidence = chosen.second.coerceAtLeast(0.0),
            method = DetectMethod.STATISTICAL,
            ambiguous = chosen.second < HIGH_FREQ_THRESHOLD || gap < AMBIGUOUS_GAP,
        )
    }

    private fun strictDecode(bytes: ByteArray, charset: Charset): String? = try {
        charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (_: CharacterCodingException) {
        null
    }

    private fun lenientDecode(bytes: ByteArray, charset: Charset): String? = try {
        charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (_: CharacterCodingException) {
        null
    }

    private fun highFrequencyRatio(text: String): Double {
        if (text.isEmpty()) return 0.0
        var hit = 0
        for (ch in text) {
            if (ch in HIGH_FREQ_CHARS) hit++
        }
        return hit.toDouble() / text.length
    }

    private fun decodeUtf16(bytes: ByteArray, littleEndian: Boolean): String =
        Utf16RealignReader(ByteArrayInputStream(bytes), littleEndian).use { reader ->
            val out = StringBuilder(bytes.size / 2)
            val buffer = CharArray(16 * 1024)
            while (true) {
                val n = reader.read(buffer)
                if (n < 0) break
                out.append(buffer, 0, n)
            }
            out.toString()
        }

    private fun readSample(stream: InputStream): ByteArray {
        val out = ByteArrayOutputStream(SAMPLE_BYTES)
        val buffer = ByteArray(64 * 1024)
        var remaining = SAMPLE_BYTES
        while (remaining > 0) {
            val n = stream.read(buffer, 0, minOf(buffer.size, remaining))
            if (n <= 0) break
            out.write(buffer, 0, n)
            remaining -= n
        }
        return out.toByteArray()
    }

    private fun trimToLastNewline(bytes: ByteArray): ByteArray {
        for (i in bytes.size - 1 downTo 0) {
            if (bytes[i] == '\n'.code.toByte()) {
                return bytes.copyOfRange(0, i)
            }
        }
        return bytes
    }
}
