package com.mrebrahimi.peygir.data

import androidx.room.TypeConverter

class Converters {
    @TypeConverter
    fun fromReminderType(value: ReminderType): String = value.name

    @TypeConverter
    fun toReminderType(value: String): ReminderType = ReminderType.valueOf(value)

    @TypeConverter
    fun fromReminderSource(value: ReminderSource): String = value.name

    @TypeConverter
    fun toReminderSource(value: String): ReminderSource = ReminderSource.valueOf(value)

    @TypeConverter
    fun fromRepeatUnit(value: RepeatUnit): String = value.name

    @TypeConverter
    fun toRepeatUnit(value: String): RepeatUnit = RepeatUnit.valueOf(value)

    @TypeConverter
    fun fromReminderStatus(value: ReminderStatus): String = value.name

    @TypeConverter
    fun toReminderStatus(value: String): ReminderStatus = ReminderStatus.valueOf(value)

    @TypeConverter
    fun fromReminderActionType(value: ReminderActionType): String = value.name

    @TypeConverter
    fun toReminderActionType(value: String): ReminderActionType = ReminderActionType.valueOf(value)

    @TypeConverter
    fun fromAlarmNameVisibility(value: AlarmNameVisibility): String = value.name

    @TypeConverter
    fun toAlarmNameVisibility(value: String): AlarmNameVisibility =
        runCatching { AlarmNameVisibility.valueOf(value) }.getOrDefault(AlarmNameVisibility.FULL)

    @TypeConverter
    fun fromIntList(values: List<Int>): String = values.joinToString(",")

    @TypeConverter
    fun toIntList(raw: String): List<Int> {
        if (raw.isBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.trim().toIntOrNull() }
    }
}