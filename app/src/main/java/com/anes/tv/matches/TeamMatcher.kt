package com.anes.tv.matches

import java.text.Normalizer
import java.util.Locale

/** Resolves the exact fixture named by a sports channel/EPG title without guessing. */
object TeamMatcher {
    private val marks = Regex("\\p{M}+")
    private val separators = Regex("[^\\p{L}\\p{N}]+")
    private val clubWords = setOf("fc", "cf", "afc", "sc", "ac", "cd", "ud", "club")
    private val datePatterns = listOf(
        Regex("\\b(20\\d{2})[-/.](\\d{1,2})[-/.](\\d{1,2})\\b"),
        Regex("\\b(\\d{1,2})[-/.](\\d{1,2})[-/.](20\\d{2})\\b"),
    )

    private val aliases = listOf(
        listOf("real madrid", "ريال مدريد"), listOf("barcelona", "barcelone", "برشلونة"),
        listOf("atletico madrid", "أتلتيكو مدريد"), listOf("manchester united", "man united", "مانشستر يونايتد"),
        listOf("manchester city", "man city", "مانشستر سيتي"), listOf("liverpool", "ليفربول"),
        listOf("arsenal", "أرسنال"), listOf("chelsea", "تشيلسي"), listOf("tottenham hotspur", "tottenham", "توتنهام"),
        listOf("bayern munich", "bayern", "بايرن ميونخ"), listOf("paris saint germain", "paris sg", "psg", "باريس سان جيرمان"),
        listOf("juventus", "يوفنتوس"), listOf("inter milan", "internazionale", "إنتر ميلان"),
        listOf("ac milan", "milan ac", "ميلان"), listOf("algeria", "algerie", "الجزائر"),
        listOf("morocco", "maroc", "المغرب"), listOf("egypt", "egypte", "مصر"), listOf("tunisia", "tunisie", "تونس"),
        listOf("france", "فرنسا"), listOf("spain", "espagne", "إسبانيا"), listOf("england", "angleterre", "إنجلترا"),
        listOf("germany", "allemagne", "ألمانيا"), listOf("brazil", "bresil", "البرازيل"), listOf("argentina", "argentine", "الأرجنتين"),
    ).map { group -> group.map(::norm) }

    /** Big-five clubs: schedule name = other spellings, as Arabic guides write them. */
    private const val CLUBS = "arsenal=أرسنال|ارسنال;aston villa=أستون فيلا|استون فيلا;bournemouth=بورنموث;brentford=برينتفورد;brighton=برايتون;chelsea=تشيلسي;coventry city=coventry|كوفنتري;crystal palace=كريستال بالاس;everton=إيفرتون;fulham=فولهام;hull city=هال سيتي;ipswich town=ipswich|إيبسويتش;leeds united=leeds|ليدز;liverpool=ليفربول;manchester city=man city|مانشستر سيتي;manchester united=man united|man utd|مانشستر يونايتد;newcastle united=newcastle|نيوكاسل;nottingham forest=نوتنغهام|نوتينغهام;sunderland=سندرلاند;tottenham hotspur=tottenham|توتنهام;west ham united=west ham|وست هام;wolverhampton wanderers=wolves|وولفرهامبتون|ولفرهامبتون;real madrid=ريال مدريد;barcelona=برشلونة;atletico madrid=أتلتيكو مدريد;athletic club=athletic bilbao|أتلتيك بلباو;real sociedad=ريال سوسيداد;real betis=ريال بيتيس;villarreal=فياريال;valencia=فالنسيا;sevilla=إشبيلية|اشبيلية;celta vigo=سيلتا فيغو;osasuna=أوساسونا;getafe=خيتافي;rayo vallecano=رايو فاليكانو;espanyol=إسبانيول;mallorca=مايوركا;girona=جيرونا;alaves=ألافيس;internazionale=inter milan|إنتر ميلان;ac milan=ميلان;juventus=يوفنتوس;napoli=نابولي;as roma=roma|روما;lazio=لاتسيو;atalanta=أتالانتا;fiorentina=فيورنتينا;bologna=بولونيا;torino=تورينو;udinese=أودينيزي;genoa=جنوى;parma=بارما;como=كومو;cagliari=كالياري;lecce=ليتشي;bayern munich=bayern|بايرن ميونخ|بايرن ميونيخ;borussia dortmund=dortmund|دورتموند;bayer leverkusen=leverkusen|ليفركوزن;rb leipzig=leipzig|لايبزيغ;eintracht frankfurt=فرانكفورت;vfb stuttgart=stuttgart|شتوتغارت;borussia monchengladbach=مونشنغلادباخ;vfl wolfsburg=wolfsburg|فولفسبورغ;sc freiburg=freiburg|فرايبورغ;werder bremen=فيردر بريمن;mainz=ماينز;tsg hoffenheim=hoffenheim|هوفنهايم;fc augsburg=augsburg|أوغسبورغ;paris saint germain=psg|باريس سان جيرمان;marseille=مارسيليا|مرسيليا;lyon=ليون;as monaco=monaco|موناكو;lille=ليل;nice=نيس;lens=لانس;stade rennais=rennes|رين;strasbourg=ستراسبورغ;toulouse=تولوز;nantes=نانت"

    private val clubAliases by lazy {
        CLUBS.split(';').map { entry -> entry.split('=', '|').map(::norm) }
    }

    private fun norm(value: String): String {
        val plain = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(marks, "")
        return plain.split(separators).filter { it.isNotEmpty() && it !in clubWords }.joinToString(" ", " ", " ")
    }

    private fun named(text: String, team: String): Boolean {
        val name = norm(team)
        if (name.trim().length < 3) return false
        val known = (aliases + clubAliases).filter { name in it }.flatten()
        val spellings = known + name
        return spellings.any { text.contains(it) }
    }

    private fun dateIn(text: String): String? {
        for ((index, pattern) in datePatterns.withIndex()) {
            val m = pattern.find(text) ?: continue
            val (year, month, day) = if (index == 0) Triple(m.groupValues[1], m.groupValues[2], m.groupValues[3])
                else Triple(m.groupValues[3], m.groupValues[2], m.groupValues[1])
            val y = year.toIntOrNull() ?: continue
            val mo = month.toIntOrNull() ?: continue
            val d = day.toIntOrNull() ?: continue
            if (mo in 1..12 && d in 1..31) return "%04d-%02d-%02d".format(Locale.ROOT, y, mo, d)
        }
        return null
    }

    /**
     * Match identity is the fixture ID; date is used to disambiguate repeated meetings of the same
     * teams. If multiple historical fixtures remain and the title has no date, return null.
     */
    fun find(context: String, candidates: List<SimpleMatch>): SimpleMatch? {
        val text = norm(context)
        val namedMatches = candidates.distinctBy { it.id }
            .filter { named(text, it.homeTeam) && named(text, it.awayTeam) }
        if (namedMatches.isEmpty()) return null

        val explicitDate = dateIn(context)
        if (explicitDate != null) {
            return namedMatches.singleOrNull { it.date == explicitDate }
        }

        val now = System.currentTimeMillis()
        val live = namedMatches.filter { it.statusNow(now) == MatchStatus.LIVE }
        if (live.size == 1) return live.single()
        if (live.size > 1) return live.minByOrNull { kotlin.math.abs(it.startTimeMs - now) }

        val upcoming = namedMatches.filter { it.statusNow(now) == MatchStatus.UPCOMING }
        if (upcoming.size == 1) return upcoming.single()
        if (upcoming.size > 1) return upcoming.minByOrNull { it.startTimeMs }

        return namedMatches.singleOrNull()
    }
}
