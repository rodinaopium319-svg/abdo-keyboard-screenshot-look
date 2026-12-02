package com.example.ime

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.example.autotyper.KeyboardSimulationSink
import com.example.autotyper.SimulatedKeyTarget
import com.example.data.KeyboardLanguage
import com.example.data.KeyboardSettings
import com.example.data.KeyboardTheme
import kotlin.math.abs

class AbdoKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs), KeyboardSimulationSink {

    interface Listener {
        fun onCommitText(text: String)
        fun onBackspace()
        fun onPaste()
        fun onFastCommitText(text: String)
        fun onSpace()
        fun onEnter()
        fun onLanguageToggle(newLanguage: KeyboardLanguage)
        fun onOpenSettings()
        fun onStopMacro()
    }

    private enum class HeaderItem { SETTINGS, GIF, EMOJI, HANDWRITE, TRANSLIT, PASTE, GLOBE, LANG_CHIP }

    private val headerItems = listOf(
        HeaderItem.SETTINGS,
        HeaderItem.GIF,
        HeaderItem.EMOJI,
        HeaderItem.HANDWRITE,
        HeaderItem.TRANSLIT,
        HeaderItem.PASTE,
        HeaderItem.GLOBE,
        HeaderItem.LANG_CHIP
    )

    private data class KeyLayoutBox(
        val spec: KeySpec,
        val hitRect: RectF,
        val drawRect: RectF
    )

    private data class ActivePointer(
        var pointerId: Int,
        var keyIndex: Int,
        var downX: Float,
        var downY: Float,
        var showingAlternates: Boolean = false,
        var selectedAlternateIdx: Int = 0
    )

    var listener: Listener? = null

    private var settings: KeyboardSettings = KeyboardSettings()
    private var currentPage: KeyboardPage = KeyboardPage.LETTERS
    private var shiftState: ShiftState = ShiftState.OFF
    private var enterLabel: String = "إدخال"
    private var isActionBlue: Boolean = false
    private var isMacroRunning: Boolean = false
    private var isPreviewMode: Boolean = false

    private val keyBoxes = ArrayList<KeyLayoutBox>(48)
    private val activePointers = ArrayList<ActivePointer>(4)
    private var lastShiftTapTime = 0L

    private var simulatedKeyIndex: Int = -1
    private var simulatedPasteFlash: Boolean = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private var isBackspaceRepeating = false
    private var longPressKeyPointerId = -1

    private val headerBarRect = RectF()
    private val toolbarRect = RectF()
    private val headerItemRects = ArrayList<Pair<HeaderItem, RectF>>()
    private val tempRect = RectF()
    private val altStripRect = RectF()
    private val dirtyUnionRect = RectF()

    private val simStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val clearSimulationRunnable = Runnable {
        if (simulatedKeyIndex >= 0 || simulatedPasteFlash) {
            val prevRect = computeSimulationDirtyRect(simulatedKeyIndex, simulatedPasteFlash)
            simulatedKeyIndex = -1
            simulatedPasteFlash = false
            invalidateRegionOrFull(prevRect)
        }
    }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val popupPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val popupBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val keyBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val density = resources.displayMetrics.density
    private val headerHeightPx: Float get() = 40f * density
    private val cornerRadiusPx: Float get() = 5.5f * density

    private val backspaceRepeatRunnable = object : Runnable {
        override fun run() {
            if (!isBackspaceRepeating) return
            listener?.onBackspace()
            mainHandler.postDelayed(this, 34L)
        }
    }

    private val longPressRunnable = Runnable {
        val p = activePointers.firstOrNull { it.pointerId == longPressKeyPointerId } ?: return@Runnable
        val box = keyBoxes.getOrNull(p.keyIndex) ?: return@Runnable
        val action = box.spec.action
        if (action is KeyAction.CharKey && action.alternates.size > 1) {
            p.showingAlternates = true
            p.selectedAlternateIdx = 0
            triggerHaptic()
            invalidate()
        }
    }

    fun setPreviewMode(preview: Boolean) {
        isPreviewMode = preview
        invalidate()
    }

    fun applySettings(newSettings: KeyboardSettings) {
        val sizeChanged = settings.keyboardHeightDp != newSettings.keyboardHeightDp ||
            settings.keyboardWidthPercent != newSettings.keyboardWidthPercent ||
            settings.keySizeScale != newSettings.keySizeScale ||
            settings.activeLanguage != newSettings.activeLanguage
        settings = newSettings
        updateEnterLabelDefault()
        if (sizeChanged) {
            requestLayout()
            layoutKeys(width, height)
        }
        invalidate()
    }

    fun setEnterOptions(label: String, isAccentAction: Boolean) {
        if (enterLabel != label || isActionBlue != isAccentAction) {
            enterLabel = label
            isActionBlue = isAccentAction
            layoutKeys(width, height)
            invalidate()
        }
    }

