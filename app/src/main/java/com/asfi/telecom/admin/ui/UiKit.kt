package com.asfi.telecom.admin.ui

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.asfi.telecom.admin.AppFonts
import com.asfi.telecom.admin.model.FormatUtil
import com.asfi.telecom.admin.util.I18n
import java.net.URLEncoder

object UiColors {
    val NAVY = Color.parseColor("#0B1F3A")
    val NAVY_SURFACE = Color.parseColor("#132B4D")
    val GOLD = Color.parseColor("#EAB308")
    val GOLD_DARK = Color.parseColor("#CA8A04")
    val GOLD_SOFT = Color.parseColor("#FEF9C3")
    val CANVAS = Color.parseColor("#F8FAFC")
    val WHITE = Color.parseColor("#FFFFFF")
    val MUTED_BG = Color.parseColor("#F1F5F9")
    val BORDER = Color.parseColor("#E2E8F0")
    val BORDER_STRONG = Color.parseColor("#CBD5E1")
    val TEXT_PRIMARY = Color.parseColor("#0F172A")
    val TEXT_SECONDARY = Color.parseColor("#475569")
    val TEXT_MUTED = Color.parseColor("#64748B")
    val EMERALD = Color.parseColor("#047857")
    val EMERALD_SOFT = Color.parseColor("#ECFDF5")
    val RED = Color.parseColor("#DC2626")
    val RED_SOFT = Color.parseColor("#FEF2F2")
    val ORANGE = Color.parseColor("#C2410C")
    val ORANGE_SOFT = Color.parseColor("#FFF7ED")
    val BLUE = Color.parseColor("#1D4ED8")
    val BLUE_SOFT = Color.parseColor("#EFF6FF")
}

fun Context.dp(value: Int): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

fun roundedBg(context: Context, fill: Int, stroke: Int = 0, strokeDp: Int = 1, radiusDp: Int = 10): GradientDrawable {
    return GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(fill)
        cornerRadius = context.dp(radiusDp).toFloat()
        if (stroke != 0) {
            setStroke(context.dp(strokeDp), stroke)
        }
    }
}

fun LinearLayout.addSpace(context: Context, dpHeight: Int) {
    val v = View(context)
    addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(dpHeight)))
}

fun LinearLayout.addHSpace(context: Context, dpWidth: Int) {
    val v = View(context)
    addView(v, LinearLayout.LayoutParams(context.dp(dpWidth), 1))
}

@Suppress("DEPRECATION")
fun View.setCompatBackground(drawable: android.graphics.drawable.Drawable?) {
    background = drawable
}

