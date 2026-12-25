package com.asfi.telecom.admin.ui

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.asfi.telecom.admin.AppFonts
import com.asfi.telecom.admin.model.FormatUtil
import com.asfi.telecom.admin.util.I18n
import java.net.URLEncoder

object UiColors {
    var isDark: Boolean = false
        private set

    var NAVY: Int = Color.parseColor("#0B1F3A"); private set
    var NAVY_DEEP: Int = Color.parseColor("#071529"); private set
    var NAVY_SURFACE: Int = Color.parseColor("#163156"); private set
    var NAVY_SOFT: Int = Color.parseColor("#EBF1F8"); private set
    var BTN_PRIMARY_BG: Int = Color.parseColor("#0B1F3A"); private set
    var BTN_PRIMARY_FG: Int = Color.parseColor("#FFFFFF"); private set
    var GOLD: Int = Color.parseColor("#EAB308"); private set
    var GOLD_DARK: Int = Color.parseColor("#B45309"); private set
    var GOLD_SOFT: Int = Color.parseColor("#FEF3C7"); private set
    var GOLD_FG: Int = Color.parseColor("#0B1F3A"); private set
    var CANVAS: Int = Color.parseColor("#F4F6FA"); private set
    var WHITE: Int = Color.parseColor("#FFFFFF"); private set
    var MUTED_BG: Int = Color.parseColor("#EEF2F6"); private set
    var BORDER: Int = Color.parseColor("#E2E8F0"); private set
    var BORDER_STRONG: Int = Color.parseColor("#CBD5E1"); private set
    var TEXT_PRIMARY: Int = Color.parseColor("#0F172A"); private set
    var TEXT_SECONDARY: Int = Color.parseColor("#475569"); private set
    var TEXT_MUTED: Int = Color.parseColor("#64748B"); private set
    var EMERALD: Int = Color.parseColor("#059669"); private set
    var EMERALD_SOFT: Int = Color.parseColor("#D1FAE5"); private set
    var EMERALD_BG: Int = Color.parseColor("#ECFDF5"); private set
    var RED: Int = Color.parseColor("#DC2626"); private set
    var RED_SOFT: Int = Color.parseColor("#FEE2E2"); private set
    var RED_BG: Int = Color.parseColor("#FEF2F2"); private set
    var ORANGE: Int = Color.parseColor("#EA580C"); private set
    var ORANGE_SOFT: Int = Color.parseColor("#FFEDD5"); private set
    var AMBER: Int = Color.parseColor("#D97706"); private set
    var AMBER_SOFT: Int = Color.parseColor("#FEF3C7"); private set
    var BLUE: Int = Color.parseColor("#2563EB"); private set
    var BLUE_SOFT: Int = Color.parseColor("#DBEAFE"); private set
    var SLATE_SOFT: Int = Color.parseColor("#F1F5F9"); private set

