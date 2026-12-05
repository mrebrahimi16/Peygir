package com.mrebrahimi.peygir.data

object DefaultTagSeeder {
    private val defaults: List<Pair<String, List<String>>> = listOf(
        "خوراکی" to listOf("لبنیات", "نان و غلات", "پروتئین", "میوه و سبزی", "نوشیدنی", "تنقلات", "رستوران و غذای آماده"),
        "بهداشتی" to listOf("شوینده", "مراقبت شخصی"),
        "خانه و قبض" to listOf("لوازم خانه", "قبوض", "تعمیرات"),
        "پوشاک" to listOf("لباس", "کفش"),
        "سلامت و درمان" to listOf("ویزیت دکتر", "دارو", "آزمایش"),
        "حمل‌ونقل" to listOf("تاکسی و اسنپ", "بنزین", "سفر"),
        "هدیه و مناسبت" to listOf("هدیه", "گل و شیرینی"),
        "متفرقه" to listOf("عمومی")
    )

    suspend fun seedIfEmpty(tagDao: TagDao) {
        if (tagDao.countMajorTags() > 0) return
        defaults.forEachIndexed { majorIdx, (majorName, subNames) ->
            val majorId = tagDao.insertMajorTag(MajorTag(name = majorName, sortOrder = majorIdx))
            subNames.forEachIndexed { subIdx, subName ->
                tagDao.insertSubtag(Subtag(majorId = majorId, name = subName, sortOrder = subIdx))
            }
        }
    }
}