object UiKit {
    fun vBox(context: Context, padDp: Int = 0): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        if (padDp > 0) {
            val p = context.dp(padDp)
            setPadding(p, p, p, p)
        }
    }

    fun hBox(context: Context, gravity: Int = Gravity.CENTER_VERTICAL): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        this.gravity = gravity
    }

    fun card(context: Context, padDp: Int = 14, bgColor: Int = UiColors.WHITE, borderColor: Int = UiColors.BORDER): LinearLayout =
        vBox(context, padDp).apply {
            setCompatBackground(roundedBg(context, bgColor, borderColor, 1, 12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = context.dp(10)
            }
        }

    fun text(
        context: Context,
        str: String,
        sizeSp: Float = 13f,
        color: Int = UiColors.TEXT_PRIMARY,
        bold: Boolean = false,
        mono: Boolean = false,
        lang: String = "en"
    ): TextView = TextView(context).apply {
        text = str
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(color)
        typeface = when {
            mono -> AppFonts.mono
            lang == "bn" -> AppFonts.bangla
            bold -> AppFonts.display
            else -> AppFonts.body
        }
        if (bold && (lang == "bn" || mono)) {
            paint.isFakeBoldText = true
        }
    }

    fun badge(context: Context, str: String, bgColor: Int, textColor: Int, mono: Boolean = false): TextView =
        text(context, str, 11f, textColor, bold = true, mono = mono).apply {
            setCompatBackground(roundedBg(context, bgColor, 0, 0, 6))
            setPadding(context.dp(8), context.dp(3), context.dp(8), context.dp(3))
            gravity = Gravity.CENTER
        }

    fun safeButton(
        context: Context,
        label: String,
        bgColor: Int,
        textColor: Int,
        borderColor: Int = 0,
        minHeightDp: Int = 48,
        sizeSp: Float = 13f,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        text = label
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(textColor)
        typeface = AppFonts.display
        paint.isFakeBoldText = true
        setCompatBackground(roundedBg(context, bgColor, borderColor, 1, 8))
        minHeight = context.dp(minHeightDp)
        minWidth = context.dp(48)
        setPadding(context.dp(12), context.dp(8), context.dp(12), context.dp(8))
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    fun goldBtn(context: Context, label: String, onClick: () -> Unit): TextView =
        safeButton(context, label, UiColors.GOLD, UiColors.NAVY, onClick = onClick)

    fun navyBtn(context: Context, label: String, onClick: () -> Unit): TextView =
        safeButton(context, label, UiColors.NAVY, UiColors.WHITE, onClick = onClick)

    fun outlineBtn(context: Context, label: String, onClick: () -> Unit): TextView =
        safeButton(context, label, UiColors.WHITE, UiColors.TEXT_PRIMARY, UiColors.BORDER_STRONG, onClick = onClick)

    fun dangerBtn(context: Context, label: String, onClick: () -> Unit): TextView =
        safeButton(context, label, UiColors.RED_SOFT, UiColors.RED, UiColors.RED, minHeightDp = 48, sizeSp = 12f, onClick = onClick)

    fun chip(context: Context, label: String, active: Boolean, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(if (active) UiColors.WHITE else UiColors.TEXT_SECONDARY)
            typeface = AppFonts.display
            paint.isFakeBoldText = active
            setCompatBackground(
                roundedBg(
                    context,
                    if (active) UiColors.NAVY else UiColors.WHITE,
                    if (active) UiColors.NAVY else UiColors.BORDER_STRONG,
                    1,
                    18
                )
            )
            minHeight = context.dp(40)
            setPadding(context.dp(12), context.dp(6), context.dp(12), context.dp(6))
            isClickable = true
            setOnClickListener { onClick() }
        }

    fun input(
        context: Context,
        hintText: String,
        initial: String = "",
        inputType: Int = InputType.TYPE_CLASS_TEXT,
        mono: Boolean = false
    ): EditText = EditText(context).apply {
        hint = hintText
        setText(initial)
        this.inputType = inputType
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setTextColor(UiColors.TEXT_PRIMARY)
        setHintTextColor(UiColors.TEXT_MUTED)
        typeface = if (mono) AppFonts.mono else AppFonts.body
        setCompatBackground(roundedBg(context, UiColors.WHITE, UiColors.BORDER_STRONG, 1, 8))
        setPadding(context.dp(12), context.dp(10), context.dp(12), context.dp(10))
        minHeight = context.dp(48)
        setSingleLine(inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE == 0)
    }

    fun fieldLabel(context: Context, str: String, lang: String = "en"): TextView =
        text(context, str, 11f, UiColors.TEXT_SECONDARY, bold = true, lang = lang).apply {
            setPadding(0, context.dp(6), 0, context.dp(3))
        }

    fun divider(context: Context): View = View(context).apply {
        setBackgroundColor(UiColors.BORDER)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            context.dp(1)
        ).apply {
            topMargin = context.dp(8)
            bottomMargin = context.dp(8)
        }
    }

    fun kpiCard(
        context: Context,
        title: String,
        value: String,
        valueColor: Int = UiColors.NAVY,
        bgColor: Int = UiColors.WHITE,
        titleColor: Int = UiColors.TEXT_MUTED,
        borderColor: Int = UiColors.BORDER
    ): LinearLayout = vBox(context, 12).apply {
        setCompatBackground(roundedBg(context, bgColor, borderColor, 1, 12))
        addView(text(context, title, 11f, titleColor, bold = false))
        addSpace(context, 4)
        addView(text(context, value, 18f, valueColor, bold = true, mono = true))
    }

    fun emptyState(context: Context, message: String, lang: String): LinearLayout =
        vBox(context, 20).apply {
            gravity = Gravity.CENTER
            setCompatBackground(roundedBg(context, UiColors.WHITE, UiColors.BORDER, 1, 12))
            addView(text(context, message, 13f, UiColors.TEXT_MUTED, lang = lang).apply {
                gravity = Gravity.CENTER
            })
        }

    fun toast(context: Context, message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        toast(context, "Copied!")
    }

    fun shareText(context: Context, title: String, content: String) {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, content)
            }
            context.startActivity(Intent.createChooser(intent, title))
        } catch (_: Throwable) {
            copyToClipboard(context, title, content)
        }
    }

    fun shareWhatsApp(context: Context, phone: String?, message: String) {
        try {
            val normalized = I18n.normalizeBdPhone(phone)
            val encoded = URLEncoder.encode(message, "UTF-8")
            val url = if (normalized.isNotEmpty()) {
                "https://wa.me/$normalized?text=$encoded"
            } else {
                "https://wa.me/?text=$encoded"
            }
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        } catch (_: Throwable) {
            shareText(context, "WhatsApp Receipt", message)
        }
    }

    fun confirmDelete(context: Context, lang: String, itemName: String, onConfirm: () -> Unit) {
        AlertDialog.Builder(context)
            .setTitle(I18n.pick(lang, "Delete?", "মুছে ফেলবেন?"))
            .setMessage(I18n.pick(lang, "Remove \"$itemName\"?", "\"$itemName\" মুছে ফেলতে চান?"))
            .setPositiveButton(I18n.pick(lang, "Delete", "মুছুন")) { _, _ -> onConfirm() }
            .setNegativeButton(I18n.pick(lang, "Cancel", "বাতিল"), null)
            .show()
    }

    fun wrapWeight(child: View, weight: Float = 1f, marginEndDp: Int = 0, context: Context): View {
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight)
        if (marginEndDp > 0) lp.rightMargin = context.dp(marginEndDp)
        child.layoutParams = lp
        return child
    }

    fun frameWithWeight(context: Context, child: View, weight: Float = 1f): FrameLayout =
        FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight)
            addView(child)
        }
}