    fun resolveDarkMode(context: Context, mode: String): Boolean {
        return when (mode) {
            "dark" -> true
            "light" -> false
            "system" -> {
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    val night = context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
                    night == android.content.res.Configuration.UI_MODE_NIGHT_YES
                } else false
            }
            else -> false
        }
    }

    fun applyTheme(dark: Boolean) {
        isDark = dark
        if (dark) {
            NAVY = Color.parseColor("#E2E8F0")
            NAVY_DEEP = Color.parseColor("#040914")
            NAVY_SURFACE = Color.parseColor("#102442")
            NAVY_SOFT = Color.parseColor("#172B47")
            BTN_PRIMARY_BG = Color.parseColor("#1E3A63")
            BTN_PRIMARY_FG = Color.parseColor("#FFFFFF")
            GOLD = Color.parseColor("#FACC15")
            GOLD_DARK = Color.parseColor("#EAB308")
            GOLD_SOFT = Color.parseColor("#3B2F0B")
            GOLD_FG = Color.parseColor("#0B1F3A")
            CANVAS = Color.parseColor("#060D1A")
            WHITE = Color.parseColor("#0F1B2E")
            MUTED_BG = Color.parseColor("#16253E")
            BORDER = Color.parseColor("#1F3352")
            BORDER_STRONG = Color.parseColor("#334E75")
            TEXT_PRIMARY = Color.parseColor("#F1F5F9")
            TEXT_SECONDARY = Color.parseColor("#CBD5E1")
            TEXT_MUTED = Color.parseColor("#94A3B8")
            EMERALD = Color.parseColor("#34D399")
            EMERALD_SOFT = Color.parseColor("#0A3327")
            EMERALD_BG = Color.parseColor("#08261D")
            RED = Color.parseColor("#F87171")
            RED_SOFT = Color.parseColor("#42171B")
            RED_BG = Color.parseColor("#2E1115")
            ORANGE = Color.parseColor("#FB923C")
            ORANGE_SOFT = Color.parseColor("#3D1F0D")
            AMBER = Color.parseColor("#FBBF24")
            AMBER_SOFT = Color.parseColor("#3B2F0B")
            BLUE = Color.parseColor("#60A5FA")
            BLUE_SOFT = Color.parseColor("#132B4F")
            SLATE_SOFT = Color.parseColor("#182740")
        } else {
            NAVY = Color.parseColor("#0B1F3A")
            NAVY_DEEP = Color.parseColor("#071529")
            NAVY_SURFACE = Color.parseColor("#163156")
            NAVY_SOFT = Color.parseColor("#EBF1F8")
            BTN_PRIMARY_BG = Color.parseColor("#0B1F3A")
            BTN_PRIMARY_FG = Color.parseColor("#FFFFFF")
            GOLD = Color.parseColor("#EAB308")
            GOLD_DARK = Color.parseColor("#B45309")
            GOLD_SOFT = Color.parseColor("#FEF3C7")
            GOLD_FG = Color.parseColor("#0B1F3A")
            CANVAS = Color.parseColor("#F4F6FA")
            WHITE = Color.parseColor("#FFFFFF")
            MUTED_BG = Color.parseColor("#EEF2F6")
            BORDER = Color.parseColor("#E2E8F0")
            BORDER_STRONG = Color.parseColor("#CBD5E1")
            TEXT_PRIMARY = Color.parseColor("#0F172A")
            TEXT_SECONDARY = Color.parseColor("#475569")
            TEXT_MUTED = Color.parseColor("#64748B")
            EMERALD = Color.parseColor("#059669")
            EMERALD_SOFT = Color.parseColor("#D1FAE5")
            EMERALD_BG = Color.parseColor("#ECFDF5")
            RED = Color.parseColor("#DC2626")
            RED_SOFT = Color.parseColor("#FEE2E2")
            RED_BG = Color.parseColor("#FEF2F2")
            ORANGE = Color.parseColor("#EA580C")
            ORANGE_SOFT = Color.parseColor("#FFEDD5")
            AMBER = Color.parseColor("#D97706")
            AMBER_SOFT = Color.parseColor("#FEF3C7")
            BLUE = Color.parseColor("#2563EB")
            BLUE_SOFT = Color.parseColor("#DBEAFE")
            SLATE_SOFT = Color.parseColor("#F1F5F9")
        }
    }
}

fun Context.dp(value: Int): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

fun roundedBg(
    context: Context,
    fill: Int,
    stroke: Int = 0,
    strokeDp: Int = 1,
    radiusDp: Int = 12
): GradientDrawable {
    return GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(fill)
        cornerRadius = context.dp(radiusDp).toFloat()
        if (stroke != 0) {
            setStroke(context.dp(strokeDp), stroke)
        }
    }
}

