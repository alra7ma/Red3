package com.example.vip

object SpecReportFormatter {

    fun formatMarkdown(result: VipAnalysisResult): String = buildString {
        appendLine("# تقرير استخراج وتصنيف الأرقام المميزة — Vodafone RED / FLEX")
        appendLine()
        appendLine("**الملخص النهائي:** ${result.finalSummaryLine}")
        appendLine()
        appendLine("## 1) جدول الإحصاءات الموحد (20 بندًا)")
        appendLine("| # | البند | العدد | ملاحظات |")
        appendLine("|---:|---|---:|---|")
        result.statsTable20.forEach { row ->
            appendLine("| ${row.index} | ${row.label} | ${row.count} | ${row.note.ifBlank { "—" }} |")
        }
        appendLine()

        val accepted = result.analyzedNumbers.filter { it.isAccepted }
        appendLine("## 2) الأرقام المقبولة (${accepted.size})")
        if (accepted.isEmpty()) {
            appendLine("_لا توجد أرقام مقبولة._")
        } else {
            accepted.forEach { item ->
                val partText = item.bestPartition?.formatted ?: "—"
                val patText = if (item.matchedPatterns.isEmpty()) {
                    "—"
                } else {
                    item.matchedPatterns.joinToString("، ") { it.code }
                }
                val ruleCode = item.primaryRule?.code ?: "—"
                appendLine("- `${item.number}` | ${item.acceptanceStatus.arabicLabel} | قاعدة `$ruleCode` | تقسيم: `$partText` | أنماط: $patText")
            }
        }
        appendLine()

        val rejected = result.analyzedNumbers.filter { !it.isAccepted }
        appendLine("## 3) الأرقام المستبعدة (${rejected.size})")
        if (rejected.isEmpty()) {
            appendLine("_لا توجد أرقام مستبعدة._")
        } else {
            rejected.take(200).forEach { item ->
                appendLine("- `${item.number}` (ظهور #${item.firstOccurrenceIndex + 1})")
            }
            if (rejected.size > 200) {
                appendLine("- ... وعدد ${rejected.size - 200} رقمًا مستبعدًا إضافيًا.")
            }
        }
        appendLine()

        appendLine("## 4) المجموعة الرابعة — العلاقات التتابعية والقفز (+1 و +10)")
        appendLine("- سلاسل متتالية (+1 بطول ≥ 3): ${result.consecutiveChains.size}")
        result.consecutiveChains.forEach { c ->
            appendLine("  - `${c.start}` .. `${c.end}` (طول ${c.length}): ${c.numbers.joinToString(", ")}")
        }
        appendLine("- أزواج متتالية (+1): ${result.consecutivePairs.size}")
        result.consecutivePairs.forEach { p ->
            appendLine("  - `${p.first}` -> `${p.second}`")
        }
        appendLine("- متواليات قفز (+10): ${result.step10Sequences.size}")
        result.step10Sequences.forEach { s ->
            appendLine("  - `${s.start}` .. `${s.end}` (طول ${s.length}): ${s.numbers.joinToString(", ")}")
        }
    }
}