    fun setMacroRunning(running: Boolean) {
        if (isMacroRunning != running) {
            isMacroRunning = running
            invalidate()
        }
    }

    fun setShiftState(state: ShiftState) {
        if (shiftState != state) {
            shiftState = state
            layoutKeys(width, height)
            invalidate()
        }
    }

    private fun updateEnterLabelDefault() {
        if (enterLabel == "إدخال" || enterLabel == "return") {
            enterLabel = if (settings.activeLanguage == KeyboardLanguage.ARABIC) "إدخال" else "return"
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredWidth = MeasureSpec.getSize(widthMeasureSpec)
        val keyboardHeightPx = (settings.keyboardHeightDp * density).toInt()
        val totalHeight = keyboardHeightPx + headerHeightPx.toInt()
        setMeasuredDimension(desiredWidth, totalHeight)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutKeys(w, h)
    }

    private fun layoutKeys(totalW: Int, totalH: Int) {
        keyBoxes.clear()
        if (totalW <= 0 || totalH <= 0) return

        val headerH = headerHeightPx
        headerBarRect.set(0f, 0f, totalW.toFloat(), headerH)

        // Header toolbar: icon slots spread across one rounded strip
        val toolbarPad = 6f * density
        toolbarRect.set(toolbarPad, 3f * density, totalW - toolbarPad, headerH - 3f * density)
        headerItemRects.clear()
        val slotW = toolbarRect.width() / headerItems.size
        headerItems.forEachIndexed { i, item ->
            val left = toolbarRect.left + i * slotW
            headerItemRects.add(item to RectF(left, toolbarRect.top, left + slotW, toolbarRect.bottom))
        }

        val rows = KeyboardLayouts.buildRows(
            language = settings.activeLanguage,
            page = currentPage,
            shiftState = shiftState,
            enterLabel = enterLabel
        )
        if (rows.isEmpty()) return

        val widthFraction = settings.keyboardWidthPercent / 100f
        val usableW = totalW * widthFraction
        val startX = (totalW - usableW) * 0.5f

        val bottomPad = 6f * density
        val topPad = 4f * density
        val keysAreaTop = headerH + topPad
        val keysAreaH = (totalH - keysAreaTop - bottomPad).coerceAtLeast(100f)
        val rowCount = rows.size
        val rowSlotH = keysAreaH / rowCount

        val scale = settings.keySizeScale.coerceIn(0.80f, 1.15f)
        val baseHInset = (3.0f * density) / scale
        val baseVInset = (4.2f * density) / scale

        for (r in rows.indices) {
            val row = rows[r]
            val rowTop = keysAreaTop + r * rowSlotH
            val rowBottom = rowTop + rowSlotH

            val totalWeight = row.sumOf { it.weight.toDouble() }.toFloat()
            val isEnglishRow2 = settings.activeLanguage == KeyboardLanguage.ENGLISH &&
                currentPage == KeyboardPage.LETTERS && r == 1

            val sideInset = if (isEnglishRow2) usableW * 0.05f else 3f * density
            val rowUsableW = usableW - sideInset * 2f
            var curX = startX + sideInset

            for (key in row) {
                val cellW = (key.weight / totalWeight) * rowUsableW
                val hitRect = RectF(curX, rowTop, curX + cellW, rowBottom)

                val drawHInset = baseHInset.coerceAtMost(cellW * 0.16f)
                val drawVInset = baseVInset.coerceAtMost(rowSlotH * 0.18f)
                val drawRect = RectF(
                    hitRect.left + drawHInset,
                    hitRect.top + drawVInset,
                    hitRect.right - drawHInset,
                    hitRect.bottom - drawVInset
                )

                keyBoxes.add(KeyLayoutBox(key, hitRect, drawRect))
                curX += cellW
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        val isDark = settings.theme == KeyboardTheme.DARK

        val trayBg = if (isDark) Color.parseColor("#0B0B0D") else Color.parseColor("#D1D3D9")
        val headerBg = if (isDark) Color.parseColor("#121215") else Color.parseColor("#E3E5EA")
        val letterKeyBg = if (isDark) Color.parseColor("#2A2A2E") else Color.parseColor("#FFFFFF")
        val letterKeyPressed = if (isDark) Color.parseColor("#4A4A50") else Color.parseColor("#E4E6EB")
        val modKeyBg = if (isDark) Color.parseColor("#1A1A1D") else Color.parseColor("#ABB0BA")
        val modKeyPressed = if (isDark) Color.parseColor("#33333A") else Color.parseColor("#FFFFFF")
        val letterKeyBorder = Color.parseColor("#4A4A52")
        val modKeyBorder = Color.parseColor("#2E2E35")
        val cyanAccent = if (isDark) Color.parseColor("#2CC3D8") else Color.parseColor("#007AFF")
        val shadowColor = if (isDark) Color.parseColor("#000000") else Color.parseColor("#888B91")
        val textColor = if (isDark) Color.WHITE else Color.BLACK
        val secondaryTextColor = if (isDark) Color.parseColor("#AEAEB2") else Color.parseColor("#3C3C43")
        val accentBlue = if (isDark) Color.parseColor("#0A84FF") else Color.parseColor("#007AFF")

        // Background
        bgPaint.color = trayBg
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Top utility strip
        bgPaint.color = headerBg
        canvas.drawRect(headerBarRect, bgPaint)

        drawHeaderBar(canvas, isDark, textColor, secondaryTextColor, accentBlue)

        // Configure letter clarity
        val clarity = settings.letterClarity
        textPaint.typeface = when (clarity) {
            1 -> Typeface.create("sans-serif-light", Typeface.NORMAL)
            2 -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            else -> Typeface.DEFAULT_BOLD
        }
        val baseTextAlpha = when (clarity) {
            1 -> 225
            2 -> 245
            else -> 255
        }

        val letterTextSizePx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            settings.fontSizeSp,
            resources.displayMetrics
        )
        val modTextSizePx = (letterTextSizePx * 0.72f).coerceAtMost(15.5f * density)
        val radius = cornerRadiusPx

        // Draw keys
        for (i in keyBoxes.indices) {
            val box = keyBoxes[i]
            val spec = box.spec
            val isTouchPressed = activePointers.any { it.keyIndex == i }
            val isSimulatedKey = i == simulatedKeyIndex
            val isPasteFlashed = simulatedPasteFlash && spec.action == KeyAction.Space
            val isPressed = isTouchPressed || isSimulatedKey
            val isShiftActive = spec.action == KeyAction.Shift && shiftState != ShiftState.OFF
            val isBlueEnter = spec.action == KeyAction.Enter && isActionBlue

            val rect = box.drawRect
            val keyRadius = if (isDark && spec.action == KeyAction.Backspace) {
                minOf(rect.width(), rect.height()) * 0.5f
            } else {
                radius
            }

            // Shadow under the key
            shadowPaint.color = shadowColor
            tempRect.set(rect.left, rect.top + 1.2f * density, rect.right, rect.bottom + 1.2f * density)
            canvas.drawRoundRect(tempRect, keyRadius, keyRadius, shadowPaint)

            // Key body
            keyPaint.color = when {
                isBlueEnter -> if (isPressed) Color.parseColor("#005EC4") else accentBlue
                isShiftActive -> Color.WHITE
                spec.isModifier -> if (isPressed) modKeyPressed else modKeyBg
                else -> if (isPressed) letterKeyPressed else letterKeyBg
            }
            canvas.drawRoundRect(rect, keyRadius, keyRadius, keyPaint)

            // Thin lighter border around each key (dark look)
            if (isDark && !isBlueEnter) {
                keyBorderPaint.color = if (spec.isModifier) modKeyBorder else letterKeyBorder
                keyBorderPaint.strokeWidth = 1f * density
                canvas.drawRoundRect(rect, keyRadius, keyRadius, keyBorderPaint)
            }

            if (isSimulatedKey || isPasteFlashed) {
                keyPaint.color = accentBlue
                keyPaint.alpha = if (isPasteFlashed) 72 else 46
                canvas.drawRoundRect(rect, keyRadius, keyRadius, keyPaint)
                keyPaint.alpha = 255

                simStrokePaint.color = accentBlue
                simStrokePaint.strokeWidth = 1.6f * density
                canvas.drawRoundRect(rect, keyRadius, keyRadius, simStrokePaint)
            }

            // Small hint symbol in the top-right corner
            if (spec.hint.isNotEmpty()) {
                hintPaint.color = cyanAccent
                hintPaint.textSize = 10.5f * density
                val hfm = hintPaint.fontMetrics
                canvas.drawText(spec.hint, rect.right - 5f * density, rect.top + 3f * density - hfm.ascent, hintPaint)
            }

            val iconColor = if (isBlueEnter) Color.WHITE else cyanAccent
            when {
                isDark && spec.action == KeyAction.Enter -> drawReturnIcon(canvas, rect, iconColor)
                spec.action == KeyAction.Space && spec.label.isEmpty() -> drawMicIcon(canvas, rect, cyanAccent)
                else -> {
                    // Label
                    val labelText = when {
                        spec.action == KeyAction.Shift && shiftState == ShiftState.CAPS_LOCK -> "⇪"
                        else -> spec.label
                    }
                    val isChar = spec.action is KeyAction.CharKey
                    textPaint.textSize = when {
                        isChar -> letterTextSizePx
                        spec.action == KeyAction.Space -> if (settings.activeLanguage == KeyboardLanguage.ARABIC) 12f * density else 13.5f * density
                        spec.action == KeyAction.Backspace || spec.action == KeyAction.Shift -> 18f * density
                        else -> modTextSizePx
                    }
                    textPaint.color = when {
                        isBlueEnter -> Color.WHITE
                        isShiftActive -> Color.BLACK
                        isPasteFlashed -> accentBlue
                        isDark && spec.action == KeyAction.Backspace -> cyanAccent
                        spec.action == KeyAction.Space -> secondaryTextColor
                        else -> textColor
                    }
                    textPaint.alpha = if (isChar) baseTextAlpha else 255

                    val fm = textPaint.fontMetrics
                    val textY = rect.centerY() - (fm.ascent + fm.descent) * 0.5f
                    canvas.drawText(labelText, rect.centerX(), textY, textPaint)
                }
            }
        }

        // Draw key popups / alternate selector strip above pressed or simulated keys
        if (settings.keyPopupEnabled) {
            drawPopups(canvas, isDark, textColor, accentBlue)
        }
    }

    private fun drawHeaderBar(
        canvas: Canvas,
        isDark: Boolean,
        textColor: Int,
        secondaryTextColor: Int,
        accentBlue: Int
    ) {
        val cyan = if (isDark) Color.parseColor("#2CC3D8") else accentBlue
        val iconColor = if (isDark) Color.parseColor("#C7C7CC") else secondaryTextColor
        val r = 16f * density

        // Toolbar strip
        pillPaint.color = if (isDark) Color.parseColor("#1A1A1F") else Color.parseColor("#FFFFFF")
        canvas.drawRoundRect(toolbarRect, r, r, pillPaint)
        keyBorderPaint.color = if (isDark) Color.parseColor("#34343B") else Color.parseColor("#C9CCD3")
        keyBorderPaint.strokeWidth = 1f * density
        canvas.drawRoundRect(toolbarRect, r, r, keyBorderPaint)

        for ((item, slot) in headerItemRects) {
            when (item) {
                HeaderItem.LANG_CHIP -> {
                    val chip = RectF(slot.left + 5f * density, slot.top + 5f * density, slot.right - 5f * density, slot.bottom - 5f * density)
                    val chipR = chip.height() * 0.5f
                    pillPaint.color = if (isDark) Color.parseColor("#2A5F6B") else Color.parseColor("#D6F3F8")
                    canvas.drawRoundRect(chip, chipR, chipR, pillPaint)
                    keyBorderPaint.color = cyan
                    keyBorderPaint.strokeWidth = 1.2f * density
                    canvas.drawRoundRect(chip, chipR, chipR, keyBorderPaint)
                    val chipLabel = if (settings.activeLanguage == KeyboardLanguage.ARABIC) "ع" else "E"
                    drawToolbarText(canvas, chipLabel, slot, if (isDark) Color.parseColor("#E6FBFF") else textColor, 17f, true, 255)
                }
                HeaderItem.SETTINGS -> if (!isPreviewMode) {
                    drawToolbarText(canvas, "⚙", slot, iconColor, 18f, false, 255)
                }
                HeaderItem.EMOJI -> drawToolbarText(canvas, "☺", slot, iconColor, 18f, false, 255)
                HeaderItem.GIF -> drawToolbarText(canvas, "GIF", slot, iconColor, 10.5f, false, 90)
                HeaderItem.HANDWRITE -> drawToolbarText(canvas, "ع", slot, iconColor, 17f, false, 90)
                HeaderItem.TRANSLIT -> drawToolbarText(canvas, "a→أ", slot, iconColor, 12f, false, 90)
                HeaderItem.PASTE -> drawToolbarText(canvas, "📋", slot, iconColor, 15f, false, 255)
                HeaderItem.GLOBE -> drawToolbarText(canvas, "🌐", slot, iconColor, 16f, false, 255)
            }
        }
    }

    private fun drawToolbarText(
        canvas: Canvas,
        text: String,
        slot: RectF,
        color: Int,
        sizeDp: Float,
        bold: Boolean,
        alpha: Int
    ) {
        subTextPaint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        subTextPaint.textSize = sizeDp * density
        subTextPaint.color = color
        subTextPaint.alpha = alpha
        val fm = subTextPaint.fontMetrics
        val y = slot.centerY() - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(text, slot.centerX(), y, subTextPaint)
        subTextPaint.alpha = 255
    }

    // Mic icon drawn on the Arabic space bar
    private fun drawMicIcon(canvas: Canvas, rect: RectF, color: Int) {
        val u = density
        val cx = rect.centerX()
        val cy = rect.centerY()
        iconPaint.color = color
        iconPaint.style = Paint.Style.FILL
        canvas.drawRoundRect(RectF(cx - 5f * u, cy - 14f * u, cx + 5f * u, cy + 2f * u), 5f * u, 5f * u, iconPaint)
        iconPaint.style = Paint.Style.STROKE
        iconPaint.strokeWidth = 1.8f * u
        canvas.drawArc(RectF(cx - 9f * u, cy - 10f * u, cx + 9f * u, cy + 7f * u), 0f, 180f, false, iconPaint)
        canvas.drawLine(cx, cy + 7f * u, cx, cy + 12f * u, iconPaint)
        canvas.drawLine(cx - 5f * u, cy + 12f * u, cx + 5f * u, cy + 12f * u, iconPaint)
    }

    // Return-arrow icon drawn on the enter key
    private fun drawReturnIcon(canvas: Canvas, rect: RectF, color: Int) {
        val u = density
        val cx = rect.centerX()
        val cy = rect.centerY()
        iconPaint.color = color
        iconPaint.style = Paint.Style.STROKE
        iconPaint.strokeWidth = 2f * u
        iconPaint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(cx + 9f * u, cy - 8f * u, cx + 9f * u, cy + 2f * u, iconPaint)
        canvas.drawLine(cx + 9f * u, cy + 2f * u, cx - 8f * u, cy + 2f * u, iconPaint)
        canvas.drawLine(cx - 8f * u, cy + 2f * u, cx - 3f * u, cy - 3f * u, iconPaint)
        canvas.drawLine(cx - 8f * u, cy + 2f * u, cx - 3f * u, cy + 7f * u, iconPaint)
        iconPaint.strokeCap = Paint.Cap.BUTT
    }

    private fun drawPopups(
        canvas: Canvas,
        isDark: Boolean,
        textColor: Int,
        accentBlue: Int
    ) {
        val popupBg = if (isDark) Color.parseColor("#3A3A3E") else Color.parseColor("#FFFFFF")
        val borderCol = if (isDark) Color.parseColor("#545458") else Color.parseColor("#B6B9C0")
        popupPaint.color = popupBg
        popupBorderPaint.color = borderCol
        popupBorderPaint.strokeWidth = 1f * density

        for (pointer in activePointers) {
            val box = keyBoxes.getOrNull(pointer.keyIndex) ?: continue
            val action = box.spec.action as? KeyAction.CharKey ?: continue
            val rect = box.drawRect

            if (pointer.showingAlternates && action.alternates.size > 1) {
                val alts = action.alternates
                val itemW = (rect.width() * 1.15f).coerceAtLeast(32f * density)
                val totalAltW = itemW * alts.size
                val popupH = rect.height() * 1.05f
                var left = rect.centerX() - totalAltW * 0.5f
                if (left < 4f * density) left = 4f * density
                if (left + totalAltW > width - 4f * density) left = width - 4f * density - totalAltW
                val top = (rect.top - popupH - 4f * density).coerceAtLeast(2f * density)

                altStripRect.set(left, top, left + totalAltW, top + popupH)
                val rad = 8f * density
                canvas.drawRoundRect(altStripRect, rad, rad, popupPaint)
                canvas.drawRoundRect(altStripRect, rad, rad, popupBorderPaint)

                textPaint.textSize = 20f * density
                textPaint.typeface = Typeface.DEFAULT_BOLD
                val fm = textPaint.fontMetrics
                val cy = altStripRect.centerY() - (fm.ascent + fm.descent) * 0.5f

                for (idx in alts.indices) {
                    val itemLeft = left + idx * itemW
                    if (idx == pointer.selectedAlternateIdx) {
                        pillPaint.color = accentBlue
                        tempRect.set(
                            itemLeft + 2f * density,
                            altStripRect.top + 3f * density,
                            itemLeft + itemW - 2f * density,
                            altStripRect.bottom - 3f * density
                        )
                        canvas.drawRoundRect(tempRect, 6f * density, 6f * density, pillPaint)
                        textPaint.color = Color.WHITE
                    } else {
                        textPaint.color = textColor
                    }
                    canvas.drawText(alts[idx], itemLeft + itemW * 0.5f, cy, textPaint)
                }
            } else {
                val popW = (rect.width() * 1.38f).coerceAtLeast(36f * density)
                val popH = rect.height() * 1.18f
                val left = (rect.centerX() - popW * 0.5f).coerceIn(2f * density, width - popW - 2f * density)
                val top = (rect.top - popH - 2f * density).coerceAtLeast(2f * density)

                tempRect.set(left, top, left + popW, top + popH)
                val rad = 8f * density
                canvas.drawRoundRect(tempRect, rad, rad, popupPaint)
                canvas.drawRoundRect(tempRect, rad, rad, popupBorderPaint)

                textPaint.textSize = (settings.fontSizeSp + 7f) * density
                textPaint.color = textColor
                textPaint.typeface = Typeface.DEFAULT_BOLD
                val fm = textPaint.fontMetrics
                val cy = tempRect.centerY() - (fm.ascent + fm.descent) * 0.5f
                canvas.drawText(action.label, tempRect.centerX(), cy, textPaint)
            }
        }

        // Draw live simulated finger-tap popup when Auto Typing highlights a character key
        if (simulatedKeyIndex >= 0) {
            val box = keyBoxes.getOrNull(simulatedKeyIndex)
            val action = box?.spec?.action as? KeyAction.CharKey
            if (box != null && action != null) {
                val rect = box.drawRect
                val popW = (rect.width() * 1.38f).coerceAtLeast(36f * density)
                val popH = rect.height() * 1.18f
                val left = (rect.centerX() - popW * 0.5f).coerceIn(2f * density, width - popW - 2f * density)
                val top = (rect.top - popH - 2f * density).coerceAtLeast(2f * density)

                tempRect.set(left, top, left + popW, top + popH)
                val rad = 8f * density
                canvas.drawRoundRect(tempRect, rad, rad, popupPaint)
                canvas.drawRoundRect(tempRect, rad, rad, popupBorderPaint)

                textPaint.textSize = (settings.fontSizeSp + 7f) * density
                textPaint.color = textColor
                textPaint.typeface = Typeface.DEFAULT_BOLD
                val fm = textPaint.fontMetrics
                val cy = tempRect.centerY() - (fm.ascent + fm.descent) * 0.5f
                canvas.drawText(action.label, tempRect.centerX(), cy, textPaint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val actionMasked = event.actionMasked
        val actionIndex = event.actionIndex

        when (actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val pointerId = event.getPointerId(actionIndex)
                val x = event.getX(actionIndex)
                val y = event.getY(actionIndex)

                // Check header bar taps first
                if (y <= headerHeightPx && activePointers.isEmpty()) {
                    handleHeaderTap(x, y)
                    return true
                }

                // Multi-touch rollover: commit any existing non-modifier keys immediately
                flushExistingCharPointers()

                val keyIndex = findKeyIndex(x, y)
                if (keyIndex >= 0) {
                    val pointer = ActivePointer(pointerId, keyIndex, x, y)
                    activePointers.add(pointer)
                    onPointerDownKey(pointer)
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                var needsRedraw = false
                for (i in 0 until event.pointerCount) {
                    val pointerId = event.getPointerId(i)
                    val pointer = activePointers.firstOrNull { it.pointerId == pointerId } ?: continue
                    val x = event.getX(i)
                    val y = event.getY(i)
                    val box = keyBoxes.getOrNull(pointer.keyIndex) ?: continue

                    if (pointer.showingAlternates) {
                        val action = box.spec.action as? KeyAction.CharKey ?: continue
                        val count = action.alternates.size
                        if (count > 1) {
                            val relX = ((x - altStripRect.left) / altStripRect.width().coerceAtLeast(1f))
                                .coerceIn(0f, 0.999f)
                            val newIdx = (relX * count).toInt().coerceIn(0, count - 1)
                            if (newIdx != pointer.selectedAlternateIdx) {
                                pointer.selectedAlternateIdx = newIdx
                                needsRedraw = true
                            }
                        }
                    } else if (abs(x - pointer.downX) > 16f * density || abs(y - pointer.downY) > 16f * density) {
                        val newKeyIdx = findKeyIndex(x, y)
                        if (newKeyIdx >= 0 && newKeyIdx != pointer.keyIndex) {
                            cancelLongPressFor(pointer.pointerId)
                            if (box.spec.action == KeyAction.Backspace) {
                                stopBackspaceRepeat()
                            }
                            pointer.keyIndex = newKeyIdx
                            pointer.downX = x
                            pointer.downY = y
                            if (keyBoxes[newKeyIdx].spec.action == KeyAction.Backspace) {
                                startBackspaceRepeat()
                            }
                            needsRedraw = true
                        }
                    }
                }
                if (needsRedraw) invalidate()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val pointerId = event.getPointerId(actionIndex)
                val pointer = activePointers.firstOrNull { it.pointerId == pointerId }
                if (pointer != null) {
                    activePointers.remove(pointer)
                    cancelLongPressFor(pointerId)
                    onPointerUpKey(pointer)
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                activePointers.clear()
                cancelAllRepeaters()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handleHeaderTap(x: Float, y: Float) {
        triggerHaptic()
        val item = headerItemRects.firstOrNull { it.second.contains(x, y) }?.first ?: return
        when (item) {
            HeaderItem.SETTINGS -> if (!isPreviewMode) listener?.onOpenSettings()
            HeaderItem.EMOJI -> {
                currentPage = if (currentPage == KeyboardPage.EMOJI) KeyboardPage.LETTERS else KeyboardPage.EMOJI
                layoutKeys(width, height)
                invalidate()
            }
            HeaderItem.PASTE -> listener?.onPaste()
            HeaderItem.GLOBE, HeaderItem.LANG_CHIP -> toggleLanguage()
            HeaderItem.GIF, HeaderItem.HANDWRITE, HeaderItem.TRANSLIT -> Unit
        }
    }

    private fun flushExistingCharPointers() {
        val iterator = activePointers.iterator()
        while (iterator.hasNext()) {
            val existing = iterator.next()
            val box = keyBoxes.getOrNull(existing.keyIndex) ?: continue
            if (box.spec.action is KeyAction.CharKey && !existing.showingAlternates) {
                cancelLongPressFor(existing.pointerId)
                iterator.remove()
                commitCharAction(box.spec.action, existing.selectedAlternateIdx)
            }
        }
    }

    private fun onPointerDownKey(pointer: ActivePointer) {
        val box = keyBoxes.getOrNull(pointer.keyIndex) ?: return
        triggerHaptic()

        when (val action = box.spec.action) {
            is KeyAction.Backspace -> {
                listener?.onBackspace()
                startBackspaceRepeat()
            }
            is KeyAction.CharKey -> {
                if (action.alternates.size > 1) {
                    longPressKeyPointerId = pointer.pointerId
                    mainHandler.removeCallbacks(longPressRunnable)
                    mainHandler.postDelayed(longPressRunnable, 360L)
                }
            }
            else -> Unit
        }
    }

    private fun onPointerUpKey(pointer: ActivePointer) {
        val box = keyBoxes.getOrNull(pointer.keyIndex) ?: return
        when (val action = box.spec.action) {
            is KeyAction.CharKey -> {
                val chosen = if (pointer.showingAlternates && action.alternates.isNotEmpty()) {
                    action.alternates.getOrElse(pointer.selectedAlternateIdx) { action.output }
                } else {
                    action.output
                }
                listener?.onCommitText(chosen)
                if (shiftState == ShiftState.SINGLE) {
                    shiftState = ShiftState.OFF
                    layoutKeys(width, height)
                }
            }
            KeyAction.Space -> {
                listener?.onSpace()
            }
            KeyAction.Backspace -> {
                stopBackspaceRepeat()
            }
            KeyAction.Paste -> {
                listener?.onPaste()
            }
            KeyAction.FastLaugh -> {
                listener?.onFastCommitText(KeyboardLayouts.LAUGH_INSERT_TEXT)
            }
            KeyAction.Enter -> {
                listener?.onEnter()
            }
            KeyAction.Shift -> {
                val now = System.currentTimeMillis()
                shiftState = when {
                    shiftState == ShiftState.CAPS_LOCK -> ShiftState.OFF
                    shiftState == ShiftState.SINGLE && now - lastShiftTapTime < 350L -> ShiftState.CAPS_LOCK
                    shiftState == ShiftState.SINGLE -> ShiftState.OFF
                    else -> ShiftState.SINGLE
                }
                lastShiftTapTime = now
                layoutKeys(width, height)
            }
            KeyAction.ToggleSymbols -> {
                currentPage = if (currentPage == KeyboardPage.LETTERS) {
                    KeyboardPage.SYMBOLS_1
                } else {
                    KeyboardPage.LETTERS
                }
                layoutKeys(width, height)
            }
            KeyAction.ToggleMoreSymbols -> {
                currentPage = if (currentPage == KeyboardPage.SYMBOLS_2) {
                    KeyboardPage.SYMBOLS_1
                } else {
                    KeyboardPage.SYMBOLS_2
                }
                layoutKeys(width, height)
            }
            KeyAction.ToggleLanguage -> {
                toggleLanguage()
            }
        }
    }

    private fun commitCharAction(action: KeyAction.CharKey, altIdx: Int) {
        val out = if (altIdx > 0 && altIdx < action.alternates.size) {
            action.alternates[altIdx]
        } else {
            action.output
        }
        listener?.onCommitText(out)
        if (shiftState == ShiftState.SINGLE) {
            shiftState = ShiftState.OFF
            layoutKeys(width, height)
        }
    }

    private fun toggleLanguage() {
        val next = if (settings.activeLanguage == KeyboardLanguage.ARABIC) {
            KeyboardLanguage.ENGLISH
        } else {
            KeyboardLanguage.ARABIC
        }
        settings = settings.copy(activeLanguage = next)
        currentPage = KeyboardPage.LETTERS
        shiftState = ShiftState.OFF
        enterLabel = if (next == KeyboardLanguage.ARABIC) "إدخال" else "return"
        layoutKeys(width, height)
        invalidate()
        listener?.onLanguageToggle(next)
    }

    private fun findKeyIndex(x: Float, y: Float): Int {
        for (i in keyBoxes.indices) {
            if (keyBoxes[i].hitRect.contains(x, y)) return i
        }
        // Fallback nearest key inside key area so rapid edge taps never drop
        if (y < headerHeightPx || keyBoxes.isEmpty()) return -1
        var bestIdx = -1
        var bestDist = Float.MAX_VALUE
        for (i in keyBoxes.indices) {
            val r = keyBoxes[i].hitRect
            val dx = x - r.centerX()
            val dy = y - r.centerY()
            val d = dx * dx + dy * dy
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return bestIdx
    }

    private fun startBackspaceRepeat() {
        isBackspaceRepeating = true
        mainHandler.removeCallbacks(backspaceRepeatRunnable)
        mainHandler.postDelayed(backspaceRepeatRunnable, 230L)
    }

    private fun stopBackspaceRepeat() {
        isBackspaceRepeating = false
        mainHandler.removeCallbacks(backspaceRepeatRunnable)
    }

    private fun cancelLongPressFor(pointerId: Int) {
        if (longPressKeyPointerId == pointerId) {
            longPressKeyPointerId = -1
            mainHandler.removeCallbacks(longPressRunnable)
        }
    }

    private fun cancelAllRepeaters() {
        stopBackspaceRepeat()
        longPressKeyPointerId = -1
        mainHandler.removeCallbacks(longPressRunnable)
        mainHandler.removeCallbacks(clearSimulationRunnable)
    }

    private fun triggerHaptic() {
        if (settings.hapticEnabled) {
            performHapticFeedback(
                HapticFeedbackConstants.KEYBOARD_TAP,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
            )
        }
    }

    // ---- Lightweight Live Keyboard Simulation Sink ----

    override fun onSimulateKey(target: SimulatedKeyTarget, durationMs: Long) {
        mainHandler.removeCallbacks(clearSimulationRunnable)

        val needsLayoutSwitch = settings.activeLanguage != target.language || currentPage != target.page
        val prevDirty = computeSimulationDirtyRect(simulatedKeyIndex, simulatedPasteFlash)

        if (needsLayoutSwitch) {
            settings = settings.copy(activeLanguage = target.language)
            currentPage = target.page
            updateEnterLabelDefault()
            layoutKeys(width, height)
        }

        simulatedPasteFlash = false
        simulatedKeyIndex = findSimulatedKeyIndex(target)

        if (needsLayoutSwitch) {
            invalidate()
        } else {
            val newDirty = computeSimulationDirtyRect(simulatedKeyIndex, false)
            val combined = mergeRects(prevDirty, newDirty)
            invalidateRegionOrFull(combined)
        }

        mainHandler.postDelayed(clearSimulationRunnable, durationMs.coerceAtLeast(16L))
    }

    override fun onSimulatePasteEffect(durationMs: Long) {
        mainHandler.removeCallbacks(clearSimulationRunnable)
        val prevDirty = computeSimulationDirtyRect(simulatedKeyIndex, simulatedPasteFlash)
        simulatedKeyIndex = -1
        simulatedPasteFlash = true
        val newDirty = computeSimulationDirtyRect(-1, true)
        invalidateRegionOrFull(mergeRects(prevDirty, newDirty))
        mainHandler.postDelayed(clearSimulationRunnable, durationMs.coerceAtLeast(80L))
    }

    override fun onClearSimulation() {
        mainHandler.removeCallbacks(clearSimulationRunnable)
        if (simulatedKeyIndex >= 0 || simulatedPasteFlash) {
            val prevDirty = computeSimulationDirtyRect(simulatedKeyIndex, simulatedPasteFlash)
            simulatedKeyIndex = -1
            simulatedPasteFlash = false
            invalidateRegionOrFull(prevDirty)
        }
    }

    private fun findSimulatedKeyIndex(target: SimulatedKeyTarget): Int {
        for (i in keyBoxes.indices) {
            val action = keyBoxes[i].spec.action
            when {
                target.isSpace && action == KeyAction.Space -> return i
                target.isEnter && action == KeyAction.Enter -> return i
                target.matchLabel != null && action is KeyAction.CharKey -> {
                    if (action.output.equals(target.matchLabel, ignoreCase = true) ||
                        action.label.equals(target.matchLabel, ignoreCase = true)
                    ) {
                        return i
                    }
                }
            }
        }
        return -1
    }

    private fun computeSimulationDirtyRect(keyIdx: Int, pasteFlash: Boolean): RectF? {
        val targetIdx = when {
            keyIdx in keyBoxes.indices -> keyIdx
            pasteFlash -> keyBoxes.indexOfFirst { it.spec.action == KeyAction.Space }
            else -> -1
        }
        if (targetIdx !in keyBoxes.indices) return null
        val r = keyBoxes[targetIdx].drawRect
        val padX = r.width() * 0.45f + 6f * density
        val topExpand = r.height() * 1.35f + 8f * density
        return RectF(
            (r.left - padX).coerceAtLeast(0f),
            (r.top - topExpand).coerceAtLeast(0f),
            (r.right + padX).coerceAtMost(width.toFloat()),
            (r.bottom + 6f * density).coerceAtMost(height.toFloat())
        )
    }

    private fun mergeRects(a: RectF?, b: RectF?): RectF? {
        if (a == null) return b
        if (b == null) return a
        dirtyUnionRect.set(a)
        dirtyUnionRect.union(b)
        return dirtyUnionRect
    }

    @Suppress("DEPRECATION")
    private fun invalidateRegionOrFull(rect: RectF?) {
        if (rect == null || width <= 0 || height <= 0) {
            invalidate()
        } else {
            invalidate(rect.left.toInt(), rect.top.toInt(), rect.right.toInt() + 1, rect.bottom.toInt() + 1)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        cancelAllRepeaters()
    }
}
