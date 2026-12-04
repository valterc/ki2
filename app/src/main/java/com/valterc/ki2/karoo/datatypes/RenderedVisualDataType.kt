package com.valterc.ki2.karoo.datatypes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import com.valterc.ki2.R
import com.valterc.ki2.karoo.Ki2ExtensionContext
import com.valterc.ki2.karoo.views.Ki2ExtensionView
import io.hammerhead.karooext.extension.DataTypeImpl
import io.hammerhead.karooext.internal.ViewEmitter
import io.hammerhead.karooext.models.ShowCustomStreamState
import io.hammerhead.karooext.models.UpdateGraphicConfig
import io.hammerhead.karooext.models.ViewConfig
import androidx.core.graphics.createBitmap

@Suppress("unused")
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
open class RenderedVisualDataType(
    dataTypeId: String,
    private val extensionContext: Ki2ExtensionContext,
    private val extensionViewProvider: (Ki2ExtensionContext, ViewConfig) -> Ki2ExtensionView
) : DataTypeImpl(extensionContext.extension, dataTypeId) {

    constructor(
        dataTypeId: String,
        extensionContext: Ki2ExtensionContext,
        extensionViewProvider: (Ki2ExtensionContext) -> Ki2ExtensionView
    ) : this(dataTypeId, extensionContext, { context, _ -> extensionViewProvider(context) })

    private val glance = GlanceRemoteViews()

    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        val emitter = ThrottledViewEmitter(emitter)
        val extensionView = extensionViewProvider(extensionContext, config)
        val view = extensionView.createView(config)
        val remoteViews = RemoteViews(context.packageName, R.layout.remote_view_image)

        val bitmap = createBitmap(config.viewSize.first, config.viewSize.second)
        val canvas = Canvas(bitmap)

        emitter.onNext(UpdateGraphicConfig(showHeader = false))
        emitter.onNext(ShowCustomStreamState(message = "", color = null))

        renderView(bitmap, view, config, canvas)
        remoteViews.setImageViewBitmap(R.id.imageView_remote, bitmap)
        emitter.updateView(remoteViews)

        extensionView.setViewUpdateListener {
            renderView(bitmap, view, config, canvas)
            remoteViews.setImageViewBitmap(R.id.imageView_remote, bitmap)
            emitter.updateView(remoteViews)
        }

        emitter.setCancellable {
            extensionView.dispose()
        }
    }

    private fun renderView(
        bitmap: Bitmap,
        view: View,
        config: ViewConfig,
        canvas: Canvas
    ) {
        bitmap.eraseColor(Color.TRANSPARENT)
        view.forceLayout()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(
                config.viewSize.first,
                View.MeasureSpec.EXACTLY
            ),
            View.MeasureSpec.makeMeasureSpec(
                config.viewSize.second,
                View.MeasureSpec.EXACTLY
            )
        )
        view.layout(view.left, view.top, view.right, view.bottom)
        view.draw(canvas)
    }

}