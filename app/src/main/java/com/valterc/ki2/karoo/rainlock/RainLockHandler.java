package com.valterc.ki2.karoo.rainlock;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.valterc.ki2.R;
import com.valterc.ki2.karoo.Ki2ExtensionContext;

import io.hammerhead.karooext.models.InRideAlert;
import io.hammerhead.karooext.models.SystemNotification;
import timber.log.Timber;

public class RainLockHandler {

    private static final String NOTIFICATION_ID_PERMISSION = "ki2-rain-lock-permission";
    private static final String ALERT_ID_RAIN_LOCK = "ki2-rain-lock";
    private static final int NOTIFICATION_ID_FOREGROUND = 0x103;

    private static final float BADGE_ALPHA_ACTIVE = 1.0f;
    private static final float BADGE_ALPHA_IDLE = 0.35f;
    private static final long BADGE_DIM_DELAY_MS = 2500L;
    private static final long SLIDER_AUTO_HIDE_DELAY_MS = 3500L;
    private static final float UNLOCK_PROGRESS_THRESHOLD = 0.85f;

    private final Ki2ExtensionContext extensionContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Nullable
    private View overlayRoot;
    @Nullable
    private View badgeView;
    @Nullable
    private FrameLayout sliderTrackView;
    @Nullable
    private View sliderThumbView;

    @Nullable
    private Service hostService;
    private boolean locked;
    private boolean receiverRegistered;
    private boolean draggingThumb;
    private float dragStartRawX;

    private final Runnable dimBadgeRunnable = () -> {
        if (badgeView != null && locked) {
            badgeView.setAlpha(BADGE_ALPHA_IDLE);
        }
    };

    private final Runnable hideSliderRunnable = this::hideSlider;