data class DayCashflow(val date: String, val label: String, val income: Double, val expense: Double)

/**
 * Lightweight Canvas bar chart (API 16+ safe) rendering last 7 days Income vs Expense.
 */
class CashflowChartView(
    context: Context,
    private val days: List<DayCashflow>
) : View(context) {
    private val incomePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = UiColors.EMERALD }
    private val expensePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = UiColors.RED }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = UiColors.BORDER
        strokeWidth = 1f
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = UiColors.TEXT_MUTED
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10f, resources.displayMetrics)
        textAlign = Paint.Align.CENTER
        typeface = AppFonts.mono
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = UiColors.TEXT_SECONDARY
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 9f, resources.displayMetrics)
        textAlign = Paint.Align.LEFT
        typeface = AppFonts.mono
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = context.dp(150)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (days.isEmpty()) return
        val maxVal = days.maxOf { maxOf(it.income, it.expense) }.coerceAtLeast(100.0)
        val topPad = context.dp(18).toFloat()
        val bottomPad = context.dp(24).toFloat()
        val chartH = (height - topPad - bottomPad).coerceAtLeast(20f)
        val baseline = topPad + chartH

        // Grid lines
        canvas.drawLine(0f, topPad, width.toFloat(), topPad, gridPaint)
        canvas.drawLine(0f, topPad + chartH / 2f, width.toFloat(), topPad + chartH / 2f, gridPaint)
        canvas.drawLine(0f, baseline, width.toFloat(), baseline, gridPaint)
        canvas.drawText(FormatUtil.formatCompact(maxVal), 2f, topPad - 4f, valuePaint)

        val slotW = width.toFloat() / days.size.toFloat()
        val barW = (slotW * 0.28f).coerceAtLeast(6f)
        val gap = (slotW * 0.06f).coerceAtLeast(2f)
        val r = context.dp(3).toFloat()

        days.forEachIndexed { idx, d ->
            val cx = slotW * idx + slotW / 2f
            val incH = ((d.income / maxVal) * chartH).toFloat().coerceAtLeast(if (d.income > 0) 4f else 0f)
            val expH = ((d.expense / maxVal) * chartH).toFloat().coerceAtLeast(if (d.expense > 0) 4f else 0f)

            if (incH > 0) {
                val rect = RectF(cx - gap / 2f - barW, baseline - incH, cx - gap / 2f, baseline)
                canvas.drawRoundRect(rect, r, r, incomePaint)
            }
            if (expH > 0) {
                val rect = RectF(cx + gap / 2f, baseline - expH, cx + gap / 2f + barW, baseline)
                canvas.drawRoundRect(rect, r, r, expensePaint)
            }
            canvas.drawText(d.label, cx, height - context.dp(6).toFloat(), labelPaint)
        }
    }
}
