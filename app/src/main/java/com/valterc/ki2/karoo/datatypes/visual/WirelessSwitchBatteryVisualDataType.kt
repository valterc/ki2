package com.valterc.ki2.karoo.datatypes.visual

import com.valterc.ki2.karoo.Ki2ExtensionContext
import com.valterc.ki2.karoo.datatypes.RenderedVisualDataType
import com.valterc.ki2.karoo.views.WirelessSwitchBatteriesExtensionView

class WirelessSwitchBatteryVisualDataType(extensionContext: Ki2ExtensionContext) :
    RenderedVisualDataType("DATATYPE_VISUAL_WIRELESS_SWITCH_BATTERY", extensionContext,
        { WirelessSwitchBatteriesExtensionView(extensionContext, showLowestBatteryOnly = true) })