    private final BroadcastReceiver rideStopReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            disable(false);
        }
    };

    public RainLockHandler(@NonNull Ki2ExtensionContext extensionContext) {
        this.extensionContext = extensionContext;
    }

    public void attachService(@NonNull Service service) {
        this.hostService = service;
        if (!receiverRegistered) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                service.registerReceiver(
                        rideStopReceiver,
                        new IntentFilter("io.hammerhead.hx.intent.action.RIDE_STOP"),
                        Context.RECEIVER_EXPORTED
                );
            } else {
                service.registerReceiver(
                        rideStopReceiver,
                        new IntentFilter("io.hammerhead.hx.intent.action.RIDE_STOP")
                );
            }
            receiverRegistered = true;
        }
    }

    public void dispose() {
        disable(false);
        Service service = hostService;
        hostService = null;
        if (receiverRegistered && service != null) {
            try {
                service.unregisterReceiver(rideStopReceiver);
            } catch (Exception e) {
                Timber.w(e, "Unable to unregister Rain Lock ride stop receiver");
            }
            receiverRegistered = false;
        }
    }

    public void toggle() {
        mainHandler.post(() -> {
            if (locked) {
                disableInternal(true);
            } else {
                enableInternal(true);
            }
        });
    }

    public void enable(boolean notifyUser) {
        mainHandler.post(() -> enableInternal(notifyUser));
    }

    private void enableInternal(boolean notifyUser) {
        if (locked) {
            pulseBadge();
            return;
        }

        Context context = extensionContext.getContext();
        if (!Settings.canDrawOverlays(context)) {
            notifyMissingOverlayPermission(context);
            return;
        }

        WindowManager windowManager = context.getSystemService(WindowManager.class);
        if (windowManager == null) {
            return;
        }

        if (!attachOverlayView(context, windowManager)) {
            return;
        }

        promoteForegroundService();
        locked = true;
        pulseBadge();

        if (notifyUser) {
            extensionContext.getAudioManager().playSingleBeep(false);
            dispatchRainLockAlert(R.string.text_rain_lock_enabled);
        }
    }

    public void disable(boolean notifyUser) {
        mainHandler.post(() -> disableInternal(notifyUser));
    }

    private void disableInternal(boolean notifyUser) {
        mainHandler.removeCallbacks(dimBadgeRunnable);
        mainHandler.removeCallbacks(hideSliderRunnable);
        draggingThumb = false;

        boolean wasLocked = locked;
        locked = false;

        detachOverlayView();
        cancelForegroundNotification();

        if (wasLocked && notifyUser) {
            extensionContext.getAudioManager().playDoubleBeep(false);
            dispatchRainLockAlert(R.string.text_rain_lock_disabled);
        }
    }

    @SuppressLint({"InflateParams", "ClickableViewAccessibility"})
    private boolean attachOverlayView(@NonNull Context context, @NonNull WindowManager windowManager) {
        if (overlayRoot != null) {
            return true;
        }

        View root = LayoutInflater.from(context).inflate(R.layout.view_rain_lock_overlay, null);
        View badge = root.findViewById(R.id.linearlayout_rain_lock_badge);
        FrameLayout sliderTrack = root.findViewById(R.id.framelayout_rain_lock_slider_track);
        View sliderThumb = root.findViewById(R.id.framelayout_rain_lock_slider_thumb);

        root.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                pulseBadge();
            }
            return true;
        });

        badge.setOnClickListener(v -> {
            pulseBadge();
            showSlider();
        });

        sliderTrack.setOnTouchListener((v, event) -> handleSliderTouch(sliderTrack, sliderThumb, event));

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.START;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }

        try {
            windowManager.addView(root, params);
            this.overlayRoot = root;
            this.badgeView = badge;
            this.sliderTrackView = sliderTrack;
            this.sliderThumbView = sliderThumb;
            return true;
        } catch (Exception e) {
            Timber.e(e, "Unable to attach Rain Lock overlay");
            return false;
        }
    }

    private void detachOverlayView() {
        View root = overlayRoot;
        overlayRoot = null;
        badgeView = null;
        sliderTrackView = null;
        sliderThumbView = null;

        if (root != null) {
            WindowManager windowManager = extensionContext.getContext().getSystemService(WindowManager.class);
            if (windowManager != null) {
                try {
                    windowManager.removeView(root);
                } catch (Exception e) {
                    Timber.w(e, "Unable to remove Rain Lock overlay");
                }
            }
        }
    }

    private boolean handleSliderTouch(@NonNull FrameLayout track, @NonNull View thumb, @NonNull MotionEvent event) {
        int maxSlide = track.getWidth() - track.getPaddingLeft() - track.getPaddingRight() - thumb.getWidth();
        if (maxSlide <= 0) {
            return true;
        }

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (event.getX() <= thumb.getRight() + 24f) {
                    draggingThumb = true;
                    dragStartRawX = event.getRawX();
                    mainHandler.removeCallbacks(hideSliderRunnable);
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if (!draggingThumb) {
                    return true;
                }
                float deltaX = Math.max(0f, Math.min(maxSlide, event.getRawX() - dragStartRawX));
                thumb.setTranslationX(deltaX);
                if (deltaX >= maxSlide * UNLOCK_PROGRESS_THRESHOLD) {
                    draggingThumb = false;
                    thumb.setTranslationX(0f);
                    disable(true);
                }
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                draggingThumb = false;
                thumb.setTranslationX(0f);
                scheduleHideSlider();
                return true;

            default:
                return true;
        }
    }

    private void pulseBadge() {
        if (badgeView != null) {
            badgeView.setAlpha(BADGE_ALPHA_ACTIVE);
            mainHandler.removeCallbacks(dimBadgeRunnable);
            mainHandler.postDelayed(dimBadgeRunnable, BADGE_DIM_DELAY_MS);
        }
    }

    private void showSlider() {
        if (sliderTrackView != null && sliderThumbView != null) {
            sliderThumbView.setTranslationX(0f);
            sliderTrackView.setVisibility(View.VISIBLE);
            scheduleHideSlider();
        }
    }

    private void scheduleHideSlider() {
        mainHandler.removeCallbacks(hideSliderRunnable);
        mainHandler.postDelayed(hideSliderRunnable, SLIDER_AUTO_HIDE_DELAY_MS);
    }

    private void hideSlider() {
        draggingThumb = false;
        if (sliderThumbView != null) {
            sliderThumbView.setTranslationX(0f);
        }
        if (sliderTrackView != null) {
            sliderTrackView.setVisibility(View.GONE);
        }
    }

    private void dispatchRainLockAlert(int detailResId) {
        Context context = extensionContext.getContext();
        extensionContext.getKarooSystem().dispatch(
                new InRideAlert(
                        ALERT_ID_RAIN_LOCK,
                        R.drawable.ic_lock,
                        context.getString(R.string.text_rain_lock),
                        context.getString(detailResId),
                        2500L,
                        R.color.ki2_surface,
                        R.color.ki2_text_primary
                )
        );
    }

    private void notifyMissingOverlayPermission(@NonNull Context context) {
        extensionContext.getKarooSystem().dispatch(
                new SystemNotification(
                        NOTIFICATION_ID_PERMISSION,
                        context.getString(R.string.text_rain_lock_permission_needed),
                        null,
                        context.getString(R.string.text_rain_lock),
                        SystemNotification.Style.ERROR,
                        null,
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION
                )
        );
        dispatchRainLockAlert(R.string.text_rain_lock_permission_needed);
    }

    private void promoteForegroundService() {
        Service service = hostService;
        if (service == null) {
            return;
        }
        NotificationManager notificationManager = service.getSystemService(NotificationManager.class);
        if (notificationManager == null) {
            return;
        }

        NotificationChannel channel = new NotificationChannel(
                "foreground-service",
                service.getString(R.string.text_notification_channel_foreground),
                NotificationManager.IMPORTANCE_MIN
        );
        notificationManager.createNotificationChannel(channel);

        Notification notification = new NotificationCompat.Builder(service, channel.getId())
                .setOngoing(true)
                .setContentTitle(service.getString(R.string.app_name))
                .setContentText(service.getString(R.string.text_rain_lock_enabled))
                .setSmallIcon(R.drawable.ic_icon)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setCategory(Notification.CATEGORY_SERVICE)
                .build();

        try {
            service.startForeground(NOTIFICATION_ID_FOREGROUND, notification);
        } catch (Exception e) {
            Timber.w(e, "Unable to promote foreground service for Rain Lock");
        }
    }

    private void cancelForegroundNotification() {
        Service service = hostService;
        if (service == null) {
            return;
        }
        NotificationManager notificationManager = service.getSystemService(NotificationManager.class);
        if (notificationManager != null) {
            notificationManager.cancel(NOTIFICATION_ID_FOREGROUND);
        }
    }
}
