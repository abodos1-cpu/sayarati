package com.example.sayarati.model

/**
 * Selectable main-screen UI layouts for Sayarati (both Haval H9 car screen & phone).
 */
enum class UiLayoutStyle(
    val id: String,
    val titleAr: String,
    val shortLabel: String,
    val badgeAr: String,
    val summaryAr: String,
    val bestForAr: String
) {
    CARPLAY_PRO(
        id = "carplay_pro",
        titleAr = "1. نمط Apple CarPlay الفاخر",
        shortLabel = "1. CarPlay",
        badgeAr = "أفضل لشاشة السيارة غير اللمسية",
        summaryAr = "شريط جانبي داكن ثابت بـ 5 أزرار كبيرة بإطار مضيء للقرص، كبسولة + / − / 3D كبيرة، وخريطة مفتوحة بالكامل.",
        bestForAr = "شاشة هافال H9 غير اللمسية والتحكم بالقرص والأزرار"
    ),
    MBUX_SPLIT(
        id = "mbux_split",
        titleAr = "2. قمرة القيادة الفاخرة المقسومة",
        shortLabel = "2. MBUX",
        badgeAr = "طبلون رقمي + خريطة 3D واسعة",
        summaryAr = "ثلث الشاشة عداد سرعة وساهر والتوجيه القادم وحالة GPS والبلوتوث، والثلثان خريطة 3D بمباني طبيعية وأسهم انعطاف.",
        bestForAr = "تجربة قيادة فاخرة مع عرض مستمر للسرعة والملاحة"
    ),
    MINIMAL_CLEAN(
        id = "minimal_clean",
        titleAr = "3. الواجهة الصافية فائقة البساطة",
        shortLabel = "3. صافية",
        badgeAr = "أوسع مساحة خريطة (85%+)",
        summaryAr = "شريط علوي واحد للبحث الصوتي والمدينة/البر، عمود جانبي واحد لـ + / − وموقعي ووين سيارتي، وشريط سفلي بـ 4 أزرار فقط.",
        bestForAr = "الجوال والاستخدام اليومي الهادئ بدون أي ازدحام"
    ),
    AUTO_SMART(
        id = "auto_smart",
        titleAr = "الدمج الذكي التلقائي",
        shortLabel = "تلقائي ذكي",
        badgeAr = "موصى به",
        summaryAr = "يختار قمرة MBUX المقسومة تلقائياً على شاشة السيارة العرضية، والواجهة الصافية تلقائياً على الجوال الطولي.",
        bestForAr = "استخدام التطبيق على شاشة السيارة والجوال معاً"
    ),
    CLASSIC(
        id = "classic",
        titleAr = "الواجهة الحرة (التقليدية)",
        shortLabel = "التقليدية",
        badgeAr = "تخصيص حر بالسحب",
        summaryAr = "الواجهة الحالية مع إمكانية سحب وتحريك وتكبير كل عنصر بحرية على الشاشة.",
        bestForAr = "من يفضل ترتيب الأزرار يدوياً في أي مكان"
    );

    companion object {
        fun fromId(id: String?): UiLayoutStyle =
            entries.firstOrNull { it.id == id } ?: CLASSIC

        /**
         * Resolves [AUTO_SMART] to the optimal concrete layout for the current screen orientation/width.
         */
        fun resolveEffective(style: UiLayoutStyle, isLandscapeCar: Boolean): UiLayoutStyle =
            if (style == AUTO_SMART) {
                if (isLandscapeCar) MBUX_SPLIT else MINIMAL_CLEAN
            } else {
                style
            }
    }
}
