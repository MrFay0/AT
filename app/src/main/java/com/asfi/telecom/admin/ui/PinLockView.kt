package com.asfi.telecom.admin.ui

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.asfi.telecom.admin.AppFonts
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.util.I18n
import com.asfi.telecom.admin.util.PinManager

/**
 * Full-screen branded PIN lock & first-time dual-role setup gate.
 * Compatible with Portrait Phones, Landscape Phones, and Tablets (API 16+).
 */
class PinLockView(
    private val context: Context,
    private val prefs: SessionPrefs,
    private val onUnlocked: (role: String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var entered = ""
    private var errorMsg = ""
    private var setupStep = 0 // 0=create staff (shop owner), 1=confirm staff, 2=create master (dev), 3=confirm master
    private var tempStaffPin = ""
    private var tempOwnerPin = ""

    private lateinit var dotsRow: LinearLayout
    private lateinit var msgTv: TextView
    private lateinit var titleTv: TextView
    private lateinit var subtitleTv: TextView
    private lateinit var submitBtn: TextView
    private var lockoutTick: Runnable? = null

    fun build(): View {
        val lang = prefs.lang
        PinManager.ensureDefaultPin(prefs)
        val isSetup = false

        val root = FrameLayout(context).apply {
            setCompatBackground(gradientBg(context, UiColors.NAVY_DEEP, UiColors.NAVY_SURFACE, 0))
        }

        val card = UiKit.vBox(context, 22).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setCompatBackground(roundedBg(context, UiColors.WHITE, UiColors.BORDER_STRONG, 1, 22))
        }

        // Icon badge
        val shieldWrap = FrameLayout(context).apply {
            setCompatBackground(roundedBg(context, UiColors.GOLD_SOFT, UiColors.GOLD, 1, 18))
            layoutParams = LinearLayout.LayoutParams(context.dp(56), context.dp(56)).apply {
                bottomMargin = context.dp(12)
            }
            addView(AppIconView(context, if (isSetup) "shield" else "lock", UiColors.GOLD_FG, UiColors.GOLD_DARK).apply {
                layoutParams = FrameLayout.LayoutParams(context.dp(28), context.dp(28), Gravity.CENTER)
            })
        }
        card.addView(shieldWrap)

        titleTv = UiKit.text(context, "", 19f, UiColors.NAVY, bold = true, lang = lang).apply {
            gravity = Gravity.CENTER
        }
        subtitleTv = UiKit.text(context, "", 12f, UiColors.TEXT_MUTED, lang = lang).apply {
            gravity = Gravity.CENTER
            setPadding(0, context.dp(4), 0, context.dp(14))
        }
        card.addView(titleTv)
        card.addView(subtitleTv)

        dotsRow = UiKit.hBox(context, Gravity.CENTER).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, context.dp(28)).apply {
                bottomMargin = context.dp(8)
            }
        }
        card.addView(dotsRow)

        msgTv = UiKit.text(context, "", 12f, UiColors.RED, bold = true, lang = lang).apply {
            gravity = Gravity.CENTER
            minHeight = context.dp(20)
            setPadding(0, 0, 0, context.dp(10))
        }
        card.addView(msgTv)

        // Numeric Keypad (3x4)
        val keypad = UiKit.vBox(context)
        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("C", "0", "⌫")
        )
        for (r in rows) {
            val rowView = UiKit.hBox(context, Gravity.CENTER).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = context.dp(8)
                }
            }
            for ((idx, key) in r.withIndex()) {
                val isAction = key == "C" || key == "⌫"
                val keyBtn = TextView(context).apply {
                    text = if (key == "⌫") "DEL" else if (key == "C") "CLR" else key
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isAction) 13f else 21f)
                    setTextColor(if (isAction) UiColors.TEXT_SECONDARY else UiColors.NAVY)
                    typeface = if (isAction) AppFonts.display else AppFonts.mono
                    paint.isFakeBoldText = true
                    minimumHeight = context.dp(54)
                    setCompatBackground(roundedBg(context, if (isAction) UiColors.MUTED_BG else UiColors.SLATE_SOFT, UiColors.BORDER, 1, 14))
                    isClickable = true
                    setOnClickListener { handleKey(key, isSetup, lang) }
                }
                rowView.addView(keyBtn, LinearLayout.LayoutParams(0, context.dp(54), 1f).apply {
                    if (idx < 2) rightMargin = context.dp(8)
                })
            }
            keypad.addView(rowView)
        }
        card.addView(keypad)

        submitBtn = UiKit.goldBtn(context, I18n.pick(lang, "Continue", "এগিয়ে যান"), minHeightDp = 48) {
            handleSubmit(isSetup, lang)
        }
        card.addSpace(context, 4)
        card.addView(submitBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val maxCardW = context.dp(360)
        val scroll = ScrollView(context).apply {
            isFillViewport = true
            val wrap = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(context.dp(20), context.dp(28), context.dp(20), context.dp(28))
                addView(card, LinearLayout.LayoutParams(maxCardW.coerceAtMost(context.resources.displayMetrics.widthPixels - context.dp(32)), ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            addView(wrap)
        }
        root.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        refreshTexts(isSetup, lang)
        refreshDots()
        startLockoutMonitorIfNeeded(lang)
        return root
    }

    private fun handleKey(key: String, isSetup: Boolean, lang: String) {
        if (!isSetup && PinManager.remainingLockoutMs(prefs) > 0L) {
            startLockoutMonitorIfNeeded(lang)
            return
        }
        errorMsg = ""
        when (key) {
            "C" -> entered = ""
            "⌫" -> if (entered.isNotEmpty()) entered = entered.dropLast(1)
            else -> if (entered.length < 6) entered += key
        }
        msgTv.text = errorMsg
        refreshDots()
        // Auto-verify at 4 digits only during normal unlock if no ambiguity? Wait: allow 4-6 digits via Unlock button!
    }

    private fun handleSubmit(isSetup: Boolean, lang: String) {
        if (!isSetup) {
            val left = PinManager.remainingLockoutMs(prefs)
            if (left > 0L) {
                startLockoutMonitorIfNeeded(lang)
                return
            }
            if (!PinManager.isValidPinFormat(entered)) {
                errorMsg = I18n.pick(lang, "Enter a 4–6 digit PIN", "৪–৬ সংখ্যার পিন দিন")
                msgTv.text = errorMsg
                return
            }
            val role = PinManager.verifyPin(prefs, entered)
            if (role != null) {
                stopMonitor()
                entered = ""
                onUnlocked(role)
            } else {
                entered = ""
                refreshDots()
                val newLeft = PinManager.remainingLockoutMs(prefs)
                if (newLeft > 0L) {
                    startLockoutMonitorIfNeeded(lang)
                } else {
                    errorMsg = I18n.pick(lang, "Incorrect PIN. Try again.", "ভুল পিন। আবার চেষ্টা করুন।")
                    msgTv.text = errorMsg
                }
            }
            return
        }

        // First-time Dual-Role Setup
        if (!PinManager.isValidPinFormat(entered)) {
            errorMsg = I18n.pick(lang, "Use 4 to 6 digits", "৪ থেকে ৬টি সংখ্যা দিন")
            msgTv.text = errorMsg
            return
        }
        when (setupStep) {
            0 -> {
                tempStaffPin = entered
                entered = ""
                setupStep = 1
            }
            1 -> {
                if (entered != tempStaffPin) {
                    errorMsg = I18n.pick(lang, "PINs did not match. Retry.", "পিন মেলেনি। আবার দিন।")
                    entered = ""
                    setupStep = 0
                    tempStaffPin = ""
                } else {
                    entered = ""
                    setupStep = 2
                }
            }
            2 -> {
                if (entered == tempStaffPin) {
                    errorMsg = I18n.pick(lang, "Master PIN must differ from Shop PIN", "মাস্টার পিন আলাদা হতে হবে")
                    entered = ""
                } else {
                    tempOwnerPin = entered
                    entered = ""
                    setupStep = 3
                }
            }
            3 -> {
                if (entered != tempOwnerPin) {
                    errorMsg = I18n.pick(lang, "PINs did not match. Retry.", "পিন মেলেনি। আবার দিন।")
                    entered = ""
                    setupStep = 2
                    tempOwnerPin = ""
                } else {
                    PinManager.setStaffPin(prefs, tempStaffPin)
                    PinManager.setOwnerPin(prefs, tempOwnerPin)
                    prefs.unlockedRole = "owner"
                    UiKit.toast(context, I18n.pick(lang, "PIN lock enabled!", "পিন লক চালু হয়েছে!"))
                    onUnlocked("owner")
                    return
                }
            }
        }
        msgTv.text = errorMsg
        refreshTexts(true, lang)
        refreshDots()
    }

    private fun refreshTexts(isSetup: Boolean, lang: String) {
        if (!isSetup) {
            titleTv.text = I18n.pick(lang, "Asfi Telecom Admin", "আসফি টেলিকম অ্যাডমিন")
            subtitleTv.text = I18n.pick(lang, "Enter Shop Owner or Master PIN", "শপ ওনার বা মাস্টার পিন দিন")
            submitBtn.text = I18n.pick(lang, "Unlock", "আনলক করুন")
        } else {
            when (setupStep) {
                0 -> {
                    titleTv.text = I18n.pick(lang, "Set Shop Owner PIN", "শপ ওনার পিন সেট করুন")
                    subtitleTv.text = I18n.pick(lang, "Step 1/4 · Full shop access (4–6 digits)", "ধাপ ১/৪ · দোকানের সব কাজের পিন")
                }
                1 -> {
                    titleTv.text = I18n.pick(lang, "Confirm Shop PIN", "শপ পিন নিশ্চিত করুন")
                    subtitleTv.text = I18n.pick(lang, "Step 2/4 · Re-enter Shop Owner PIN", "ধাপ ২/৪ · পিনটি আবার লিখুন")
                }
                2 -> {
                    titleTv.text = I18n.pick(lang, "Set Master (Dev) PIN", "মাস্টার (ডেভ) পিন সেট করুন")
                    subtitleTv.text = I18n.pick(lang, "Step 3/4 · Unlocks backups, cloud & PIN settings", "ধাপ ৩/৪ · ব্যাকআপ ও সেটিংস পিন")
                }
                else -> {
                    titleTv.text = I18n.pick(lang, "Confirm Master PIN", "মাস্টার পিন নিশ্চিত করুন")
                    subtitleTv.text = I18n.pick(lang, "Step 4/4 · Re-enter Master PIN", "ধাপ ৪/৪ · মাস্টার পিন আবার লিখুন")
                }
            }
            submitBtn.text = if (setupStep == 3) I18n.pick(lang, "Save & Open", "সেভ ও খুলুন") else I18n.pick(lang, "Next", "পরবর্তী")
        }
    }

    private fun refreshDots() {
        dotsRow.removeAllViews()
        val count = maxOf(4, entered.length)
        for (i in 0 until count) {
            val filled = i < entered.length
            val dot = View(context).apply {
                setCompatBackground(
                    roundedBg(
                        context,
                        if (filled) UiColors.GOLD else Color.TRANSPARENT,
                        if (filled) UiColors.GOLD_DARK else UiColors.BORDER_STRONG,
                        2,
                        10
                    )
                )
            }
            dotsRow.addView(dot, LinearLayout.LayoutParams(context.dp(14), context.dp(14)).apply {
                leftMargin = context.dp(6)
                rightMargin = context.dp(6)
            })
        }
    }

    private fun startLockoutMonitorIfNeeded(lang: String) {
        stopMonitor()
        val left = PinManager.remainingLockoutMs(prefs)
        if (left <= 0L) return
        val runnable = object : Runnable {
            override fun run() {
                val rem = PinManager.remainingLockoutMs(prefs)
                if (rem > 0L) {
                    val secs = ((rem + 999L) / 1000L).toInt()
                    msgTv.text = I18n.pick(lang, "Too many tries. Wait ${secs}s", "অনেকবার ভুল হয়েছে। ${secs} সেকেন্ড অপেক্ষা করুন")
                    mainHandler.postDelayed(this, 1000L)
                } else {
                    msgTv.text = ""
                }
            }
        }
        lockoutTick = runnable
        mainHandler.post(runnable)
    }

    private fun stopMonitor() {
        lockoutTick?.let { mainHandler.removeCallbacks(it) }
        lockoutTick = null
    }
}
