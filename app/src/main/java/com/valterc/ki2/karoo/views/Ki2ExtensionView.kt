package com.valterc.ki2.karoo.views

import android.content.Context
import android.content.res.Configuration
import android.text.Layout
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import com.valterc.ki2.karoo.Ki2ExtensionContext
import com.valterc.ki2.karoo.service.ServiceClient
import io.hammerhead.karooext.models.ViewConfig
import kotlin.math.ceil

// Karoo uses 60 grid columns for full width, independently of screen resolution.
private const val FULL_WIDTH_GRID_COLUMNS = 60

val ViewConfig.isHalfWidth: Boolean
    get() = gridSize.first < FULL_WIDTH_GRID_COLUMNS

abstract class Ki2ExtensionView(protected val extensionContext: Ki2ExtensionContext) {
    private var viewUpdateListener: Runnable? = null

    protected val context: Context
        get() = extensionContext.context

    protected val serviceClient: ServiceClient
        get() = extensionContext.serviceClient

    protected val karooTheme: KarooTheme
        get() {
            val nightModeFlags = context.resources
                .configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            return if (nightModeFlags == Configuration.UI_MODE_NIGHT_YES) KarooTheme.DARK else KarooTheme.WHITE
        }

    protected fun viewUpdated() {
        viewUpdateListener?.run()
    }

    protected fun updateOptionalHeaderTitle(rootView: View, titleView: TextView) {
        titleView.visibility = View.VISIBLE

        rootView.measure(
            View.MeasureSpec.makeMeasureSpec(rootView.measuredWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(rootView.measuredHeight, View.MeasureSpec.EXACTLY)
        )

        val availableWidth = titleView.measuredWidth -
                titleView.compoundPaddingLeft -
                titleView.compoundPaddingRight
        val title = titleView.transformationMethod
            ?.getTransformation(titleView.text, titleView)
            ?: titleView.text
        if (availableWidth <= 0 || ceil(Layout.getDesiredWidth(title, titleView.paint)) > availableWidth) {
            titleView.visibility = View.GONE
        }
    }

    protected abstract fun createView(layoutInflater: LayoutInflater, viewConfig: ViewConfig): View

    open fun dispose() {
        setViewUpdateListener(null)
    }

    fun setViewUpdateListener(listener: Runnable?) {
        viewUpdateListener = listener
    }

    fun createView(viewConfig: ViewConfig): View {
        return createView(LayoutInflater.from(context), viewConfig)
    }
}
