package com.hubra.core

import java.time.Instant
import java.time.LocalDate

/** Inspect and restore use the same validation after schema migration. */
object RestoreValidation {
    fun checkState(s:AppState) {
        require(s.schemaVersion==StateMigration.CURRENT) { "备份版本不支持" }
        require(s.accounts.size==4 && s.accounts.map { it.id }.toSet()==setOf("campus","transport","bank","wechat")) { "账户数据不完整" }
        require(LocalDate.parse(s.settings.semesterStart).dayOfWeek==java.time.DayOfWeek.MONDAY); require(s.settings.semesterWeeks in 1..100)
        require(s.settings.periods.isNotEmpty() && s.settings.periods.map { it.number }.distinct().size==s.settings.periods.size)
        s.settings.periods.forEach { require(java.time.LocalTime.parse(it.start)<java.time.LocalTime.parse(it.end)) }
        fun <T> unique(items: List<T>, id:(T)->String) { require(items.map(id).distinct().size==items.size) { "备份包含重复ID" } }
        unique(s.exams){it.id}; s.exams.forEach { it.validate(s) }
        unique(s.transactions){it.id}; unique(s.tasks){it.id}; unique(s.courses){it.id}; unique(s.courseRules){it.id}; unique(s.courseExceptions){it.id}; unique(s.attachments){it.id}; unique(s.meals){it.id}; unique(s.operations){it.id}; unique(s.messages){it.id}; unique(s.reports){it.id}; unique(s.profiles){it.id}; unique(s.semesters){it.id}
        require(s.semesters.any { it.id==s.settings.activeSemesterId }) { "当前学期不存在" }
        s.semesters.forEach { require(it.name.isNotBlank() && it.weekCount in 1..100 && LocalDate.parse(it.startDate).dayOfWeek==java.time.DayOfWeek.MONDAY) }
        s.courses.forEach { c->require(s.semesters.any { it.id==c.semesterId }) { "课程所属学期不存在" } }
        s.transactions.forEach { require(s.accounts.any { a->a.id==it.accountId }); require(it.type in listOf("expense","income","transfer","refund","adjustment")); require(it.type=="adjustment" || it.amountCents>0); LocalDate.parse(it.date); Instant.parse(it.createdAt); if(it.type=="transfer")require(it.toAccountId!=it.accountId && s.accounts.any { a->a.id==it.toAccountId }) }
        s.accounts.forEach { CoreFunctions.balance(s,it.id) }
        s.courseRules.forEach { r->val course=s.courses.firstOrNull { it.id==r.courseId };require(course!=null); require(r.dayOfWeek in 1..7 && r.weeks.all { it in 1..100 }); require(r.startPeriod<=r.endPeriod); if(!r.deleted && !course.deleted) { val term=s.semesters.first { it.id==course.semesterId };require(r.weeks.all { it<=term.weekCount }); require(s.settings.periods.any { it.number==r.startPeriod } && s.settings.periods.any { it.number==r.endPeriod }) } }
        s.courseExceptions.forEach { require(s.courseRules.any { r->r.id==it.ruleId }); LocalDate.parse(it.date); it.movedDate?.let(LocalDate::parse) }
        s.tasks.forEach { it.date?.let(LocalDate::parse); it.time?.let(java.time.LocalTime::parse); require(it.repeat in listOf("none","daily","weekdays","weekly")) }
        s.attachments.forEach { require(it.sizeBytes>=0); if(it.importedAt.isNotBlank())Instant.parse(it.importedAt); it.date?.let(LocalDate::parse);it.deletedAt?.let(Instant::parse) }
        require(s.settings.photoRetentionDays in 1..36500)
        unique(s.taskDeferrals){it.id}
        unique(s.taskCompletions){it.id}
        s.taskCompletions.forEach { LocalDate.parse(it.date) }
        s.taskDeferrals.forEach { LocalDate.parse(it.sourceDate);LocalDate.parse(it.targetDate);it.targetTime?.let(java.time.LocalTime::parse) }
        java.time.ZoneId.of(s.settings.timezone)
        java.time.LocalTime.parse(s.settings.nightlyTime)
    }
}
