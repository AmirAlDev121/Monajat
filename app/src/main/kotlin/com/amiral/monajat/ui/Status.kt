package com.amiral.monajat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amiral.monajat.data.RefreshState
import com.amiral.monajat.data.TodaySource
import com.amiral.monajat.domain.fa

private enum class StatusKind { FETCHING, ERROR, MISSING, MANUAL, READY }

/**
 * The one status component used by both the Today and the Settings screens, so they can never disagree.
 * Priority: fetching > error (and nothing usable) > missing > manual entry > ready.
 * [onRetry] adds a retry button for the error / missing states.
 */
@Composable
fun DataStatusBanner(
    cityName: String,
    cityId: String,
    year: Int,
    source: TodaySource,
    hasYear: Boolean,
    refresh: RefreshState,
    onRetry: (() -> Unit)? = null,
) {
    val p = palette
    val failed = (refresh as? RefreshState.Failed)?.takeIf { it.cityId == cityId }
    val loading = refresh is RefreshState.Loading
    val kind = when {
        loading -> StatusKind.FETCHING
        failed != null && source == TodaySource.NONE -> StatusKind.ERROR
        source == TodaySource.NONE -> StatusKind.MISSING
        source == TodaySource.MANUAL -> StatusKind.MANUAL
        else -> StatusKind.READY
    }
    val accent = when (kind) {
        StatusKind.FETCHING -> p.gold
        StatusKind.ERROR, StatusKind.MISSING -> p.danger
        StatusKind.MANUAL -> p.gold
        StatusKind.READY -> p.ok
    }
    val icon = when (kind) {
        StatusKind.FETCHING -> "⟳"
        StatusKind.ERROR -> "⚠️"
        StatusKind.MISSING -> "📭"
        StatusKind.MANUAL -> "✍️"
        StatusKind.READY -> "✅"
    }
    val title = when (kind) {
        StatusKind.FETCHING -> "در حال دریافت اطلاعات…"
        StatusKind.ERROR -> "دریافت اطلاعات ناموفق بود"
        StatusKind.MISSING -> "اطلاعات اذان ناموجود"
        StatusKind.MANUAL -> "زمان‌های امروز دستی وارد شده"
        StatusKind.READY -> "آماده — آفلاین در دسترس"
    }
    val desc = when (kind) {
        StatusKind.FETCHING -> "تقویم سال ${year.fa()} برای «$cityName» دریافت می‌شود."
        StatusKind.ERROR -> failed?.message ?: "خطای نامشخص"
        StatusKind.MISSING -> if (hasYear) {
            "تقویم سال ${year.fa()} ذخیره است اما امروز در آن پیدا نشد."
        } else {
            "برای «$cityName» در سال ${year.fa()} داده‌ای ذخیره نیست. اطلاعات را از وب دریافت کنید، فایل JSON درون‌ریزی کنید یا زمان‌های امروز را دستی وارد کنید."
        }
        StatusKind.MANUAL -> if (hasYear) "تقویم سال ${year.fa()} هم ذخیره است." else "تقویم سال ${year.fa()} ذخیره نشده؛ این زمان‌ها فقط برای امروز معتبرند."
        StatusKind.READY -> "تقویم سال ${year.fa()} برای «$cityName» ذخیره شده است."
    }
    val badge = when (kind) {
        StatusKind.FETCHING -> "در حال دریافت"
        StatusKind.ERROR -> "خطا"
        StatusKind.MISSING -> "ناموجود"
        StatusKind.MANUAL -> "دستی"
        StatusKind.READY -> "آماده"
    }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Text(icon, fontSize = 20.sp)
            }
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = p.text)
                Text(desc, fontSize = 13.sp, color = p.text.copy(alpha = 0.8f), lineHeight = 21.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Text(
                badge, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accent,
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(accent.copy(alpha = 0.15f)).padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }

        // A refresh that failed while usable data (cache / manual) still exists: keep it visible but secondary.
        if (failed != null && kind != StatusKind.ERROR && kind != StatusKind.FETCHING) {
            Text("آخرین به‌روزرسانی ناموفق بود: ${failed.message}", fontSize = 12.sp, color = p.danger, lineHeight = 19.sp)
        }

        val detail = failed?.detail
        if (detail != null && kind != StatusKind.FETCHING) {
            Text("جزئیات فنی (برای گزارش مشکل؛ قابل انتخاب و کپی)", fontSize = 11.sp, color = p.muted)
            SelectionContainer {
                Text(
                    detail, fontSize = 11.sp, lineHeight = 17.sp, fontFamily = FontFamily.Monospace, color = p.text,
                    style = TextStyle(textDirection = TextDirection.Ltr),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.surface2).padding(10.dp),
                )
            }
        }

        if (onRetry != null && (kind == StatusKind.ERROR || kind == StatusKind.MISSING)) {
            PrimaryButton("⟳ تلاش دوباره", Modifier.fillMaxWidth(), onClick = onRetry)
        }
    }
}
