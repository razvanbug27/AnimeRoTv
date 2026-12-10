package ro.animero.tv

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import kotlin.math.min
import kotlin.math.roundToInt

// Native controls, not a clickable screenshot. The bundled art has no labels or buttons.
internal fun createNativeExitDialog(activity: Activity, onExit: () -> Unit): Dialog {
    val dialog = Dialog(activity, android.R.style.Theme_Material_NoActionBar_Fullscreen)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    dialog.setCancelable(true)
    dialog.setCanceledOnTouchOutside(false)
    val screen = TvExitLayout(activity)
    screen.exitButton.setOnClickListener {
        onExit()
        dialog.dismiss()
    }
    screen.continueButton.setOnClickListener { dialog.dismiss() }
    dialog.setContentView(screen)
    dialog.setOnShowListener {
        // Start on Continue, so a stray OK cannot close the app.
        screen.continueButton.requestFocus()
        screen.post { if (dialog.isShowing && !screen.hasFocus()) screen.continueButton.requestFocus() }
    }
    return dialog
}

@Suppress("DEPRECATION")
internal fun configureNativeExitWindow(dialog: Dialog) {
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(Color.BLACK))
        clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setWindowAnimations(0)
        decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }
}

private class TvExitLayout(context: Context) : FrameLayout(context) {
    private val art = ImageView(context).apply {
        setImageResource(R.drawable.tv_exit_art)
        scaleType = ImageView.ScaleType.FIT_XY
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val accent = View(context).apply {
        background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFFFF3951.toInt(), 0xFFE60020.toInt())).apply { cornerRadius = 100f }
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val heading = TextView(context).apply {
        text = "Ești sigur că vrei să ieși\ndin aplicație?"
        setTextColor(Color.WHITE)
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        includeFontPadding = false
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        maxLines = 2
        setLineSpacing(0f, 1.04f)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    }
    val exitButton = makeButton("Ieși")
    val continueButton = makeButton("Continuă")
    init {
        setBackgroundColor(0xFF0B060C.toInt())
        isFocusable = false
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        addView(art, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(accent, LayoutParams(1, 1))
        addView(heading, LayoutParams(1, 1))
        addView(exitButton, LayoutParams(1, 1))
        addView(continueButton, LayoutParams(1, 1))
        exitButton.nextFocusLeftId = exitButton.id
        exitButton.nextFocusRightId = continueButton.id
        continueButton.nextFocusLeftId = exitButton.id
        continueButton.nextFocusRightId = continueButton.id
        for (button in listOf(exitButton, continueButton)) {
            button.nextFocusUpId = button.id
            button.nextFocusDownId = button.id
            button.nextFocusForwardId = if (button === exitButton) continueButton.id else exitButton.id
        }
    }

    private fun makeButton(label: String): Button = Button(context).apply {
        id = View.generateViewId()
        text = label
        isAllCaps = false
        isFocusable = true
        isFocusableInTouchMode = true
        isClickable = true
        setTextColor(Color.WHITE)
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        gravity = Gravity.CENTER
        includeFontPadding = false
        setPadding(0, 0, 0, 0)
        minimumWidth = 0
        minimumHeight = 0
        minWidth = 0
        minHeight = 0
        backgroundTintList = null
        stateListAnimator = null
        if (Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
    }

    private fun pill(focused: Boolean, pressed: Boolean, height: Int): GradientDrawable {
        val colors = when {
            pressed -> intArrayOf(0xFFFF5970.toInt(), 0xFFCB001C.toInt())
            focused -> intArrayOf(0xFFFF2948.toInt(), 0xFFC10019.toInt())
            else -> intArrayOf(0xFF1F171E.toInt(), 0xFF140F15.toInt())
        }
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors).apply {
            cornerRadius = height / 2f
            setStroke((height * if (focused) .042f else .026f).roundToInt().coerceAtLeast(1),
                if (focused) 0xFFFFE6E9.toInt() else 0xFF66515E.toInt())
        }
    }

    private fun buttonBackground(height: Int): StateListDrawable = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), pill(true, true, height))
        addState(intArrayOf(android.R.attr.state_focused), pill(true, false, height))
        addState(intArrayOf(), pill(false, false, height))
    }

    // Work in relative coordinates so both HD and 4K TVs match the approved 16:9 art.
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        fun place(view: View, x: Float, y: Float, width: Float, height: Float) {
            view.layoutParams = LayoutParams((w * width).roundToInt(), (h * height).roundToInt()).apply {
                leftMargin = (w * x).roundToInt()
                topMargin = (h * y).roundToInt()
                gravity = Gravity.TOP or Gravity.LEFT
            }
        }
        place(accent, .091f, .402f, .068f, .011f)
        place(heading, .091f, .438f, .53f, .175f)
        heading.setTextSize(TypedValue.COMPLEX_UNIT_PX, min(w * .041f, h * .073f))
        val buttonHeight = (h * .104f).roundToInt()
        place(exitButton, .084f, .681f, .197f, .104f)
        place(continueButton, .299f, .681f, .198f, .104f)
        for (button in listOf(exitButton, continueButton)) {
            button.setTextSize(TypedValue.COMPLEX_UNIT_PX, min(w * .024f, h * .041f))
            button.background = buttonBackground(buttonHeight)
        }
    }
}
