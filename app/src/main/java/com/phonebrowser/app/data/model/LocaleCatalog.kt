package com.phonebrowser.app.data.model

import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

data class CountryItem(
    val code: String,
    val zhName: String,
    val nativeName: String,
    val enName: String,
    val region: String,
    val popular: Boolean = false,
    val aliases: List<String> = emptyList()
)

data class TimezoneItem(
    val id: String,
    val cityZh: String,
    val countryZh: String,
    val countryCode: String,
    val nativeOrEn: String,
    val region: String,
    val popular: Boolean = false,
    val aliases: List<String> = emptyList()
)

data class LanguageItem(
    val code: String,
    val baseCode: String,
    val zhName: String,
    val nativeName: String,
    val enName: String,
    val countryCode: String,
    val popular: Boolean = false,
    val aliases: List<String> = emptyList()
)

/**
 * Pure-Kotlin structured multilingual catalog for countries, IANA timezones, and BCP-47 languages.
 * Supports real-time search across Chinese, native script, English, ISO/BCP-47 codes, and UTC offsets.
 */
object LocaleCatalog {

    val regions: List<String> = listOf("美洲", "欧洲", "亚太", "中东")

    val countries: List<CountryItem> = listOf(
        CountryItem("us", "美国", "United States", "United States", "美洲", popular = true, aliases = listOf("美区", "USA", "America")),
        CountryItem("tr", "土耳其", "Türkiye", "Turkey", "中东", popular = true, aliases = listOf("土区", "Turkiye")),
        CountryItem("gb", "英国", "United Kingdom", "United Kingdom", "欧洲", popular = true, aliases = listOf("英区", "UK", "Britain")),
        CountryItem("jp", "日本", "日本", "Japan", "亚太", popular = true, aliases = listOf("日区", "にほん")),
        CountryItem("sg", "新加坡", "Singapore", "Singapore", "亚太", popular = true, aliases = listOf("狮城", "新国")),
        CountryItem("de", "德国", "Deutschland", "Germany", "欧洲", popular = true, aliases = listOf("德区")),
        CountryItem("fr", "法国", "France", "France", "欧洲", popular = true, aliases = listOf("法区")),
        CountryItem("hk", "香港", "中國香港", "Hong Kong", "亚太", popular = true, aliases = listOf("港区", "中国香港")),
        CountryItem("tw", "台湾", "中國台灣", "Taiwan", "亚太", popular = true, aliases = listOf("台区", "中国台湾")),
        CountryItem("kr", "韩国", "대한민국", "South Korea", "亚太", popular = true, aliases = listOf("韩区", "南韩", "Korea")),
        CountryItem("ca", "加拿大", "Canada", "Canada", "美洲", popular = true, aliases = listOf("加区")),
        CountryItem("au", "澳大利亚", "Australia", "Australia", "亚太", popular = true, aliases = listOf("澳洲", "澳区")),
        CountryItem("br", "巴西", "Brasil", "Brazil", "美洲", popular = true),
        CountryItem("id", "印度尼西亚", "Indonesia", "Indonesia", "亚太", popular = true, aliases = listOf("印尼")),
        CountryItem("th", "泰国", "ประเทศไทย", "Thailand", "亚太", popular = true, aliases = listOf("泰区")),
        CountryItem("vn", "越南", "Việt Nam", "Vietnam", "亚太", popular = true, aliases = listOf("Viet Nam")),
        CountryItem("my", "马来西亚", "Malaysia", "Malaysia", "亚太", popular = true, aliases = listOf("大马", "马区")),
        CountryItem("cn", "中国大陆", "中国大陆", "China", "亚太", popular = false, aliases = listOf("中国", "CN")),
        CountryItem("mx", "墨西哥", "México", "Mexico", "美洲", aliases = listOf("Mexico")),
        CountryItem("ar", "阿根廷", "Argentina", "Argentina", "美洲"),
        CountryItem("cl", "智利", "Chile", "Chile", "美洲"),
        CountryItem("co", "哥伦比亚", "Colombia", "Colombia", "美洲"),
        CountryItem("pe", "秘鲁", "Perú", "Peru", "美洲", aliases = listOf("Peru")),
        CountryItem("nl", "荷兰", "Nederland", "Netherlands", "欧洲"),
        CountryItem("es", "西班牙", "España", "Spain", "欧洲", aliases = listOf("Espana")),
        CountryItem("it", "意大利", "Italia", "Italy", "欧洲"),
        CountryItem("pt", "葡萄牙", "Portugal", "Portugal", "欧洲"),
        CountryItem("ch", "瑞士", "Schweiz · Suisse", "Switzerland", "欧洲"),
        CountryItem("at", "奥地利", "Österreich", "Austria", "欧洲", aliases = listOf("Osterreich")),
        CountryItem("be", "比利时", "België · Belgique", "Belgium", "欧洲", aliases = listOf("Belgie")),
        CountryItem("ie", "爱尔兰", "Ireland · Éire", "Ireland", "欧洲", aliases = listOf("Eire")),
        CountryItem("pl", "波兰", "Polska", "Poland", "欧洲"),
        CountryItem("se", "瑞典", "Sverige", "Sweden", "欧洲"),
        CountryItem("no", "挪威", "Norge", "Norway", "欧洲"),
        CountryItem("dk", "丹麦", "Danmark", "Denmark", "欧洲"),
        CountryItem("fi", "芬兰", "Suomi", "Finland", "欧洲"),
        CountryItem("cz", "捷克", "Česko", "Czechia", "欧洲", aliases = listOf("Czech Republic", "Cesko")),
        CountryItem("gr", "希腊", "Ελλάδα", "Greece", "欧洲"),
        CountryItem("ro", "罗马尼亚", "România", "Romania", "欧洲", aliases = listOf("Romania")),
        CountryItem("hu", "匈牙利", "Magyarország", "Hungary", "欧洲", aliases = listOf("Magyarorszag")),
        CountryItem("ru", "俄罗斯", "Россия", "Russia", "欧洲", aliases = listOf("俄区")),
        CountryItem("ua", "乌克兰", "Україна", "Ukraine", "欧洲"),
        CountryItem("in", "印度", "भारत · India", "India", "亚太"),
        CountryItem("ph", "菲律宾", "Pilipinas", "Philippines", "亚太"),
        CountryItem("nz", "新西兰", "New Zealand", "New Zealand", "亚太"),
        CountryItem("ae", "阿联酋", "الإمارات", "UAE", "中东", popular = true, aliases = listOf("迪拜", "Dubai", "United Arab Emirates")),
        CountryItem("sa", "沙特阿拉伯", "السعودية", "Saudi Arabia", "中东", aliases = listOf("沙特")),
        CountryItem("il", "以色列", "ישראל", "Israel", "中东"),
        CountryItem("eg", "埃及", "مصر", "Egypt", "中东"),
        CountryItem("za", "南非", "South Africa", "South Africa", "中东")
    )

