package com.valterc.ki2.karoo.extensions;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.valterc.ki2.R;

import org.xmlpull.v1.XmlPullParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import timber.log.Timber;

public final class KarooBonusActionDiscovery {

    public static final String ACTION_KAROO_EXTENSION = "io.hammerhead.karooext.KAROO_EXTENSION";
    public static final String META_DATA_EXTENSION_INFO = "io.hammerhead.karooext.EXTENSION_INFO";

    public static final String LIGHT_ON_KAROO_PACKAGE = "io.github.JaJaJim.lightonkaroo";
    public static final String LIGHT_ON_ACTION_TOGGLE = "io.github.JaJaJim.lightonkaroo.TOGGLE_LIGHTS";
    public static final String LIGHT_ON_ACTION_PRIMARY = "io.github.JaJaJim.lightonkaroo.TOGGLE_LIGHTS_LEFT";
    public static final String LIGHT_ON_ACTION_SECONDARY = "io.github.JaJaJim.lightonkaroo.TOGGLE_LIGHTS_RIGHT";

    private KarooBonusActionDiscovery() {
    }

    public static final class DiscoveredExtensionAction {
        private final String entryLabel;
        private final String payloadValue;
        private final boolean broadcastAction;

        public DiscoveredExtensionAction(
                @NonNull String entryLabel,
                @NonNull String payloadValue,
                boolean broadcastAction) {
            this.entryLabel = entryLabel;
            this.payloadValue = payloadValue;
            this.broadcastAction = broadcastAction;
        }

        @NonNull
        public String getEntryLabel() {
            return entryLabel;
        }

        @NonNull
        public String getPayloadValue() {
            return payloadValue;
        }

        public boolean isBroadcastAction() {
            return broadcastAction;
        }
    }

    @NonNull
    public static List<DiscoveredExtensionAction> discoverActions(@NonNull Context context) {
        List<DiscoveredExtensionAction> discovered = new ArrayList<>();
        PackageManager pm = context.getPackageManager();

        try {
            Intent queryIntent = new Intent(ACTION_KAROO_EXTENSION);
            List<ResolveInfo> services = queryExtensionServices(pm, queryIntent);

            for (ResolveInfo resolveInfo : services) {
                ServiceInfo serviceInfo = resolveInfo.serviceInfo;
                if (serviceInfo == null || context.getPackageName().equals(serviceInfo.packageName)) {
                    continue;
                }

                if (serviceInfo.metaData == null) {
                    continue;
                }

                int xmlResId = serviceInfo.metaData.getInt(META_DATA_EXTENSION_INFO, 0);
                if (xmlResId == 0) {
                    continue;
                }

                parseExtensionXml(pm, serviceInfo, xmlResId, discovered);
            }
        } catch (Exception e) {
            Timber.w(e, "Unable to query installed Karoo extensions for BonusActions");
        }

        if (isPackageInstalled(pm, LIGHT_ON_KAROO_PACKAGE)) {
            discovered.add(new DiscoveredExtensionAction(
                    context.getString(R.string.text_lightonkaroo_primary_toggle),
                    LIGHT_ON_ACTION_PRIMARY,
                    true));
            discovered.add(new DiscoveredExtensionAction(
                    context.getString(R.string.text_lightonkaroo_secondary_toggle),
                    LIGHT_ON_ACTION_SECONDARY,
                    true));
        }

        return discovered;
    }