fun gradientBg(
    context: Context,
    topColor: Int,
    bottomColor: Int,
    radiusDp: Int = 0
): GradientDrawable {
    return GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(topColor, bottomColor)
    ).apply {
        shape = GradientDrawable.RECTANGLE
        if (radiusDp > 0) cornerRadius = context.dp(radiusDp).toFloat()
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

    fun card(
        context: Context,
        padDp: Int = 14,
        bgColor: Int = UiColors.WHITE,
        borderColor: Int = UiColors.BORDER,
        radiusDp: Int = 16,
        bottomMarginDp: Int = 10
    ): LinearLayout = vBox(context, padDp).apply {
        setCompatBackground(roundedBg(context, bgColor, borderColor, 1, radiusDp))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = context.dp(bottomMarginDp)
        }
    }

    fun heroCard(context: Context, padDp: Int = 16, bottomMarginDp: Int = 12): LinearLayout =
        vBox(context, padDp).apply {
            setCompatBackground(gradientBg(context, UiColors.NAVY_DEEP, UiColors.NAVY_SURFACE, 18))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = context.dp(bottomMarginDp)
            }
        }

    fun text(
        context: Context,
        str: String,
        sizeSp: Float = 13f,
        color: Int = UiColors.TEXT_PRIMARY,
        bold: Boolean = false,
        mono: Boolean = false,
        lang: String = "en",
        maxLines: Int = 0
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
        if (maxLines > 0) {
            this.maxLines = maxLines
            ellipsize = TextUtils.TruncateAt.END
        }
    }

    fun sectionTitle(context: Context, str: String, lang: String = "en", actionLabel: String? = null, onAction: (() -> Unit)? = null): LinearLayout {
        val row = hBox(context)
        row.addView(
            text(context, str, 14f, UiColors.NAVY, bold = true, lang = lang),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        if (!actionLabel.isNullOrEmpty() && onAction != null) {
            val act = text(context, actionLabel, 12f, UiColors.BLUE, bold = true, lang = lang).apply {
                setPadding(context.dp(10), context.dp(8), context.dp(4), context.dp(8))
                minHeight = context.dp(40)
                gravity = Gravity.CENTER
                isClickable = true
                setOnClickListener { onAction() }
            }
            row.addView(act)
        }
        return row
    }

    fun badge(
        context: Context,
        str: String,
        bgColor: Int,
        textColor: Int,
        mono: Boolean = false,
        radiusDp: Int = 20
    ): TextView = text(context, str, 10.5f, textColor, bold = true, mono = mono).apply {
        setCompatBackground(roundedBg(context, bgColor, 0, 0, radiusDp))
        setPadding(context.dp(8), context.dp(3), context.dp(8), context.dp(3))
        gravity = Gravity.CENTER
        maxLines = 1
    }

    fun safeButton(
        context: Context,
        label: String,
        bgColor: Int,
        textColor: Int,
        borderColor: Int = 0,
        minHeightDp: Int = 48,
        sizeSp: Float = 13f,
        radiusDp: Int = 12,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        text = label
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(textColor)
        typeface = AppFonts.display
        paint.isFakeBoldText = true
        setCompatBackground(roundedBg(context, bgColor, borderColor, 1, radiusDp))
        minHeight = context.dp(minHeightDp)
        minWidth = context.dp(48)
        setPadding(context.dp(12), context.dp(8), context.dp(12), context.dp(8))
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    fun goldBtn(context: Context, label: String, minHeightDp: Int = 48, onClick: () -> Unit): TextView =
        safeButton(context, label, UiColors.GOLD, UiColors.GOLD_FG, minHeightDp = minHeightDp, onClick = onClick)

    fun navyBtn(context: Context, label: String, minHeightDp: Int = 48, onClick: () -> Unit): TextView =
        safeButton(context, label, UiColors.BTN_PRIMARY_BG, UiColors.BTN_PRIMARY_FG, minHeightDp = minHeightDp, onClick = onClick)

    fun softBtn(context: Context, label: String, bgColor: Int, textColor: Int, minHeightDp: Int = 44, onClick: () -> Unit): TextView =
        safeButton(context, label, bgColor, textColor, 0, minHeightDp = minHeightDp, sizeSp = 12f, radiusDp = 10, onClick = onClick)

    fun outlineBtn(context: Context, label: String, minHeightDp: Int = 48, onClick: () -> Unit): TextView =
        safeButton(context, label, UiColors.WHITE, UiColors.TEXT_PRIMARY, UiColors.BORDER_STRONG, minHeightDp = minHeightDp, onClick = onClick)

    fun dangerBtn(context: Context, label: String, onClick: () -> Unit): TextView =
        safeButton(context, label, UiColors.RED_BG, UiColors.RED, UiColors.RED_SOFT, minHeightDp = 48, sizeSp = 12f, radiusDp = 10, onClick = onClick)

    fun chip(context: Context, label: String, active: Boolean, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(if (active) UiColors.BTN_PRIMARY_FG else UiColors.TEXT_SECONDARY)
            typeface = AppFonts.display
            paint.isFakeBoldText = active
            setCompatBackground(
                roundedBg(
                    context,
                    if (active) UiColors.BTN_PRIMARY_BG else UiColors.WHITE,
                    if (active) UiColors.BTN_PRIMARY_BG else UiColors.BORDER,
                    1,
                    20
                )
            )
            minHeight = context.dp(40)
            setPadding(context.dp(13), context.dp(6), context.dp(13), context.dp(6))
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
        setCompatBackground(roundedBg(context, UiColors.MUTED_BG, UiColors.BORDER, 1, 12))
        setPadding(context.dp(12), context.dp(10), context.dp(12), context.dp(10))
        minHeight = context.dp(48)
        setSingleLine(inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE == 0)
    }

    fun fieldLabel(context: Context, str: String, lang: String = "en"): TextView =
        text(context, str, 11.5f, UiColors.TEXT_SECONDARY, bold = true, lang = lang).apply {
            setPadding(context.dp(2), context.dp(8), 0, context.dp(4))
        }

    fun divider(context: Context, marginDp: Int = 8): View = View(context).apply {
        setBackgroundColor(UiColors.BORDER)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            context.dp(1)
        ).apply {
            topMargin = context.dp(marginDp)
            bottomMargin = context.dp(marginDp)
        }
    }

    fun kpiCard(
        context: Context,
        title: String,
        value: String,
        valueColor: Int = UiColors.NAVY,
        bgColor: Int = UiColors.WHITE,
        titleColor: Int = UiColors.TEXT_MUTED,
        borderColor: Int = UiColors.BORDER,
        subText: String = ""
    ): LinearLayout = vBox(context, 13).apply {
        setCompatBackground(roundedBg(context, bgColor, borderColor, 1, 14))
        addView(text(context, title, 11f, titleColor, bold = true, maxLines = 1))
        addSpace(context, 4)
        addView(text(context, value, 18f, valueColor, bold = true, mono = true, maxLines = 1))
        if (subText.isNotEmpty()) {
            addSpace(context, 2)
            addView(text(context, subText, 10f, titleColor, maxLines = 1))
        }
    }

    fun emptyState(context: Context, message: String, lang: String, iconKind: String = "box"): LinearLayout =
        vBox(context, 22).apply {
            gravity = Gravity.CENTER
            setCompatBackground(roundedBg(context, UiColors.WHITE, UiColors.BORDER, 1, 16))
            addView(AppIconView(context, iconKind, UiColors.BORDER_STRONG).apply {
                layoutParams = LinearLayout.LayoutParams(context.dp(36), context.dp(36))
            })
            addSpace(context, 8)
            addView(text(context, message, 13f, UiColors.TEXT_MUTED, lang = lang).apply {
                gravity = Gravity.CENTER
            })
        }

    fun stockProgressBar(context: Context, stock: Int, targetMax: Int = 30): View {
        val barColor = when {
            stock <= 0 -> UiColors.RED
            stock <= 5 -> UiColors.ORANGE
            stock <= 10 -> UiColors.AMBER
            else -> UiColors.EMERALD
        }
        val ratio = (stock.toFloat() / targetMax.toFloat()).coerceIn(0f, 1f)
        return object : View(context) {
            private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = UiColors.MUTED_BG }
            private val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = barColor }
            override fun onMeasure(wSpec: Int, hSpec: Int) {
                setMeasuredDimension(MeasureSpec.getSize(wSpec), context.dp(6))
            }
            override fun onDraw(canvas: Canvas) {
                val r = height / 2f
                canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), r, r, bgPaint)
                if (ratio > 0f) {
                    val fw = (width * ratio).coerceAtLeast(height.toFloat())
                    canvas.drawRoundRect(RectF(0f, 0f, fw, height.toFloat()), r, r, fgPaint)
                }
            }
        }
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
        showThemedDialog(
            context = context,
            title = I18n.pick(lang, "Delete?", "মুছে ফেলবেন?"),
            message = I18n.pick(lang, "Remove \"$itemName\"?", "\"$itemName\" মুছে ফেলতে চান?"),
            positiveLabel = I18n.pick(lang, "Delete", "মুছুন"),
            negativeLabel = I18n.pick(lang, "Cancel", "বাতিল"),
            dangerPositive = true,
            lang = lang,
            onPositive = onConfirm
        )
    }

    /**
     * Branded, dark-mode-safe Dialog using bundled fonts (prevents stylized system theme fonts).
     */
    fun showThemedDialog(
        context: Context,
        title: String,
        message: String? = null,
        bodyView: View? = null,
        positiveLabel: String? = null,
        negativeLabel: String? = null,
        neutralLabel: String? = null,
        dangerPositive: Boolean = false,
        cancelable: Boolean = true,
        lang: String = "en",
        onPositive: (() -> Unit)? = null,
        onNegative: (() -> Unit)? = null,
        onNeutral: (() -> Unit)? = null
    ): android.app.Dialog {
        val dlg = android.app.Dialog(context)
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        dlg.setCancelable(cancelable)

        val shell = vBox(context, 18).apply {
            setCompatBackground(roundedBg(context, UiColors.WHITE, UiColors.BORDER_STRONG, 1, 18))
        }
        shell.addView(text(context, title, 16.5f, UiColors.NAVY, bold = true, lang = lang))
        if (!message.isNullOrEmpty()) {
            shell.addSpace(context, 8)
            shell.addView(text(context, message, 13f, UiColors.TEXT_SECONDARY, lang = lang))
        }
        if (bodyView != null) {
            shell.addSpace(context, 10)
            shell.addView(bodyView)
        }

        if (positiveLabel != null || negativeLabel != null || neutralLabel != null) {
            shell.addSpace(context, 14)
            val btnRow = hBox(context, Gravity.END or Gravity.CENTER_VERTICAL)
            if (neutralLabel != null) {
                btnRow.addView(
                    safeButton(context, neutralLabel, UiColors.MUTED_BG, UiColors.TEXT_SECONDARY, 0, minHeightDp = 42, sizeSp = 12f, radiusDp = 10) {
                        dlg.dismiss()
                        onNeutral?.invoke()
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        rightMargin = context.dp(6)
                    }
                )
            }
            if (negativeLabel != null) {
                btnRow.addView(
                    safeButton(context, negativeLabel, UiColors.WHITE, UiColors.TEXT_PRIMARY, UiColors.BORDER_STRONG, minHeightDp = 42, sizeSp = 12f, radiusDp = 10) {
                        dlg.dismiss()
                        onNegative?.invoke()
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        rightMargin = if (positiveLabel != null) context.dp(6) else 0
                    }
                )
            }
            if (positiveLabel != null) {
                val pBg = if (dangerPositive) UiColors.RED else UiColors.GOLD
                val pFg = if (dangerPositive) android.graphics.Color.WHITE else UiColors.GOLD_FG
                btnRow.addView(
                    safeButton(context, positiveLabel, pBg, pFg, 0, minHeightDp = 42, sizeSp = 12f, radiusDp = 10) {
                        dlg.dismiss()
                        onPositive?.invoke()
                    }
                )
            }
            shell.addView(btnRow)
        }

        val outer = android.widget.FrameLayout(context).apply {
            setPadding(context.dp(18), context.dp(18), context.dp(18), context.dp(18))
            addView(shell, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        dlg.setContentView(outer)
        dlg.window?.apply {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            val dm = context.resources.displayMetrics
            val maxW = minOf((dm.widthPixels * 0.94f).toInt(), context.dp(520))
            setLayout(maxW, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        dlg.show()
        return dlg
    }
}

/**
 * Vector-sharp Canvas icon pack guaranteeing zero missing-glyph boxes on Android 4.1.2 (API 16+).
 * Kinds: home, box, bag, wallet, more, barcode, sync, plus, sort, tag, wrench, phone, cash, gift, users, chart, close, check
 */
class AppIconView(
    context: Context,
    private val kind: String,
    private var iconColor: Int,
    private val accentColor: Int = UiColors.GOLD
) : View(context) {
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = iconColor
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = iconColor
        style = Paint.Style.FILL
    }
    private val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()

    fun setColor(color: Int) {
        iconColor = color
        stroke.color = color
        fill.color = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val s = minOf(w, h)
        if (s <= 0f) return
        val ox = (w - s) / 2f
        val oy = (h - s) / 2f
        stroke.strokeWidth = (s * 0.085f).coerceAtLeast(2f)
        accent.strokeWidth = (s * 0.09f).coerceAtLeast(2f)
        path.reset()

        when (kind) {
            "home" -> {
                path.moveTo(ox + s * 0.16f, oy + s * 0.48f)
                path.lineTo(ox + s * 0.50f, oy + s * 0.18f)
                path.lineTo(ox + s * 0.84f, oy + s * 0.48f)
                canvas.drawPath(path, stroke)
                path.reset()
                path.moveTo(ox + s * 0.26f, oy + s * 0.46f)
                path.lineTo(ox + s * 0.26f, oy + s * 0.82f)
                path.lineTo(ox + s * 0.74f, oy + s * 0.82f)
                path.lineTo(ox + s * 0.74f, oy + s * 0.46f)
                canvas.drawPath(path, stroke)
                canvas.drawRect(ox + s * 0.43f, oy + s * 0.58f, ox + s * 0.57f, oy + s * 0.82f, stroke)
            }
            "box" -> {
                // Cube / Inventory box
                val r = RectF(ox + s * 0.18f, oy + s * 0.28f, ox + s * 0.82f, oy + s * 0.82f)
                canvas.drawRoundRect(r, s * 0.08f, s * 0.08f, stroke)
                canvas.drawLine(ox + s * 0.18f, oy + s * 0.45f, ox + s * 0.82f, oy + s * 0.45f, stroke)
                canvas.drawLine(ox + s * 0.24f, oy + s * 0.28f, ox + s * 0.34f, oy + s * 0.16f, stroke)
                canvas.drawLine(ox + s * 0.76f, oy + s * 0.28f, ox + s * 0.66f, oy + s * 0.16f, stroke)
                canvas.drawLine(ox + s * 0.34f, oy + s * 0.16f, ox + s * 0.66f, oy + s * 0.16f, stroke)
                canvas.drawLine(ox + s * 0.41f, oy + s * 0.60f, ox + s * 0.59f, oy + s * 0.60f, stroke)
            }
            "bag" -> {
                val r = RectF(ox + s * 0.20f, oy + s * 0.34f, ox + s * 0.80f, oy + s * 0.84f)
                canvas.drawRoundRect(r, s * 0.10f, s * 0.10f, stroke)
                val handle = RectF(ox + s * 0.34f, oy + s * 0.16f, ox + s * 0.66f, oy + s * 0.48f)
                canvas.drawArc(handle, 180f, 180f, false, stroke)
                canvas.drawCircle(ox + s * 0.38f, oy + s * 0.52f, s * 0.04f, fill)
                canvas.drawCircle(ox + s * 0.62f, oy + s * 0.52f, s * 0.04f, fill)
            }
            "wallet" -> {
                val r = RectF(ox + s * 0.16f, oy + s * 0.26f, ox + s * 0.84f, oy + s * 0.78f)
                canvas.drawRoundRect(r, s * 0.10f, s * 0.10f, stroke)
                canvas.drawLine(ox + s * 0.16f, oy + s * 0.42f, ox + s * 0.84f, oy + s * 0.42f, stroke)
                canvas.drawCircle(ox + s * 0.66f, oy + s * 0.60f, s * 0.06f, fill)
            }
            "more" -> {
                val d = s * 0.14f
                val gap = s * 0.24f
                canvas.drawRoundRect(RectF(ox + s * 0.18f, oy + s * 0.18f, ox + s * 0.18f + gap, oy + s * 0.18f + gap), d * 0.4f, d * 0.4f, stroke)
                canvas.drawRoundRect(RectF(ox + s * 0.58f, oy + s * 0.18f, ox + s * 0.58f + gap, oy + s * 0.18f + gap), d * 0.4f, d * 0.4f, stroke)
                canvas.drawRoundRect(RectF(ox + s * 0.18f, oy + s * 0.58f, ox + s * 0.18f + gap, oy + s * 0.58f + gap), d * 0.4f, d * 0.4f, stroke)
                canvas.drawRoundRect(RectF(ox + s * 0.58f, oy + s * 0.58f, ox + s * 0.58f + gap, oy + s * 0.58f + gap), d * 0.4f, d * 0.4f, stroke)
            }
            "barcode" -> {
                val top = oy + s * 0.22f
                val bot = oy + s * 0.78f
                val xs = floatArrayOf(0.16f, 0.28f, 0.40f, 0.55f, 0.66f, 0.80f)
                val ws = floatArrayOf(0.06f, 0.04f, 0.08f, 0.04f, 0.07f, 0.05f)
                for (i in xs.indices) {
                    canvas.drawRect(ox + s * xs[i], top, ox + s * (xs[i] + ws[i]), bot, fill)
                }
                canvas.drawLine(ox + s * 0.10f, oy + s * 0.50f, ox + s * 0.90f, oy + s * 0.50f, accent)
            }
            "sync" -> {
                val oval = RectF(ox + s * 0.20f, oy + s * 0.20f, ox + s * 0.80f, oy + s * 0.80f)
                canvas.drawArc(oval, -50f, 150f, false, stroke)
                canvas.drawArc(oval, 130f, 150f, false, stroke)
                canvas.drawLine(ox + s * 0.68f, oy + s * 0.22f, ox + s * 0.76f, oy + s * 0.36f, stroke)
                canvas.drawLine(ox + s * 0.60f, oy + s * 0.34f, ox + s * 0.76f, oy + s * 0.36f, stroke)
                canvas.drawLine(ox + s * 0.32f, oy + s * 0.78f, ox + s * 0.24f, oy + s * 0.64f, stroke)
                canvas.drawLine(ox + s * 0.40f, oy + s * 0.66f, ox + s * 0.24f, oy + s * 0.64f, stroke)
            }
            "sort" -> {
                canvas.drawLine(ox + s * 0.18f, oy + s * 0.30f, ox + s * 0.82f, oy + s * 0.30f, stroke)
                canvas.drawLine(ox + s * 0.28f, oy + s * 0.52f, ox + s * 0.72f, oy + s * 0.52f, stroke)
                canvas.drawLine(ox + s * 0.38f, oy + s * 0.74f, ox + s * 0.62f, oy + s * 0.74f, stroke)
            }
            "plus" -> {
                canvas.drawLine(ox + s * 0.50f, oy + s * 0.22f, ox + s * 0.50f, oy + s * 0.78f, stroke)
                canvas.drawLine(ox + s * 0.22f, oy + s * 0.50f, ox + s * 0.78f, oy + s * 0.50f, stroke)
            }
            "chart" -> {
                canvas.drawLine(ox + s * 0.18f, oy + s * 0.80f, ox + s * 0.84f, oy + s * 0.80f, stroke)
                canvas.drawRect(ox + s * 0.24f, oy + s * 0.50f, ox + s * 0.38f, oy + s * 0.80f, fill)
                canvas.drawRect(ox + s * 0.46f, oy + s * 0.26f, ox + s * 0.60f, oy + s * 0.80f, fill)
                canvas.drawRect(ox + s * 0.68f, oy + s * 0.40f, ox + s * 0.82f, oy + s * 0.80f, fill)
            }
            "tag" -> {
                path.moveTo(ox + s * 0.22f, oy + s * 0.22f)
                path.lineTo(ox + s * 0.52f, oy + s * 0.22f)
                path.lineTo(ox + s * 0.80f, oy + s * 0.50f)
                path.lineTo(ox + s * 0.50f, oy + s * 0.80f)
                path.lineTo(ox + s * 0.22f, oy + s * 0.52f)
                path.close()
                canvas.drawPath(path, stroke)
                canvas.drawCircle(ox + s * 0.38f, oy + s * 0.38f, s * 0.05f, fill)
            }
            "wrench" -> {
                canvas.drawLine(ox + s * 0.26f, oy + s * 0.74f, ox + s * 0.66f, oy + s * 0.34f, stroke)
                canvas.drawCircle(ox + s * 0.70f, oy + s * 0.30f, s * 0.13f, stroke)
            }
            "phone" -> {
                canvas.drawRoundRect(RectF(ox + s * 0.28f, oy + s * 0.14f, ox + s * 0.72f, oy + s * 0.86f), s * 0.09f, s * 0.09f, stroke)
                canvas.drawCircle(ox + s * 0.50f, oy + s * 0.72f, s * 0.045f, fill)
            }
            "cash" -> {
                canvas.drawRoundRect(RectF(ox + s * 0.14f, oy + s * 0.28f, ox + s * 0.86f, oy + s * 0.72f), s * 0.08f, s * 0.08f, stroke)
                canvas.drawCircle(ox + s * 0.50f, oy + s * 0.50f, s * 0.12f, stroke)
            }
            "users" -> {
                canvas.drawCircle(ox + s * 0.50f, oy + s * 0.34f, s * 0.14f, stroke)
                val arc = RectF(ox + s * 0.22f, oy + s * 0.52f, ox + s * 0.78f, oy + s * 0.96f)
                canvas.drawArc(arc, 180f, 180f, false, stroke)
            }
            "lock" -> {
                val body = RectF(ox + s * 0.22f, oy + s * 0.44f, ox + s * 0.78f, oy + s * 0.84f)
                canvas.drawRoundRect(body, s * 0.08f, s * 0.08f, stroke)
                val shackle = RectF(ox + s * 0.32f, oy + s * 0.18f, ox + s * 0.68f, oy + s * 0.58f)
                canvas.drawArc(shackle, 180f, 180f, false, stroke)
                canvas.drawCircle(ox + s * 0.50f, oy + s * 0.64f, s * 0.06f, fill)
            }
            "moon" -> {
                val outer = RectF(ox + s * 0.20f, oy + s * 0.20f, ox + s * 0.80f, oy + s * 0.80f)
                canvas.drawArc(outer, 40f, 240f, false, stroke)
                val inner = RectF(ox + s * 0.36f, oy + s * 0.22f, ox + s * 0.82f, oy + s * 0.68f)
                canvas.drawArc(inner, 100f, 160f, false, stroke)
            }
            "sun" -> {
                canvas.drawCircle(ox + s * 0.50f, oy + s * 0.50f, s * 0.18f, stroke)
                val angles = floatArrayOf(0f, 45f, 90f, 135f, 180f, 225f, 270f, 315f)
                for (ang in angles) {
                    val rad = Math.toRadians(ang.toDouble())
                    val x1 = ox + s * (0.50f + 0.28f * kotlin.math.cos(rad).toFloat())
                    val y1 = oy + s * (0.50f + 0.28f * kotlin.math.sin(rad).toFloat())
                    val x2 = ox + s * (0.50f + 0.38f * kotlin.math.cos(rad).toFloat())
                    val y2 = oy + s * (0.50f + 0.38f * kotlin.math.sin(rad).toFloat())
                    canvas.drawLine(x1, y1, x2, y2, stroke)
                }
            }
            "pdf" -> {
                val doc = RectF(ox + s * 0.22f, oy + s * 0.14f, ox + s * 0.78f, oy + s * 0.86f)
                canvas.drawRoundRect(doc, s * 0.08f, s * 0.08f, stroke)
                canvas.drawLine(ox + s * 0.33f, oy + s * 0.40f, ox + s * 0.67f, oy + s * 0.40f, accent)
                canvas.drawLine(ox + s * 0.33f, oy + s * 0.54f, ox + s * 0.67f, oy + s * 0.54f, stroke)
                canvas.drawLine(ox + s * 0.33f, oy + s * 0.68f, ox + s * 0.56f, oy + s * 0.68f, stroke)
            }
            "backup" -> {
                val base = RectF(ox + s * 0.18f, oy + s * 0.56f, ox + s * 0.82f, oy + s * 0.82f)
                canvas.drawRoundRect(base, s * 0.08f, s * 0.08f, stroke)
                canvas.drawLine(ox + s * 0.50f, oy + s * 0.18f, ox + s * 0.50f, oy + s * 0.60f, stroke)
                canvas.drawLine(ox + s * 0.36f, oy + s * 0.46f, ox + s * 0.50f, oy + s * 0.62f, stroke)
                canvas.drawLine(ox + s * 0.64f, oy + s * 0.46f, ox + s * 0.50f, oy + s * 0.62f, stroke)
            }
            "shield" -> {
                path.moveTo(ox + s * 0.50f, oy + s * 0.14f)
                path.lineTo(ox + s * 0.80f, oy + s * 0.28f)
                path.lineTo(ox + s * 0.74f, oy + s * 0.62f)
                path.lineTo(ox + s * 0.50f, oy + s * 0.86f)
                path.lineTo(ox + s * 0.26f, oy + s * 0.62f)
                path.lineTo(ox + s * 0.20f, oy + s * 0.28f)
                path.close()
                canvas.drawPath(path, stroke)
                canvas.drawLine(ox + s * 0.38f, oy + s * 0.50f, ox + s * 0.47f, oy + s * 0.60f, accent)
                canvas.drawLine(ox + s * 0.47f, oy + s * 0.60f, ox + s * 0.64f, oy + s * 0.40f, accent)
            }
            "person" -> {
                canvas.drawCircle(ox + s * 0.50f, oy + s * 0.33f, s * 0.15f, stroke)
                val arc = RectF(ox + s * 0.20f, oy + s * 0.56f, ox + s * 0.80f, oy + s * 0.96f)
                canvas.drawArc(arc, 180f, 180f, false, stroke)
            }
            "call" -> {
                val r = RectF(ox + s * 0.20f, oy + s * 0.20f, ox + s * 0.80f, oy + s * 0.80f)
                canvas.drawArc(r, 110f, 140f, false, stroke)
                canvas.drawCircle(ox + s * 0.36f, oy + s * 0.28f, s * 0.06f, fill)
                canvas.drawCircle(ox + s * 0.36f, oy + s * 0.72f, s * 0.06f, fill)
            }
            else -> {
                canvas.drawCircle(ox + s * 0.50f, oy + s * 0.50f, s * 0.28f, stroke)
            }
        }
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
        val h = context.dp(156)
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

        canvas.drawLine(0f, topPad, width.toFloat(), topPad, gridPaint)
        canvas.drawLine(0f, topPad + chartH / 2f, width.toFloat(), topPad + chartH / 2f, gridPaint)
        canvas.drawLine(0f, baseline, width.toFloat(), baseline, gridPaint)
        canvas.drawText(FormatUtil.formatCompact(maxVal), 2f, topPad - 4f, valuePaint)

        val slotW = width.toFloat() / days.size.toFloat()
        val barW = (slotW * 0.28f).coerceAtLeast(6f)
        val gap = (slotW * 0.06f).coerceAtLeast(2f)
        val r = context.dp(4).toFloat()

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