    val timezones: List<TimezoneItem> = listOf(
        // Popular & Americas
        TimezoneItem("America/New_York", "纽约", "美国", "us", "New York · United States", "美洲", popular = true, aliases = listOf("美东", "NYC", "EST", "EDT")),
        TimezoneItem("America/Los_Angeles", "洛杉矶", "美国", "us", "Los Angeles · United States", "美洲", popular = true, aliases = listOf("美西", "LA", "PST", "PDT")),
        TimezoneItem("America/Chicago", "芝加哥", "美国", "us", "Chicago · United States", "美洲", popular = true, aliases = listOf("美中", "CST", "CDT")),
        TimezoneItem("America/Denver", "丹佛", "美国", "us", "Denver · United States", "美洲", aliases = listOf("MST", "MDT")),
        TimezoneItem("America/Phoenix", "凤凰城", "美国", "us", "Phoenix · United States", "美洲"),
        TimezoneItem("America/Toronto", "多伦多", "加拿大", "ca", "Toronto · Canada", "美洲", popular = true),
        TimezoneItem("America/Vancouver", "温哥华", "加拿大", "ca", "Vancouver · Canada", "美洲"),
        TimezoneItem("America/Mexico_City", "墨西哥城", "墨西哥", "mx", "Ciudad de México", "美洲", aliases = listOf("Mexico City")),
        TimezoneItem("America/Sao_Paulo", "圣保罗", "巴西", "br", "São Paulo · Brasil", "美洲", popular = true, aliases = listOf("Sao Paulo")),
        TimezoneItem("America/Argentina/Buenos_Aires", "布宜诺斯艾利斯", "阿根廷", "ar", "Buenos Aires · Argentina", "美洲"),
        TimezoneItem("America/Santiago", "圣地亚哥", "智利", "cl", "Santiago · Chile", "美洲"),
        TimezoneItem("America/Bogota", "波哥大", "哥伦比亚", "co", "Bogotá · Colombia", "美洲"),
        TimezoneItem("America/Lima", "利马", "秘鲁", "pe", "Lima · Perú", "美洲"),
        // Europe
        TimezoneItem("Europe/London", "伦敦", "英国", "gb", "London · United Kingdom", "欧洲", popular = true, aliases = listOf("UK", "GMT", "BST")),
        TimezoneItem("Europe/Dublin", "都柏林", "爱尔兰", "ie", "Dublin · Ireland", "欧洲"),
        TimezoneItem("Europe/Paris", "巴黎", "法国", "fr", "Paris · France", "欧洲", popular = true),
        TimezoneItem("Europe/Berlin", "柏林", "德国", "de", "Berlin · Deutschland", "欧洲", popular = true),
        TimezoneItem("Europe/Amsterdam", "阿姆斯特丹", "荷兰", "nl", "Amsterdam · Nederland", "欧洲"),
        TimezoneItem("Europe/Madrid", "马德里", "西班牙", "es", "Madrid · España", "欧洲"),
        TimezoneItem("Europe/Rome", "罗马", "意大利", "it", "Roma · Italia", "欧洲"),
        TimezoneItem("Europe/Zurich", "苏黎世", "瑞士", "ch", "Zürich · Schweiz", "欧洲"),
        TimezoneItem("Europe/Vienna", "维也纳", "奥地利", "at", "Wien · Österreich", "欧洲"),
        TimezoneItem("Europe/Brussels", "布鲁塞尔", "比利时", "be", "Bruxelles · België", "欧洲"),
        TimezoneItem("Europe/Lisbon", "里斯本", "葡萄牙", "pt", "Lisboa · Portugal", "欧洲"),
        TimezoneItem("Europe/Warsaw", "华沙", "波兰", "pl", "Warszawa · Polska", "欧洲"),
        TimezoneItem("Europe/Stockholm", "斯德哥尔摩", "瑞典", "se", "Stockholm · Sverige", "欧洲"),
        TimezoneItem("Europe/Prague", "布拉格", "捷克", "cz", "Praha · Česko", "欧洲"),
        TimezoneItem("Europe/Athens", "雅典", "希腊", "gr", "Αθήνα · Ελλάδα", "欧洲"),
        TimezoneItem("Europe/Bucharest", "布加勒斯特", "罗马尼亚", "ro", "București · România", "欧洲"),
        TimezoneItem("Europe/Moscow", "莫斯科", "俄罗斯", "ru", "Москва · Россия", "欧洲", aliases = listOf("Moscow", "Russia")),
        TimezoneItem("Europe/Kyiv", "基辅", "乌克兰", "ua", "Київ · Україна", "欧洲", aliases = listOf("Kiev")),
        // Asia Pacific
        TimezoneItem("Asia/Tokyo", "东京", "日本", "jp", "東京 · Japan", "亚太", popular = true, aliases = listOf("Tokyo", "JST")),
        TimezoneItem("Asia/Seoul", "首尔", "韩国", "kr", "서울 · 대한민국", "亚太", popular = true, aliases = listOf("Seoul", "KST")),
        TimezoneItem("Asia/Shanghai", "上海", "中国大陆", "cn", "上海 · 中国", "亚太", popular = true, aliases = listOf("北京", "Beijing")),
        TimezoneItem("Asia/Hong_Kong", "香港", "中国香港", "hk", "香港 · Hong Kong", "亚太", popular = true, aliases = listOf("HKT")),
        TimezoneItem("Asia/Taipei", "台北", "中国台湾", "tw", "台北 · 台灣", "亚太"),
        TimezoneItem("Asia/Singapore", "新加坡", "新加坡", "sg", "Singapore", "亚太", popular = true, aliases = listOf("SGT")),
        TimezoneItem("Asia/Bangkok", "曼谷", "泰国", "th", "กรุงเทพมหานคร · Thailand", "亚太", popular = true),
        TimezoneItem("Asia/Ho_Chi_Minh", "胡志明市", "越南", "vn", "TP. Hồ Chí Minh · Việt Nam", "亚太", aliases = listOf("西贡", "Saigon")),
        TimezoneItem("Asia/Jakarta", "雅加达", "印度尼西亚", "id", "Jakarta · Indonesia", "亚太", popular = true, aliases = listOf("印尼")),
        TimezoneItem("Asia/Kuala_Lumpur", "吉隆坡", "马来西亚", "my", "Kuala Lumpur · Malaysia", "亚太"),
        TimezoneItem("Asia/Manila", "马尼拉", "菲律宾", "ph", "Manila · Pilipinas", "亚太"),
        TimezoneItem("Asia/Kolkata", "加尔各答 / 新德里", "印度", "in", "Kolkata · India", "亚太", aliases = listOf("孟买", "德里", "IST")),
        TimezoneItem("Australia/Sydney", "悉尼", "澳大利亚", "au", "Sydney · Australia", "亚太", popular = true, aliases = listOf("澳洲")),
        TimezoneItem("Australia/Melbourne", "墨尔本", "澳大利亚", "au", "Melbourne · Australia", "亚太"),
        TimezoneItem("Pacific/Auckland", "奥克兰", "新西兰", "nz", "Auckland · New Zealand", "亚太"),
        // Middle East & Africa
        TimezoneItem("Europe/Istanbul", "伊斯坦布尔", "土耳其", "tr", "İstanbul · Türkiye", "中东", popular = true, aliases = listOf("土区", "Istanbul", "Turkey", "Turkiye")),
        TimezoneItem("Asia/Dubai", "迪拜", "阿联酋", "ae", "دبي · الإمارات", "中东", popular = true, aliases = listOf("阿布扎比", "UAE", "Dubai")),
        TimezoneItem("Asia/Riyadh", "利雅得", "沙特阿拉伯", "sa", "الرياض · السعودية", "中东", aliases = listOf("沙特")),
        TimezoneItem("Asia/Jerusalem", "耶路撒冷", "以色列", "il", "ירושלים · ישראל", "中东", aliases = listOf("特拉维夫")),
        TimezoneItem("Africa/Cairo", "开罗", "埃及", "eg", "القاهرة · مصر", "中东"),
        TimezoneItem("Africa/Johannesburg", "约翰内斯堡", "南非", "za", "Johannesburg · South Africa", "中东")
    )

