package com.shuangxingguidao.game.data

import com.shuangxingguidao.game.core.i18n

import com.shuangxingguidao.game.core.LevelDef
import com.shuangxingguidao.game.core.ScenarioDef
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.Inflater

class ShareCodeException(message: String) : Exception(message)

/** Compact clipboard feature codes: type/version prefix + deflated JSON + CRC32. */
object ShareCodec {
    private const val LEVEL_PREFIX = "SX1."
    private const val SCENE_PREFIX = "SC1."
    private const val MAX_PAYLOAD = 400_000
    private const val B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    fun encodeLevel(level: LevelDef): String = encode(LEVEL_PREFIX, level.toJson().toString())
    fun encodeScenario(scenario: ScenarioDef): String = encode(SCENE_PREFIX, scenario.toJson().toString())

    fun decodeLevel(code: String): LevelDef {
        val json = decode(LEVEL_PREFIX, code)
        return try { LevelDef.fromJson(JSONObject(json)) } catch (e: Exception) {
            throw ShareCodeException(i18n("关卡特征码内容无效"))
        }
    }

    fun decodeScenario(code: String): ScenarioDef {
        val json = decode(SCENE_PREFIX, code)
        return try { ScenarioDef.fromJson(JSONObject(json)) } catch (e: Exception) {
            throw ShareCodeException(i18n("场景特征码内容无效"))
        }
    }

    private fun encode(prefix: String, json: String): String {
        val raw = json.toByteArray(Charsets.UTF_8)
        val compressed = deflate(raw)
        val crc = CRC32().apply { update(raw) }.value
        val crcText = crc.toString(16).padStart(8, '0')
        return prefix + base64UrlEncode(compressed) + "." + crcText
    }

    private fun decode(prefix: String, codeRaw: String): String {
        val code = codeRaw.filterNot { it.isWhitespace() }
        if (!code.startsWith(prefix)) throw ShareCodeException(i18n("特征码类型不匹配"))
        val body = code.removePrefix(prefix)
        val dot = body.lastIndexOf('.')
        if (dot <= 0 || dot == body.length - 1) throw ShareCodeException(i18n("特征码格式不正确"))
        val b64 = body.substring(0, dot)
        val crcHex = body.substring(dot + 1)
        val expectedCrc = crcHex.toLongOrNull(16) ?: throw ShareCodeException(i18n("校验码格式不正确"))
        val compressed = try { base64UrlDecode(b64) } catch (e: Exception) { throw ShareCodeException(i18n("特征码 base64 无效")) }
        if (compressed.size > MAX_PAYLOAD) throw ShareCodeException(i18n("特征码过长"))
        val raw = try { inflate(compressed, MAX_PAYLOAD) } catch (e: Exception) { throw ShareCodeException(i18n("特征码解压失败")) }
        val actualCrc = CRC32().apply { update(raw) }.value
        if (actualCrc != expectedCrc) throw ShareCodeException(i18n("特征码校验失败"))
        return raw.toString(Charsets.UTF_8)
    }

    private fun deflate(raw: ByteArray): ByteArray {
        val def = Deflater(Deflater.BEST_COMPRESSION)
        def.setInput(raw)
        def.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!def.finished()) {
            val n = def.deflate(buf)
            if (n > 0) out.write(buf, 0, n)
        }
        def.end()
        return out.toByteArray()
    }

    private fun inflate(comp: ByteArray, max: Int): ByteArray {
        val inf = Inflater()
        inf.setInput(comp)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!inf.finished()) {
            val n = inf.inflate(buf)
            if (n == 0) {
                if (inf.needsInput() || inf.needsDictionary()) break
                continue
            }
            out.write(buf, 0, n)
            if (out.size() > max) throw ShareCodeException(i18n("特征码解压后过大"))
        }
        inf.end()
        if (out.size() == 0) throw ShareCodeException(i18n("特征码内容为空"))
        return out.toByteArray()
    }

    private fun base64UrlEncode(bytes: ByteArray): String {
        val sb = StringBuilder((bytes.size * 4 + 2) / 3)
        var i = 0
        while (i + 2 < bytes.size) {
            val n = ((bytes[i].toInt() and 0xff) shl 16) or
                ((bytes[i + 1].toInt() and 0xff) shl 8) or (bytes[i + 2].toInt() and 0xff)
            sb.append(B64[(n ushr 18) and 63]).append(B64[(n ushr 12) and 63])
                .append(B64[(n ushr 6) and 63]).append(B64[n and 63])
            i += 3
        }
        val rem = bytes.size - i
        if (rem == 1) {
            val n = (bytes[i].toInt() and 0xff) shl 16
            sb.append(B64[(n ushr 18) and 63]).append(B64[(n ushr 12) and 63])
        } else if (rem == 2) {
            val n = ((bytes[i].toInt() and 0xff) shl 16) or
                ((bytes[i + 1].toInt() and 0xff) shl 8)
            sb.append(B64[(n ushr 18) and 63]).append(B64[(n ushr 12) and 63]).append(B64[(n ushr 6) and 63])
        }
        return sb.toString()
    }

    private fun base64UrlDecode(text: String): ByteArray {
        val values = IntArray(128) { -1 }
        for (i in B64.indices) values[B64[i].code] = i
        val sb = StringBuilder(text.length)
        for (ch in text) {
            if (ch == '=') continue
            if (ch.code >= 128 || values[ch.code] < 0) throw IllegalArgumentException("bad base64")
            sb.append(ch)
        }
        val s = sb.toString()
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val c0 = values[s[i].code]
            val c1 = if (i + 1 < s.length) values[s[i + 1].code] else 0
            val c2 = if (i + 2 < s.length) values[s[i + 2].code] else 0
            val c3 = if (i + 3 < s.length) values[s[i + 3].code] else 0
            val n = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
            out.write((n ushr 16) and 0xff)
            if (i + 2 < s.length) out.write((n ushr 8) and 0xff)
            if (i + 3 < s.length) out.write(n and 0xff)
            i += 4
        }
        return out.toByteArray()
    }
}