    @SuppressWarnings("deprecation")
    @NonNull
    private static List<ResolveInfo> queryExtensionServices(@NonNull PackageManager pm, @NonNull Intent queryIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return pm.queryIntentServices(queryIntent, PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA));
        }
        return pm.queryIntentServices(queryIntent, PackageManager.GET_META_DATA);
    }

    @Nullable
    public static ComponentName findLightToggleBonusActionComponent(@NonNull Context context, @NonNull String[] outActionId) {
        List<DiscoveredExtensionAction> actions = discoverActions(context);
        for (DiscoveredExtensionAction action : actions) {
            if (action.isBroadcastAction()) {
                continue;
            }
            String payload = action.getPayloadValue();
            int separatorIndex = payload.indexOf(':');
            if (separatorIndex <= 0 || separatorIndex >= payload.length() - 1) {
                continue;
            }
            String componentString = payload.substring(0, separatorIndex);
            String actionId = payload.substring(separatorIndex + 1);
            String lowerId = actionId.toLowerCase(Locale.ROOT);
            if (lowerId.contains("light")) {
                ComponentName componentName = ComponentName.unflattenFromString(componentString);
                if (componentName != null) {
                    outActionId[0] = actionId;
                    return componentName;
                }
            }
        }
        return null;
    }

    public static boolean isLightOnKarooInstalled(@NonNull Context context) {
        return isPackageInstalled(context.getPackageManager(), LIGHT_ON_KAROO_PACKAGE);
    }

    @SuppressWarnings("deprecation")
    private static boolean isPackageInstalled(@NonNull PackageManager pm, @NonNull String packageName) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0));
            } else {
                pm.getPackageInfo(packageName, 0);
            }
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private static void parseExtensionXml(
            @NonNull PackageManager pm,
            @NonNull ServiceInfo serviceInfo,
            int xmlResId,
            @NonNull List<DiscoveredExtensionAction> outActions) {
        try {
            Resources extResources = pm.getResourcesForApplication(serviceInfo.applicationInfo);
            CharSequence fallbackAppLabel = serviceInfo.applicationInfo.loadLabel(pm);
            String extensionName = fallbackAppLabel != null ? fallbackAppLabel.toString().trim() : serviceInfo.packageName;
            ComponentName componentName = new ComponentName(serviceInfo.packageName, serviceInfo.name);

            XmlResourceParser parser = extResources.getXml(xmlResId);
            try {
                int eventType = parser.getEventType();
                while (eventType != XmlPullParser.END_DOCUMENT) {
                    if (eventType == XmlPullParser.START_TAG) {
                        String tagName = parser.getName();
                        if ("ExtensionInfo".equals(tagName)) {
                            String parsedDisplayName = resolveXmlAttributeString(extResources, parser, "displayName");
                            if (parsedDisplayName != null && !parsedDisplayName.isEmpty()) {
                                extensionName = parsedDisplayName;
                            }
                        } else if ("BonusAction".equals(tagName)) {
                            String actionId = resolveXmlAttributeString(extResources, parser, "actionId");
                            String displayName = resolveXmlAttributeString(extResources, parser, "displayName");
                            if (actionId != null && !actionId.isEmpty()) {
                                String actionTitle = (displayName != null && !displayName.isEmpty()) ? displayName : actionId;
                                String label = extensionName + ": " + actionTitle;
                                String payload = componentName.flattenToShortString() + ":" + actionId;
                                outActions.add(new DiscoveredExtensionAction(label, payload, false));
                            }
                        }
                    }
                    eventType = parser.next();
                }
            } finally {
                parser.close();
            }
        } catch (Exception e) {
            Timber.w(e, "Unable to parse EXTENSION_INFO XML for %s/%s", serviceInfo.packageName, serviceInfo.name);
        }
    }

    @Nullable
    private static String resolveXmlAttributeString(
            @NonNull Resources resources,
            @NonNull XmlResourceParser parser,
            @NonNull String attributeName) {
        for (int i = 0; i < parser.getAttributeCount(); i++) {
            if (attributeName.equals(parser.getAttributeName(i))) {
                int resId = parser.getAttributeResourceValue(i, 0);
                if (resId != 0) {
                    try {
                        return resources.getString(resId).trim();
                    } catch (Resources.NotFoundException ignored) {
                        // Fall back to raw attribute value
                    }
                }
                String raw = parser.getAttributeValue(i);
                return raw != null ? raw.trim() : null;
            }
        }
        return null;
    }
}