    val languages: List<LanguageItem> = listOf(
        LanguageItem("en-US", "en", "英语（美国）", "English (US)", "English (United States)", "us", popular = true, aliases = listOf("美式英语", "英文", "美国")),
        LanguageItem("zh-CN", "zh", "简体中文", "简体中文（中国大陆）", "Chinese (Simplified)", "cn", popular = true, aliases = listOf("中文", "汉语", "中国", "普通话")),
        LanguageItem("zh-HK", "zh", "繁体中文（香港）", "繁體中文（香港）", "Chinese (Hong Kong)", "hk", popular = false, aliases = listOf("粤语", "香港", "中文", "繁体")),
        LanguageItem("zh-TW", "zh", "繁体中文（台湾）", "繁體中文（台灣）", "Chinese (Traditional)", "tw", popular = false, aliases = listOf("台湾", "中文", "繁体")),
        LanguageItem("ja-JP", "ja", "日语", "日本語", "Japanese", "jp", popular = true, aliases = listOf("日本", "日文", "にほんご", "Nihongo")),
        LanguageItem("ko-KR", "ko", "韩语", "한국어", "Korean", "kr", popular = true, aliases = listOf("韩国", "韩文", "Hangul")),
        LanguageItem("tr-TR", "tr", "土耳其语", "Türkçe", "Turkish", "tr", popular = true, aliases = listOf("土耳其", "Turkce", "Türkiye")),
        LanguageItem("en-GB", "en", "英语（英国）", "English (UK)", "English (United Kingdom)", "gb", popular = true, aliases = listOf("英式英语", "英国", "英文")),
        LanguageItem("en-AU", "en", "英语（澳大利亚）", "English (Australia)", "English (Australia)", "au", aliases = listOf("澳洲")),
        LanguageItem("en-CA", "en", "英语（加拿大）", "English (Canada)", "English (Canada)", "ca", aliases = listOf("加拿大")),
        LanguageItem("en-SG", "en", "英语（新加坡）", "English (Singapore)", "English (Singapore)", "sg", aliases = listOf("新加坡")),
        LanguageItem("de-DE", "de", "德语（德国）", "Deutsch (Deutschland)", "German", "de", popular = true, aliases = listOf("德国", "德文")),
        LanguageItem("de-AT", "de", "德语（奥地利）", "Deutsch (Österreich)", "German (Austria)", "at", aliases = listOf("奥地利")),
        LanguageItem("de-CH", "de", "德语（瑞士）", "Deutsch (Schweiz)", "German (Switzerland)", "ch", aliases = listOf("瑞士")),
        LanguageItem("fr-FR", "fr", "法语（法国）", "Français (France)", "French", "fr", popular = true, aliases = listOf("法国", "法文", "Francais")),
        LanguageItem("fr-CA", "fr", "法语（加拿大）", "Français (Canada)", "French (Canada)", "ca", aliases = listOf("魁北克", "加拿大")),
        LanguageItem("es-ES", "es", "西班牙语（西班牙）", "Español (España)", "Spanish (Spain)", "es", popular = true, aliases = listOf("西语", "西班牙", "Espanol")),
        LanguageItem("es-MX", "es", "西班牙语（墨西哥）", "Español (México)", "Spanish (Mexico)", "mx", aliases = listOf("拉美西语", "墨西哥")),
        LanguageItem("pt-BR", "pt", "葡萄牙语（巴西）", "Português (Brasil)", "Portuguese (Brazil)", "br", popular = true, aliases = listOf("葡语", "巴西", "Portugues")),
        LanguageItem("pt-PT", "pt", "葡萄牙语（葡萄牙）", "Português (Portugal)", "Portuguese (Portugal)", "pt", aliases = listOf("葡语", "葡萄牙")),
        LanguageItem("it-IT", "it", "意大利语", "Italiano", "Italian", "it", aliases = listOf("意大利")),
        LanguageItem("nl-NL", "nl", "荷兰语", "Nederlands", "Dutch", "nl", aliases = listOf("荷兰")),
        LanguageItem("ru-RU", "ru", "俄语", "Русский", "Russian", "ru", popular = true, aliases = listOf("俄罗斯", "俄文")),
        LanguageItem("uk-UA", "uk", "乌克兰语", "Українська", "Ukrainian", "ua", aliases = listOf("乌克兰")),
        LanguageItem("pl-PL", "pl", "波兰语", "Polski", "Polish", "pl", aliases = listOf("波兰")),
        LanguageItem("th-TH", "th", "泰语", "ไทย", "Thai", "th", popular = true, aliases = listOf("泰国", "泰文")),
        LanguageItem("vi-VN", "vi", "越南语", "Tiếng Việt", "Vietnamese", "vn", popular = true, aliases = listOf("越南", "越语")),
        LanguageItem("id-ID", "id", "印度尼西亚语", "Bahasa Indonesia", "Indonesian", "id", popular = true, aliases = listOf("印尼语", "印尼")),
        LanguageItem("ms-MY", "ms", "马来语", "Bahasa Melayu", "Malay", "my", aliases = listOf("马来西亚")),
        LanguageItem("fil-PH", "fil", "菲律宾语", "Filipino", "Filipino", "ph", aliases = listOf("菲律宾")),
        LanguageItem("hi-IN", "hi", "印地语", "हिन्दी", "Hindi", "in", aliases = listOf("印度")),
        LanguageItem("ar-SA", "ar", "阿拉伯语（沙特）", "العربية (السعودية)", "Arabic (Saudi Arabia)", "sa", popular = true, aliases = listOf("阿语", "沙特")),
        LanguageItem("ar-AE", "ar", "阿拉伯语（阿联酋）", "العربية (الإمارات)", "Arabic (UAE)", "ae", aliases = listOf("阿语", "迪拜", "阿联酋")),
        LanguageItem("he-IL", "he", "希伯来语", "עברית", "Hebrew", "il", aliases = listOf("以色列")),
        LanguageItem("el-GR", "el", "希腊语", "Ελληνικά", "Greek", "gr", aliases = listOf("希腊")),
        LanguageItem("sv-SE", "sv", "瑞典语", "Svenska", "Swedish", "se", aliases = listOf("瑞典")),
        LanguageItem("da-DK", "da", "丹麦语", "Dansk", "Danish", "dk", aliases = listOf("丹麦")),
        LanguageItem("nb-NO", "nb", "挪威语", "Norsk bokmål", "Norwegian", "no", aliases = listOf("挪威")),
        LanguageItem("fi-FI", "fi", "芬兰语", "Suomi", "Finnish", "fi", aliases = listOf("芬兰")),
        LanguageItem("cs-CZ", "cs", "捷克语", "Čeština", "Czech", "cz", aliases = listOf("捷克")),
        LanguageItem("ro-RO", "ro", "罗马尼亚语", "Română", "Romanian", "ro", aliases = listOf("罗马尼亚")),
        LanguageItem("hu-HU", "hu", "匈牙利语", "Magyar", "Hungarian", "hu", aliases = listOf("匈牙利"))
    )

