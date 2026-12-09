package org.fossify.keyboard.inputmethods.chinese

import android.content.res.AssetManager
import org.fossify.keyboard.helpers.LANGUAGE_CHINESE_CN_CANGJIE
import org.fossify.keyboard.helpers.LANGUAGE_CHINESE_CN_PINYIN
import org.fossify.keyboard.helpers.LANGUAGE_CHINESE_CN_STROKE
import org.fossify.keyboard.helpers.LANGUAGE_CHINESE_HK_CANGJIE
import org.fossify.keyboard.helpers.LANGUAGE_CHINESE_HK_JYUTPING
import org.fossify.keyboard.helpers.LANGUAGE_CHINESE_HK_STROKE
import org.fossify.keyboard.helpers.LANGUAGE_CHINESE_TW_BOPOMOFO
import org.fossify.keyboard.helpers.LANGUAGE_CHINESE_TW_CANGJIE
import org.fossify.keyboard.helpers.LANGUAGE_CHINESE_TW_PINYIN
import org.fossify.keyboard.helpers.LANGUAGE_CHINESE_TW_STROKE
import org.fossify.keyboard.inputmethods.chinese.bopomofo.BopomofoEngine
import org.fossify.keyboard.inputmethods.chinese.bopomofo.SyllableModel
import org.fossify.keyboard.inputmethods.chinese.core.ChineseInputSpec
import org.fossify.keyboard.inputmethods.chinese.core.Lexicon
import org.fossify.keyboard.inputmethods.chinese.phonetic.PhoneticEngine
import org.fossify.keyboard.inputmethods.chinese.phonetic.PhoneticLanguageModel
import org.fossify.keyboard.inputmethods.chinese.phonetic.PhoneticSyllables
import org.fossify.keyboard.inputmethods.chinese.table.TableEngine

/** The Chinese input methods, by keyboard language. Data lives in assets/language/chinese/<region>/<method>/. */
object ChineseInputMethods {
    private const val ROOT = "language/chinese"
    private const val SIMPLIFIED = "zh-Hans"
    private const val HONG_KONG = "zh-Hant-HK"
    private const val TAIWAN = "zh-Hant-TW"

    const val BOPOMOFO_LEXICON_PATH = "$ROOT/$TAIWAN/bopomofo/lexicon.txt"
    const val BOPOMOFO_SYLLABLES_PATH = "$ROOT/$TAIWAN/bopomofo/syllables.txt"
    const val TAIWAN_ASSOCIATED_PATH = "$ROOT/$TAIWAN/associated.txt"

    private val bopomofo = ChineseInputSpec("Bopomofo", TAIWAN_ASSOCIATED_PATH, "bopomofo") { assets, selections ->
        val lexicon = Lexicon.fromStream(assets.open(BOPOMOFO_LEXICON_PATH))
        val syllables = runCatching { SyllableModel.fromStream(assets.open(BOPOMOFO_SYLLABLES_PATH)) }.getOrNull()
        BopomofoEngine(lexicon, syllables, selections)
    }

    private val specs: Map<Int, ChineseInputSpec> = mapOf(
        LANGUAGE_CHINESE_TW_BOPOMOFO to bopomofo,
        LANGUAGE_CHINESE_CN_PINYIN to phonetic("Pinyin (Simplified)", SIMPLIFIED, "pinyin"),
        LANGUAGE_CHINESE_TW_PINYIN to phonetic("Pinyin (Taiwan)", TAIWAN, "pinyin"),
        LANGUAGE_CHINESE_HK_JYUTPING to phonetic("Jyutping", HONG_KONG, "jyutping"),
        LANGUAGE_CHINESE_CN_CANGJIE to cangjie(SIMPLIFIED),
        LANGUAGE_CHINESE_HK_CANGJIE to cangjie(HONG_KONG),
        LANGUAGE_CHINESE_TW_CANGJIE to cangjie(TAIWAN),
        LANGUAGE_CHINESE_CN_STROKE to stroke(SIMPLIFIED),
        LANGUAGE_CHINESE_HK_STROKE to stroke(HONG_KONG),
        LANGUAGE_CHINESE_TW_STROKE to stroke(TAIWAN),
    )

    val languages: Set<Int>
        get() = specs.keys

    /** The keyboard language of each input method that learns, by its user data id. */
    val learningLanguages: Map<String, Int>
        get() = specs.entries.mapNotNull { (language, spec) -> spec.userDataId?.let { it to language } }.toMap()

    fun forLanguage(language: Int): ChineseInputSpec? = specs[language]

    private fun associated(region: String) = "$ROOT/$region/associated.txt"

    private fun lexicon(assets: AssetManager, region: String, method: String) =
        Lexicon.fromStream(assets.open("$ROOT/$region/$method/lexicon.txt"))

    private fun phonetic(name: String, region: String, method: String) =
        ChineseInputSpec(name, associated(region), "$region-$method") { assets, selections ->
            val syllables = PhoneticSyllables.fromStream(assets.open("$ROOT/$region/$method/syllables.txt"))
            PhoneticEngine(PhoneticLanguageModel(lexicon(assets, region, method), syllables), syllables, selections)
        }

    private fun cangjie(region: String) = ChineseInputSpec("Cangjie ($region)", associated(region)) { assets, _ ->
        TableEngine(lexicon(assets, region, "cangjie"), TableEngine.CANGJIE_KEYS, TableEngine.CANGJIE_MAX_CODE_LENGTH)
    }

    private fun stroke(region: String) = ChineseInputSpec("Stroke ($region)", associated(region)) { assets, _ ->
        TableEngine(
            lexicon(assets, region, "stroke"),
            TableEngine.STROKE_KEYS,
            TableEngine.STROKE_MAX_CODE_LENGTH,
            TableEngine.STROKE_WILDCARD,
        )
    }
}
