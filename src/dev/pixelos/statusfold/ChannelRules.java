package dev.pixelos.statusfold;

import android.app.NotificationChannel;
import android.content.Context;
import android.content.SharedPreferences;
import android.service.notification.StatusBarNotification;
import java.util.Collection;

final class ChannelRules {
    private SharedPreferences choices;

    boolean matches(Context context, StatusBarNotification record) {
        return record != null && isFolded(context, key(record));
    }

    boolean isFolded(Context context, String key) {
        return choices(context).getBoolean(key, false);
    }

    void setFolded(Context context, Collection<String> keys, boolean folded) {
        SharedPreferences.Editor edit = choices(context).edit();
        for (String key : keys) {
            edit.putBoolean(key, folded);
        }
        edit.apply();
    }

    private SharedPreferences choices(Context context) {
        if (choices == null) {
            choices = context.createDeviceProtectedStorageContext()
                    .getSharedPreferences("dev.pixelos.statusfold.channels", Context.MODE_PRIVATE);
        }
        return choices;
    }

    static String key(StatusBarNotification record) {
        String channel = record.getNotification().getChannelId();
        if (channel == null) channel = NotificationChannel.DEFAULT_CHANNEL_ID;
        return ChannelKey.forNotification(record.getUserId(), record.getPackageName(), channel);
    }
}
