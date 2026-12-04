package com.example.vip

object SpecReportFormatter {

    fun formatMarkdown(result: VipAnalysisResult): String = buildString {
        // 9.1 Section 1: الأرقام المستخرجة والمقبولة والنتائج النهائية
        appendLine("## الأرقام المستخرجة والمقبولة والنتائج النهائية")
        appendLine()
        appendLine(result.finalSummaryLine)
        appendLine()
        val allUnique = result.analyzedNumbers
        if (allUnique.isEmpty()) {
            appendLine("لا توجد أرقام مستخرجة.")
        } else {
            val acceptedList = allUnique.filter { it.isAccepted }
            val rejectedList = allUnique.filter { !it.isAccepted }
            appendLine("- الأرقام الفريدة (${allUnique.size}) | المقبولة: ${acceptedList.size} | المستبعدة: ${rejectedList.size}")
            val displayCap = 250
            acceptedList.take(displayCap).forEach { item ->
                val tag = if (item.matchedPatterns.isEmpty()) {
                    item.acceptanceStatus.arabicLabel
                } else {
                    "${item.acceptanceStatus.arabicLabel} • ${item.matchedPatterns.joinToString(" + ") { it.title }}"
                }
                appendLine("  - `${item.number}` — $tag")
            }
            if (acceptedList.size > displayCap) {
                appendLine("  - ... (+${acceptedList.size - displayCap} رقم مقبول)")
            }
            if (rejectedList.isNotEmpty()) {
                appendLine("- المستبعدة (${rejectedList.size}): ${rejectedList.take(80).joinToString("، ") { it.number }}" +
                    if (rejectedList.size > 80) " … (+${rejectedList.size - 80})" else "")
            }
        }
        appendLine()

        // 9.1 Section 2: سجل الأرقام المقبولة (Groups 1-3, all valid partitions "u1 + u2 + ...")
        appendLine("## سجل الأرقام المقبولة")
        appendLine()
        val sections = SpecAnalyzer.groupAcceptedIntoFirstThreeGroups(result.analyzedNumbers)
        if (sections.isEmpty()) {
            appendLine("لا توجد أرقام مقبولة.")
            appendLine()
        } else {
            sections.forEach { section ->
                appendLine("### ${section.group.code} (${section.totalCount})")
                section.ruleBuckets.forEach { bucket ->
                    appendLine("#### بند ${bucket.rule.code}: ${bucket.rule.title}")
                    bucket.numbers.forEach { item ->
                        val partitions = item.allPartitions
                        val partsSummary = if (partitions.isEmpty()) {
                            item.matchedPatterns.joinToString(" + ") { it.title }
                        } else {
                            partitions.take(12).joinToString(" | ") { it.formatted } +
                                if (partitions.size > 12) " | (+${partitions.size - 12})" else ""
                        }
                        appendLine("- `${item.number}`: $partsSummary")
                    }
                    appendLine("العدد في بند ${bucket.rule.code}: ${bucket.numbers.size}")
                    appendLine()
                }
            }
        }

        // 9.1 Section 3: المجموعة الرابعة وتقسيماتها
        appendLine("## المجموعة الرابعة وتقسيماتها")
        appendLine()
        appendLine("### 1. سلاسل بفارق 1")
        if (result.consecutiveChains.isEmpty()) {
            appendLine("لا يوجد")
        } else {
            result.consecutiveChains.forEach { c ->
                appendLine("- سلسلة (طول ${c.length}، الفارق +1): ${c.numbers.joinToString(" -> ")}")
            }
        }
        appendLine()

        appendLine("### 2. أزواج بفارق 1")
        if (result.consecutivePairs.isEmpty()) {
            appendLine("لا يوجد")
        } else {
            result.consecutivePairs.forEach { p ->
                val diff = p.second.toLong() - p.first.toLong()
                appendLine("- `${p.first}` و `${p.second}` (الفارق $diff)")
            }
        }
        appendLine()

        appendLine("### 3. علاقات بفارق 10")
        if (result.step10Sequences.isEmpty()) {
            appendLine("لا يوجد")
        } else {
            result.step10Sequences.forEach { s ->
                appendLine("- علاقة (طول ${s.length}، الفارق +10): ${s.numbers.joinToString(" -> ")}")
            }
        }
        appendLine()

        // 9.1 Section 4 & Section 10: النتيجة النهائية (جدول من عمودين × 20 سطرًا)
        appendLine("## النتيجة النهائية")
        appendLine()
        appendLine("| البند | العدد |")
        appendLine("|---|---:|")
        result.statsTable20.forEach { row ->
            appendLine("| ${row.label} | ${row.count} |")
        }
    }
}
