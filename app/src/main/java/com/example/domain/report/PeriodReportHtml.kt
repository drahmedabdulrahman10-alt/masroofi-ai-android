package com.example.domain.report

import com.example.data.local.TransactionType
import com.example.domain.CategoryBreakdownItem
import com.example.domain.MoneyUtils
import java.util.Locale

/**
 * Renders a [PeriodReport] into a self-contained, print-friendly RTL Arabic HTML document
 * suitable for Android WebView + PrintManager (A4 / Save as PDF).
 */
object PeriodReportHtml {

    fun render(report: PeriodReport): String {
        val currency = report.currencySymbol
        val generatedDate = MoneyUtils.formatArabicReadableDate(report.generatedAtMillis)
        val periodRange = "${report.periodStartIso} إلى ${report.periodEndIso}"

        val sb = StringBuilder(8192)
        sb.append(
            """
            <!DOCTYPE html>
            <html dir="rtl" lang="ar">
            <head>
            <meta charset="UTF-8">
            <meta name="viewport" content="width=device-width, initial-scale=1.0">
            <title>${escapeHtml("مصروفي - كشف حساب ${report.periodLabel}")}</title>
            <style>
            @page {
                size: A4;
                margin: 14mm;
            }
            * {
                box-sizing: border-box;
            }
            body {
                font-family: "Tahoma", "Arial", "Noto Sans Arabic", sans-serif;
                color: #1e293b;
                background: #ffffff;
                margin: 0;
                padding: 16px;
                font-size: 12px;
                line-height: 1.5;
                direction: rtl;
                text-align: right;
            }
            .header {
                display: flex;
                justify-content: space-between;
                align-items: flex-start;
                border-bottom: 2px solid #0f766e;
                padding-bottom: 12px;
                margin-bottom: 16px;
            }
            .brand-title {
                font-size: 22px;
                font-weight: bold;
                color: #0f766e;
                margin: 0 0 4px 0;
            }
            .brand-subtitle {
                font-size: 13px;
                color: #475569;
                margin: 0;
            }
            .meta {
                text-align: left;
                font-size: 11px;
                color: #475569;
            }
            .meta div {
                margin-bottom: 2px;
            }
            .summary-grid {
                display: table;
                width: 100%;
                table-layout: fixed;
                border-collapse: separate;
                border-spacing: 8px 0;
                margin: 0 -8px 18px -8px;
            }
            .summary-box {
                display: table-cell;
                background: #f8fafc;
                border: 1px solid #cbd5e1;
                border-radius: 8px;
                padding: 10px 8px;
                vertical-align: top;
            }
            .summary-label {
                font-size: 10px;
                color: #64748b;
                margin-bottom: 4px;
            }
            .summary-value {
                font-size: 13px;
                font-weight: bold;
                color: #0f172a;
                white-space: nowrap;
            }
            .income {
                color: #15803d;
            }
            .expense {
                color: #b91c1c;
            }
            h2 {
                font-size: 14px;
                color: #0f172a;
                border-right: 3px solid #0f766e;
                padding-right: 8px;
                margin: 18px 0 8px 0;
            }
            table {
                width: 100%;
                border-collapse: collapse;
                margin-bottom: 14px;
                font-size: 11px;
            }
            thead {
                display: table-header-group;
            }
            tr {
                break-inside: avoid;
                page-break-inside: avoid;
            }
            th {
                background-color: #f1f5f9;
                color: #0f172a;
                font-weight: bold;
                text-align: right;
                padding: 7px 8px;
                border: 1px solid #cbd5e1;
            }
            td {
                padding: 6px 8px;
                border: 1px solid #e2e8f0;
                vertical-align: top;
            }
            tbody tr:nth-child(even) {
                background-color: #f8fafc;
            }
            .num {
                white-space: nowrap;
                font-variant-numeric: tabular-nums;
            }
            .notes {
                display: block;
                font-size: 10px;
                color: #64748b;
                margin-top: 2px;
            }
            .badge {
                display: inline-block;
                font-size: 9px;
                padding: 1px 5px;
                border-radius: 4px;
                background: #e0f2fe;
                color: #0369a1;
                margin-right: 4px;
            }
            .empty-note {
                color: #64748b;
                font-size: 11px;
                padding: 8px 0;
            }
            .footer {
                margin-top: 16px;
                padding-top: 8px;
                border-top: 1px solid #e2e8f0;
                font-size: 10px;
                color: #64748b;
                text-align: center;
            }
            </style>
            </head>
            <body>
            """.trimIndent()
        )

        // Header
        sb.append("<div class=\"header\">")
        sb.append("<div>")
        sb.append("<h1 class=\"brand-title\">مصروفي</h1>")
        sb.append("<p class=\"brand-subtitle\">كشف حساب الفترة: ${escapeHtml(report.periodLabel)}</p>")
        sb.append("</div>")
        sb.append("<div class=\"meta\">")
        sb.append("<div><strong>الفترة:</strong> ${escapeHtml(periodRange)}</div>")
        sb.append("<div><strong>تاريخ الإصدار:</strong> ${escapeHtml(generatedDate)}</div>")
        sb.append("<div><strong>العملة:</strong> ${escapeHtml(report.currencyCode)} (${escapeHtml(currency)})</div>")
        sb.append("</div>")
        sb.append("</div>")

        // Summary boxes
        val netClass = if (report.netCashFlowMinorUnits >= 0L) "income" else "expense"
        sb.append("<div class=\"summary-grid\">")
        appendSummaryBox(
            sb,
            "رصيد بداية الفترة",
            MoneyUtils.formatMinorUnits(report.startingBalanceMinorUnits, currency, masked = false),
            ""
        )
        appendSummaryBox(
            sb,
            "إجمالي الدخل",
            MoneyUtils.formatMinorUnits(report.totalIncomeMinorUnits, currency, masked = false),
            "income"
        )
        appendSummaryBox(
            sb,
            "إجمالي المصروفات",
            MoneyUtils.formatMinorUnits(report.totalExpenseMinorUnits, currency, masked = false),
            "expense"
        )
        appendSummaryBox(
            sb,
            "صافي الفترة",
            MoneyUtils.formatMinorUnits(report.netCashFlowMinorUnits, currency, showPlusSign = true, masked = false),
            netClass
        )
        appendSummaryBox(
            sb,
            "رصيد نهاية الفترة",
            MoneyUtils.formatMinorUnits(report.closingBalanceMinorUnits, currency, masked = false),
            ""
        )
        sb.append("</div>")

        // Expense & Income category tables
        if (report.expenseByCategory.isNotEmpty()) {
            sb.append("<h2>توزيع المصروفات حسب التصنيف</h2>")
            appendCategoryTable(sb, report.expenseByCategory, currency)
        }
        if (report.incomeByCategory.isNotEmpty()) {
            sb.append("<h2>توزيع الدخل حسب التصنيف</h2>")
            appendCategoryTable(sb, report.incomeByCategory, currency)
        }

        // Wallet summary table
        if (report.walletTotals.isNotEmpty()) {
            sb.append("<h2>ملخص المحافظ</h2>")
            sb.append("<table><thead><tr>")
            sb.append("<th>المحفظة</th>")
            sb.append("<th>المعاملات</th>")
            sb.append("<th>الدخل</th>")
            sb.append("<th>المصروفات</th>")
            sb.append("<th>الصافي</th>")
            sb.append("</tr></thead><tbody>")
            for (wallet in report.walletTotals) {
                val walletNetClass = if (wallet.netMinorUnits >= 0L) "income" else "expense"
                sb.append("<tr>")
                sb.append("<td>${escapeHtml(wallet.walletName)}</td>")
                sb.append("<td class=\"num\">${wallet.transactionCount}</td>")
                sb.append("<td class=\"num income\">${escapeHtml(MoneyUtils.formatMinorUnits(wallet.incomeMinorUnits, currency, masked = false))}</td>")
                sb.append("<td class=\"num expense\">${escapeHtml(MoneyUtils.formatMinorUnits(wallet.expenseMinorUnits, currency, masked = false))}</td>")
                sb.append("<td class=\"num $walletNetClass\">${escapeHtml(MoneyUtils.formatMinorUnits(wallet.netMinorUnits, currency, showPlusSign = true, masked = false))}</td>")
                sb.append("</tr>")
            }
            sb.append("</tbody></table>")
        }

        // Transactions table
        sb.append("<h2>سجل المعاملات (${report.rows.size})</h2>")
        if (report.rows.isEmpty()) {
            sb.append("<p class=\"empty-note\">لا توجد معاملات مسجلة في هذه الفترة.</p>")
        } else {
            sb.append("<table><thead><tr>")
            sb.append("<th>التاريخ</th>")
            sb.append("<th>الوصف</th>")
            sb.append("<th>التصنيف</th>")
            sb.append("<th>المحفظة</th>")
            sb.append("<th>النوع</th>")
            sb.append("<th>المبلغ</th>")
            sb.append("<th>الرصيد بعده</th>")
            sb.append("</tr></thead><tbody>")

            for (row in report.rows) {
                val tx = row.transaction
                val dateIso = MoneyUtils.epochMillisToIsoDate(tx.transactionDate)
                val isIncome = tx.type == TransactionType.INCOME
                val typeLabel = if (isIncome) "دخل" else "مصروف"
                val amountClass = if (isIncome) "income" else "expense"
                val signedAmount = if (isIncome) tx.amountMinorUnits else -tx.amountMinorUnits

                sb.append("<tr>")
                sb.append("<td class=\"num\">${escapeHtml(dateIso)}</td>")
                sb.append("<td>")
                sb.append(escapeHtml(tx.description))
                if (tx.notes.isNotBlank()) {
                    sb.append("<span class=\"notes\">${escapeHtml(tx.notes)}</span>")
                }
                sb.append("</td>")
                sb.append("<td>${escapeHtml(row.categoryName)}</td>")
                sb.append("<td>${escapeHtml(row.walletName)}</td>")
                sb.append("<td>")
                sb.append(typeLabel)
                if (tx.isRefundOffset) {
                    sb.append("<span class=\"badge\">استرداد</span>")
                }
                sb.append("</td>")
                sb.append("<td class=\"num $amountClass\">${escapeHtml(MoneyUtils.formatMinorUnits(signedAmount, currency, showPlusSign = true, masked = false))}</td>")
                sb.append("<td class=\"num\">${escapeHtml(MoneyUtils.formatMinorUnits(row.runningBalanceAfterMinorUnits, currency, masked = false))}</td>")
                sb.append("</tr>")
            }
            sb.append("</tbody></table>")
        }

        val hasDebtSection = report.debtRows.isNotEmpty() ||
            report.periodEndDebtOwedToMeMinorUnits > 0L ||
            report.periodEndDebtIOweMinorUnits > 0L
        if (hasDebtSection) {
            sb.append("<h2>حركات ليا وعليا (${report.debtRows.size})</h2>")
            val debtNetClass = if (report.periodEndDebtNetMinorUnits >= 0L) "income" else "expense"
            sb.append("<div class=\"summary-grid\">")
            appendSummaryBox(
                sb,
                "ليا عند الناس (نهاية الفترة)",
                MoneyUtils.formatMinorUnits(report.periodEndDebtOwedToMeMinorUnits, currency, masked = false),
                "income"
            )
            appendSummaryBox(
                sb,
                "عليا للناس (نهاية الفترة)",
                MoneyUtils.formatMinorUnits(report.periodEndDebtIOweMinorUnits, currency, masked = false),
                "expense"
            )
            appendSummaryBox(
                sb,
                "صافي ليا وعليا",
                MoneyUtils.formatMinorUnits(report.periodEndDebtNetMinorUnits, currency, showPlusSign = true, masked = false),
                debtNetClass
            )
            sb.append("</div>")

            if (report.debtRows.isEmpty()) {
                sb.append("<p class=\"empty-note\">لا توجد حركات مديونية مسجلة خلال هذه الفترة.</p>")
            } else {
                sb.append("<table><thead><tr>")
                sb.append("<th>التاريخ</th>")
                sb.append("<th>الشخص</th>")
                sb.append("<th>النوع</th>")
                sb.append("<th>المبلغ</th>")
                sb.append("<th>المحفظة</th>")
                sb.append("<th>التأثير على الرصيد</th>")
                sb.append("</tr></thead><tbody>")

                for (debtRow in report.debtRows) {
                    val entry = debtRow.entry
                    val dateIso = MoneyUtils.epochMillisToIsoDate(entry.entryDate)
                    sb.append("<tr>")
                    sb.append("<td class=\"num\">${escapeHtml(dateIso)}</td>")
                    sb.append("<td>")
                    sb.append(escapeHtml(debtRow.personName))
                    if (entry.note.isNotBlank()) {
                        sb.append("<span class=\"notes\">${escapeHtml(entry.note)}</span>")
                    }
                    sb.append("</td>")
                    sb.append("<td>${escapeHtml(entry.kind.arabicLabel)}</td>")
                    sb.append("<td class=\"num\">${escapeHtml(MoneyUtils.formatMinorUnits(entry.amountMinorUnits, currency, masked = false))}</td>")
                    sb.append("<td>${escapeHtml(debtRow.walletName)}</td>")
                    if (!entry.affectsBalance) {
                        sb.append("<td><span class=\"badge\">لا يؤثر على الرصيد</span></td>")
                    } else {
                        val deltaClass = if (debtRow.cashDeltaMinorUnits >= 0L) "income" else "expense"
                        sb.append("<td class=\"num $deltaClass\">${escapeHtml(MoneyUtils.formatMinorUnits(debtRow.cashDeltaMinorUnits, currency, showPlusSign = true, masked = false))}</td>")
                    }
                    sb.append("</tr>")
                }
                sb.append("</tbody></table>")
            }
        }

        sb.append("<div class=\"footer\">تم إنشاء هذا التقرير من تطبيق مصروفي • ${escapeHtml(generatedDate)}</div>")
        sb.append("</body></html>")
        return sb.toString()
    }

