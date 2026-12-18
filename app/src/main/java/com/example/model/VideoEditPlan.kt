package com.example.model

enum class VisualFilterPreset(val labelAr: String, val badge: String) {
    NONE("أصلي", "RAW"),
    CINEMATIC_TEAL_ORANGE("سينمائي TEAL", "CINE"),
    CYBER_NEON("نيون سايبر", "NEON"),
    VINTAGE_FILM("كلاسيك فينتج", "FILM"),
    NOIR_DRAMATIC("أبيض وأسود درامي", "NOIR"),
    WARM_SUNSET("غروب دافئ", "WARM"),
    CRISP_VLOG("فلوج مشرق", "VLOG"),
}

enum class MotionEffectPreset(val labelAr: String) {
    NONE("ثابت"),
    KEN_BURNS_ZOOM("زوم سينمائي تدريجي"),
    BEAT_PULSE("نبض مع الإيقاع"),
    CINEMA_SHAKE("اهتزاز أكشن خفيف"),
    DRAMATIC_PUSH_IN("تقريب درامي سريع"),
}

enum class TransitionStyle(val labelAr: String) {
    CUT("قص حاد"),
    FLASH_WHITE("فلاش أبيض"),
    GLITCH_RGB("تأثير جليتش"),
    ZOOM_BLUR("انتقال زوم سريع"),
    FADE_BLACK("تلاشي سينمائي"),
}

enum class AudioEnhancePreset(val labelAr: String) {
    ORIGINAL("الصوت الأصلي"),
    STUDIO_VOICE_BOOST("عزل وتحسين الصوت"),
    CINEMATIC_BASS("تعزيز البيز السينمائي"),
    PODCAST_CRISP("نقاء بودكاست"),
    CHIPMUNK_FUN("صوت سريع مرح"),
    DEEP_EPIC("صوت عميق ملحمي"),
    MUTED("كتم الصوت الأصلي"),
}

enum class SoundEffectType(val labelAr: String, val tag: String) {
    WHOOSH("هواء انتقال (Whoosh)", "WHOOSH"),
    BASS_DROP("ضربة بيز (Bass Drop)", "DROP"),
    CAMERA_SHUTTER("لقطة كاميرا", "SNAP"),
    RISER("تصاعد تشويقي (Riser)", "RISER"),
    POP_NOTIFICATION("نقرة بوب (Pop)", "POP"),
    APPLAUSE("تصفيق وحماس", "CLAP"),
}

enum class CaptionStyle(val labelAr: String) {
    POP_YELLOW("بوب أصفر (CapCut)"),
    NEON_CYAN("نيون سماوي"),
    BOLD_BOX("شريط داكن احترافي"),
    MINIMAL_SUBTITLE("ترجمة سينمائية"),
}

enum class AspectRatioPreset(val labelAr: String, val ratioLabel: String, val ratioValue: Float?) {
    ORIGINAL("الأصلي", "AUTO", null),
    REELS_9_16("ريلز وتيك توك", "9:16", 9f / 16f),
    SQUARE_1_1("إنستجرام مربع", "1:1", 1f),
    CINEMA_16_9("يوتيوب سينما", "16:9", 16f / 9f),
}

data class SoundEffectCue(
    val id: String,
    val type: SoundEffectType,
    val timestampMs: Long,
    val intensity: Float = 0.85f,
    val reason: String = "",
)

data class CaptionCue(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val style: CaptionStyle = CaptionStyle.POP_YELLOW,
)

data class VideoMetadata(
    val uriString: String,
    val title: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val mimeType: String,
)

data class AiEditPlan(
    val projectTitle: String = "مشروع مونتاج جديد",
    val aiDirectorSummary: String = "جاهز لتحليل الفيديو وتنفيذ المونتاج والمؤثرات بالذكاء الاصطناعي.",
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val speedMultiplier: Float = 1.0f,
    val visualFilter: VisualFilterPreset = VisualFilterPreset.NONE,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val motionEffect: MotionEffectPreset = MotionEffectPreset.NONE,
    val transitionStyle: TransitionStyle = TransitionStyle.CUT,
    val audioPreset: AudioEnhancePreset = AudioEnhancePreset.ORIGINAL,
    val volumeBoost: Float = 1.0f,
    val musicMood: String = "بدون موسيقى خلفية",
    val soundEffects: List<SoundEffectCue> = emptyList(),
    val captions: List<CaptionCue> = emptyList(),
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.ORIGINAL,
    val beatMarkersMs: List<Long> = emptyList(),
)

data class QuickDirectorTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val prompt: String,
)

object StudioTemplates {
    val quickTemplates = listOf(
        QuickDirectorTemplate(
            id = "viral_reels",
            title = "مونتاج ريلز فيرال",
            subtitle = "تقطيع سريع + ترجمة Pop + مؤثرات Whoosh و Bass",
            badge = "REELS",
            prompt = "اعمل لي مونتاج ريلز سريع وحماسي زي كاب كات: قص البداية والنهاية المملة، سرّع الإيقاع لـ 1.2x، حط فلاتر ألوان مشرقة (Crisp Vlog)، ضيف نبض مع الإيقاع، وزّع مؤثرات صوتية Whoosh و Bass Drop، واكتب كابشن عربي جذاب متزامن مع اللقطات.",
        ),
        QuickDirectorTemplate(
            id = "cinematic_movie",
            title = "تلوين سينمائي احترافي",
            subtitle = "Teal & Orange + زوم بطيء + صوت عميق",
            badge = "CINE",
            prompt = "حوّل الفيديو لمشهد سينمائي احترافي: تلوين Teal & Orange، زوم بطيء تدريجي Ken Burns، سرعة درامية هادئة 0.85x، انتقال تلاشي سينمائي، تحسين الصوت لـ Cinematic Bass، ومؤثر Riser في الذروة.",
        ),
        QuickDirectorTemplate(
            id = "cyber_gaming",
            title = "ستايل جيمنج وأكشن",
            subtitle = "Cyber Neon + اهتزاز أكشن + Glitch",
            badge = "VFX",
            prompt = "منتج الفيديو بستايل جيمنج وأكشن احترافي: فلتر Cyber Neon، انتقال Glitch RGB، حركة اهتزاز أكشن خفيف، سرعة 1.35x، ومؤثرات صوتية قوية (Bass Drop و Snap) مع كابشن نيون سماوي.",
        ),
        QuickDirectorTemplate(
            id = "podcast_clean",
            title = "بودكاست وشرح احترافي",
            subtitle = "نقاء صوت + كابشن ترجمة واضح + إضاءة متوازنة",
            badge = "AUDIO",
            prompt = "ظبط الفيديو كحلقة بودكاست أو محتوى تعليمي: نقاء صوت Podcast Crisp، ألوان طبيعية نظيفة، ترجمة وكابشن عربي واضح ومقروء في كل ثانية، ومؤثر Pop خفيف عند النقاط المهمة.",
        ),
    )
}
