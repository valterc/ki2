package com.valterc.ki2.karoo.datatypes.visual

import com.valterc.ki2.karoo.Ki2ExtensionContext
import com.valterc.ki2.karoo.datatypes.RenderedVisualDataType
import com.valterc.ki2.karoo.views.GearsDetailedExtensionView
import com.valterc.ki2.karoo.views.GearsExtensionView
import com.valterc.ki2.karoo.views.Ki2ExtensionView
import com.valterc.ki2.karoo.views.isHalfWidth
import io.hammerhead.karooext.models.ViewConfig

@Suppress("unused")
class GearsDetailedVisualDataType(
    extensionContext: Ki2ExtensionContext
) : RenderedVisualDataType("DATATYPE_VISUAL_GEARS_DETAILED", extensionContext,
    { context, viewConfig -> createExtensionView(context, viewConfig) }) {

    companion object {
        // Detailed gearing does not fit in half width views, use the regular gears view instead.
        internal fun createExtensionView(extensionContext: Ki2ExtensionContext, viewConfig: ViewConfig): Ki2ExtensionView =
            if (viewConfig.isHalfWidth) GearsExtensionView(extensionContext) else GearsDetailedExtensionView(extensionContext)
    }
}