    private fun appendSummaryBox(
        sb: StringBuilder,
        label: String,
        value: String,
        valueClass: String
    ) {
        sb.append("<div class=\"summary-box\">")
        sb.append("<div class=\"summary-label\">${escapeHtml(label)}</div>")
        val cls = if (valueClass.isNotEmpty()) "summary-value $valueClass" else "summary-value"
        sb.append("<div class=\"$cls\">${escapeHtml(value)}</div>")
        sb.append("</div>")
    }

    private fun appendCategoryTable(
        sb: StringBuilder,
        items: List<CategoryBreakdownItem>,
        currency: String
    ) {
        sb.append("<table><thead><tr>")
        sb.append("<th>التصنيف</th>")
        sb.append("<th>عدد المعاملات</th>")
        sb.append("<th>المبلغ</th>")
        sb.append("<th>النسبة</th>")
        sb.append("</tr></thead><tbody>")
        for (item in items) {
            val pctStr = String.format(Locale.US, "%.1f%%", item.percentageOfTotal)
            sb.append("<tr>")
            sb.append("<td>${escapeHtml(item.categoryName)}</td>")
            sb.append("<td class=\"num\">${item.transactionCount}</td>")
            sb.append("<td class=\"num\">${escapeHtml(MoneyUtils.formatMinorUnits(item.totalMinorUnits, currency, masked = false))}</td>")
            sb.append("<td class=\"num\">$pctStr</td>")
            sb.append("</tr>")
        }
        sb.append("</tbody></table>")
    }

    fun escapeHtml(text: String): String {
        if (text.isEmpty()) return text
        val sb = StringBuilder(text.length + 16)
        for (ch in text) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&#39;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