    fun findCountry(code: String): CountryItem? {
        val clean = code.trim().lowercase(Locale.ROOT)
        return countries.find { it.code.equals(clean, ignoreCase = true) }
    }

    fun searchCountries(query: String, regionFilter: String = "热门"): List<CountryItem> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) {
            return when (regionFilter) {
                "热门", "全部" -> countries.filter { it.popular }
                else -> countries.filter { it.region == regionFilter }
            }
        }
        return countries.filter { c ->
            c.code.lowercase(Locale.ROOT).contains(q) ||
                c.zhName.lowercase(Locale.ROOT).contains(q) ||
                c.nativeName.lowercase(Locale.ROOT).contains(q) ||
                c.enName.lowercase(Locale.ROOT).contains(q) ||
                c.region.lowercase(Locale.ROOT).contains(q) ||
                c.aliases.any { it.lowercase(Locale.ROOT).contains(q) }
        }
    }

    fun utcOffsetMinutes(timezoneId: String, nowMs: Long = System.currentTimeMillis()): Int {
        val tz = TimeZone.getTimeZone(timezoneId)
        return tz.getOffset(nowMs) / 60_000
    }

    fun formatUtcOffset(timezoneId: String, nowMs: Long = System.currentTimeMillis()): String {
        val totalMinutes = utcOffsetMinutes(timezoneId, nowMs)
        val sign = if (totalMinutes >= 0) "+" else "-"
        val absMinutes = abs(totalMinutes)
        val hours = absMinutes / 60
        val mins = absMinutes % 60
        return if (mins == 0) "UTC$sign$hours" else "UTC$sign$hours:${mins.toString().padStart(2, '0')}"
    }

    fun findTimezone(id: String): TimezoneItem? =
        timezones.find { it.id.equals(id.trim(), ignoreCase = true) }

    fun timezoneDisplayLabel(id: String): String {
        val found = findTimezone(id)
        val utc = formatUtcOffset(id)
        return if (found != null) "${found.cityZh} · $utc" else "${id.substringAfterLast('/')} · $utc"
    }

    fun searchTimezones(query: String, regionFilter: String = "常用"): List<TimezoneItem> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) {
            return when (regionFilter) {
                "常用", "全部" -> timezones.filter { it.popular }
                else -> timezones.filter { it.region == regionFilter }
            }
        }
        return timezones.filter { tz ->
            val utc = formatUtcOffset(tz.id).lowercase(Locale.ROOT)
            val bareOffset = utc.removePrefix("utc")
            tz.id.lowercase(Locale.ROOT).contains(q) ||
                tz.cityZh.lowercase(Locale.ROOT).contains(q) ||
                tz.countryZh.lowercase(Locale.ROOT).contains(q) ||
                tz.nativeOrEn.lowercase(Locale.ROOT).contains(q) ||
                tz.countryCode.lowercase(Locale.ROOT) == q ||
                tz.region.lowercase(Locale.ROOT).contains(q) ||
                utc.contains(q) ||
                bareOffset == q ||
                tz.aliases.any { it.lowercase(Locale.ROOT).contains(q) }
        }
    }

    fun sameRegionOffsetRecommendations(matched: List<TimezoneItem>, limit: Int = 3): List<TimezoneItem> {
        val anchor = matched.firstOrNull() ?: return emptyList()
        val anchorMinutes = utcOffsetMinutes(anchor.id)
        val matchedIds = matched.mapTo(HashSet()) { it.id }
        return timezones
            .asSequence()
            .filter { it.id !in matchedIds }
            .map { it to abs(utcOffsetMinutes(it.id) - anchorMinutes) }
            .filter { (_, diff) -> diff <= 60 }
            .sortedBy { (_, diff) -> diff }
            .map { (item, _) -> item }
            .take(limit)
            .toList()
    }

    fun findLanguage(codeOrAlias: String): LanguageItem? {
        val clean = codeOrAlias.trim()
        if (clean.isEmpty()) return null
        return languages.find { it.code.equals(clean, ignoreCase = true) }
            ?: languages.find { it.baseCode.equals(clean, ignoreCase = true) }
            ?: languages.find {
                it.zhName.equals(clean, ignoreCase = true) ||
                    it.nativeName.equals(clean, ignoreCase = true) ||
                    it.aliases.any { alias -> alias.equals(clean, ignoreCase = true) }
            }
    }

    fun searchLanguages(query: String): List<LanguageItem> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return languages
        return languages.filter { lang ->
            lang.code.lowercase(Locale.ROOT).contains(q) ||
                lang.baseCode.lowercase(Locale.ROOT).contains(q) ||
                lang.zhName.lowercase(Locale.ROOT).contains(q) ||
                lang.nativeName.lowercase(Locale.ROOT).contains(q) ||
                lang.enName.lowercase(Locale.ROOT).contains(q) ||
                lang.countryCode.lowercase(Locale.ROOT) == q ||
                lang.aliases.any { it.lowercase(Locale.ROOT).contains(q) }
        }
    }

    /**
     * Extracts ordered primary language selections from a stored `FingerprintConfig.languages` list,
     * dropping redundant bare base codes (e.g. `"en"` right after `"en-US"`) so chips stay clean.
     */
    fun extractPrimaryLanguageCodes(rawLanguages: List<String>): List<String> {
        val cleaned = rawLanguages.map { it.trim() }.filter { it.isNotBlank() }
        if (cleaned.isEmpty()) return listOf("en-US")

        val regionalBases = cleaned
            .filter { it.contains('-') }
            .mapTo(HashSet()) { it.substringBefore('-').lowercase(Locale.ROOT) }

        val result = mutableListOf<String>()
        val seenLower = HashSet<String>()
        for (entry in cleaned) {
            val resolved = findLanguage(entry)?.code ?: entry
            val lower = resolved.lowercase(Locale.ROOT)
            val isRedundantBareBase = !entry.contains('-') && entry.lowercase(Locale.ROOT) in regionalBases
            if (!isRedundantBareBase && seenLower.add(lower)) {
                result.add(resolved)
            }
        }
        return result.ifEmpty { listOf("en-US") }
    }

    /**
     * Converts ordered selected primary BCP-47 codes into canonical `Accept-Language` list,
     * automatically appending each tag's base subtag if absent.
     */
    fun normalizeAcceptLanguages(primaryCodes: List<String>): List<String> {
        val out = mutableListOf<String>()
        val seen = HashSet<String>()
        for (raw in primaryCodes) {
            val clean = raw.trim()
            if (clean.isBlank()) continue
            val canonical = findLanguage(clean)?.code ?: clean
            if (seen.add(canonical.lowercase(Locale.ROOT))) {
                out.add(canonical)
            }
            val base = canonical.substringBefore('-')
            if (base.isNotBlank() && seen.add(base.lowercase(Locale.ROOT))) {
                out.add(base)
            }
        }
        return out.ifEmpty { listOf("en-US", "en") }
    }

    fun formatLanguageSummary(rawLanguages: List<String>): String {
        val primary = extractPrimaryLanguageCodes(rawLanguages)
        val labels = primary.map { code -> findLanguage(code)?.zhName ?: code }
        return if (labels.size <= 2) {
            labels.joinToString(", ")
        } else {
            "${labels.take(2).joinToString(", ")} +${labels.size - 2}"
        }
    }

    private val credentialRegionRegex = Regex(
        "(?:^|[-_.:/])(?:region|country|cc|geo)[-_:=]?([A-Za-z]{2})(?:$|[-_.:/0-9])",
        RegexOption.IGNORE_CASE
    )

    fun inferCountryCodeFromCredentials(username: String, password: String): String? {
        for (text in listOf(username, password)) {
            if (text.isBlank()) continue
            val match = credentialRegionRegex.find(text) ?: continue
            val raw = match.groupValues[1].lowercase(Locale.ROOT)
            val normalized = if (raw == "uk") "gb" else raw
            if (findCountry(normalized) != null) return normalized.uppercase(Locale.ROOT)
        }
        return null
    }

    fun formatDisplayLanguageLabel(code: String): String {
        val clean = code.trim().ifBlank { "en-US" }
        val found = findLanguage(clean)
        return if (found != null) "${found.zhName} · ${found.code}" else clean
    }
}
