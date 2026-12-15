package com.valterc.ki2.input;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.RemoteException;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.valterc.ki2.R;
import com.valterc.ki2.data.lights.BikeLightCommand;
import com.valterc.ki2.karoo.Ki2ExtensionContext;
import com.valterc.ki2.karoo.extensions.KarooBonusActionDiscovery;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.hammerhead.karooext.aidl.IKarooExtension;
import io.hammerhead.karooext.models.InRideAlert;
import timber.log.Timber;

public class BikeLightAndExtensionHandler {

    private final Ki2ExtensionContext extensionContext;
    private final Handler mainHandler;
    private final Map<ComponentName, BoundExtensionConnection> boundExtensions;
    private boolean disposed;

    public BikeLightAndExtensionHandler(@NonNull Ki2ExtensionContext extensionContext) {
        this.extensionContext = extensionContext;
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.boundExtensions = new HashMap<>();
    }

    public void handleBikeLightCommand(@NonNull BikeLightCommand command) {
        int commandedCount = extensionContext.getServiceClient().sendBikeLightCommand(command);
        if (commandedCount > 0) {
            showLightAlert(getCommandFeedbackResId(command));
            return;
        }

        Context context = extensionContext.getContext();
        if (command == BikeLightCommand.TOGGLE || command == BikeLightCommand.CYCLE_MODE) {
            String[] outActionId = new String[1];
            ComponentName bonusComponent = KarooBonusActionDiscovery.findLightToggleBonusActionComponent(context, outActionId);
            if (bonusComponent != null && outActionId[0] != null) {
                invokeExtensionBonusAction(bonusComponent, outActionId[0]);
                return;
            }

            if (KarooBonusActionDiscovery.isLightOnKarooInstalled(context)) {
                executeBroadcastAction(KarooBonusActionDiscovery.LIGHT_ON_ACTION_TOGGLE);
                return;
            }
        }

        showLightAlert(R.string.text_no_bike_light_connected);
    }

    public void executeBonusAction(@Nullable String payload) {
        if (payload == null || payload.isEmpty()) {
            return;
        }

        int separatorIndex = payload.indexOf(':');
        if (separatorIndex <= 0 || separatorIndex >= payload.length() - 1) {
            Timber.w("Invalid extension bonus action payload: %s", payload);
            return;
        }

        String componentString = payload.substring(0, separatorIndex);
        String actionId = payload.substring(separatorIndex + 1);
        ComponentName componentName = ComponentName.unflattenFromString(componentString);
        if (componentName == null) {
            Timber.w("Unable to resolve component from bonus action payload: %s", payload);
            return;
        }

        invokeExtensionBonusAction(componentName, actionId);
    }

    public void executeBroadcastAction(@Nullable String intentAction) {
        if (intentAction == null || intentAction.isEmpty()) {
            return;
        }

        try {
            Intent intent = new Intent(intentAction);
            if (intentAction.startsWith(KarooBonusActionDiscovery.LIGHT_ON_KAROO_PACKAGE + ".")) {
                intent.setPackage(KarooBonusActionDiscovery.LIGHT_ON_KAROO_PACKAGE);
            }
            intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
            extensionContext.getContext().sendBroadcast(intent);
            Timber.i("Dispatched extension broadcast action: %s", intentAction);
        } catch (Exception e) {
            Timber.e(e, "Unable to dispatch extension broadcast action: %s", intentAction);
        }
    }

    private void invokeExtensionBonusAction(@NonNull ComponentName componentName, @NonNull String actionId) {
        mainHandler.post(() -> {
            if (disposed) {
                return;
            }

            BoundExtensionConnection existing = boundExtensions.get(componentName);
            if (existing != null) {
                existing.dispatchOrQueue(actionId);
                return;
            }

            BoundExtensionConnection connection = new BoundExtensionConnection(componentName);
            connection.dispatchOrQueue(actionId);

            Intent bindIntent = new Intent(KarooBonusActionDiscovery.ACTION_KAROO_EXTENSION);
            bindIntent.setComponent(componentName);

            boolean bound = false;
            try {
                bound = extensionContext.getContext().bindService(bindIntent, connection, Context.BIND_AUTO_CREATE);
            } catch (Exception e) {
                Timber.e(e, "Failed to bind to Karoo extension %s", componentName);
            }

            if (bound) {
                boundExtensions.put(componentName, connection);
            } else {
                Timber.w("Could not bind to Karoo extension %s for bonus action %s", componentName, actionId);
                try {
                    extensionContext.getContext().unbindService(connection);
                } catch (Exception ignored) {
                    // Not bound
                }
            }
        });
    }

    public void dispose() {
        mainHandler.post(() -> {
            disposed = true;
            for (BoundExtensionConnection connection : boundExtensions.values()) {
                try {
                    extensionContext.getContext().unbindService(connection);
                } catch (Exception ignored) {
                    // Ignore already unbound
                }
            }
            boundExtensions.clear();
        });
    }

    private void showLightAlert(@StringRes int messageResId) {
        Context context = extensionContext.getContext();
        extensionContext.getKarooSystem().dispatch(
                new InRideAlert(
                        "ki2-bike-lights",
                        R.drawable.ic_light,
                        context.getString(R.string.text_bike_lights),
                        context.getString(messageResId),
                        2500L,
                        R.color.ki2_surface,
                        R.color.ki2_text_primary));
    }

    @StringRes
    private static int getCommandFeedbackResId(@NonNull BikeLightCommand command) {
        return switch (command) {
            case STEADY_HIGH -> R.string.text_bike_lights_status_steady_high;
            case STEADY_LOW -> R.string.text_bike_lights_status_steady_low;
            case FLASH -> R.string.text_bike_lights_status_flash;
            case CYCLE_MODE -> R.string.text_bike_lights_status_next_mode;
            case OFF -> R.string.text_bike_lights_status_off;
            default -> R.string.text_bike_lights_status_toggled;
        };
    }

    private final class BoundExtensionConnection implements ServiceConnection {
        private final ComponentName componentName;
        private final List<String> pendingActionIds = new ArrayList<>();
        private IKarooExtension extensionBinder;

        BoundExtensionConnection(ComponentName componentName) {
            this.componentName = componentName;
        }

        void dispatchOrQueue(String actionId) {
            if (extensionBinder != null) {
                try {
                    extensionBinder.onBonusAction(actionId);
                    Timber.i("Invoked onBonusAction(%s) on %s", actionId, componentName);
                    return;
                } catch (RemoteException e) {
                    Timber.w(e, "RemoteException invoking onBonusAction(%s) on %s", actionId, componentName);
                    extensionBinder = null;
                }
            }
            pendingActionIds.add(actionId);
        }

        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            mainHandler.post(() -> {
                if (disposed) {
                    return;
                }

                extensionBinder = IKarooExtension.Stub.asInterface(service);
                List<String> actionsToRun = new ArrayList<>(pendingActionIds);
                pendingActionIds.clear();

                for (String actionId : actionsToRun) {
                    try {
                        extensionBinder.onBonusAction(actionId);
                        Timber.i("Invoked queued onBonusAction(%s) on %s", actionId, componentName);
                    } catch (Exception e) {
                        Timber.e(e, "Unable to invoke onBonusAction(%s) on %s", actionId, componentName);
                    }
                }
            });
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            mainHandler.post(() -> {
                extensionBinder = null;
                boundExtensions.remove(componentName);
                try {
                    extensionContext.getContext().unbindService(this);
                } catch (Exception ignored) {
                    // Already unbound
                }
            });
        }

        @Override
        public void onBindingDied(ComponentName name) {
            onServiceDisconnected(name);
        }
    }
}
