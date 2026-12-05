package dev.pixelos.statusfold;

import android.service.notification.StatusBarNotification;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

final class NotificationActions {
    private static final String TAG = "StatusNotificationFold";
    private static final String ROW = "com.android.systemui.statusbar.notification.row.";
    private final Object buttonTag = new Object();
    private final Object groupButtonTag = new Object();
    final Method bindGuts;
    private final Field rowAdapter;
    private final Field rowGuts;
    private final Field rowParent;
    private final Method getRecord;
    private final Method getChildren;
    private final Method closeControls;
    private final List<Class<?>> settingsPanels;
    private final ChannelRules rules;
    private final Consumer<View> refresh;
    private boolean loggedFailure;

    NotificationActions(ClassLoader loader, ChannelRules rules, Consumer<View> refresh)
            throws ReflectiveOperationException {
        this.rules = rules;
        this.refresh = refresh;
        Class<?> row = Class.forName(ROW + "ExpandableNotificationRow", false, loader);
        Class<?> guts = Class.forName(ROW + "NotificationGuts", false, loader);
        Class<?> manager = Class.forName(ROW + "NotificationGutsManager", false, loader);
        Class<?> menuItem = Class.forName(
                "com.android.systemui.plugins.statusbar.NotificationMenuRowPlugin$MenuItem", false, loader);
        bindGuts = manager.getMethod("bindGuts", row, menuItem);
        rowAdapter = row.getField("mEntryAdapter");
        rowGuts = row.getField("mGuts");
        rowParent = row.getField("mNotificationParent");
        getRecord = rowAdapter.getType().getMethod("getSbn");
        getChildren = row.getMethod("getAttachedChildren");
        closeControls = guts.getMethod("closeControls", View.class, boolean.class);
        settingsPanels = List.of(Class.forName(ROW + "NotificationInfo", false, loader),
                Class.forName(ROW + "NotificationConversationInfo", false, loader),
                Class.forName(ROW + "PartialConversationInfo", false, loader));
    }

    void update(Object row) {
        try {
            if (!(rowGuts.get(row) instanceof ViewGroup container)
                    || !(container.getChildAt(0) instanceof LinearLayout panel)
                    || panel.getOrientation() != LinearLayout.VERTICAL
                    || settingsPanels.stream().noneMatch(type -> type.isInstance(panel))) return;

            Object parent = rowParent.get(row);
            Object root = row;
            while (parent != null) {
                root = parent;
                parent = rowParent.get(root);
            }
            Set<String> channels = new LinkedHashSet<>();
            collectChannels(row, channels);
            boolean summary = getChildren.invoke(row) instanceof List<?> children && !children.isEmpty();
            bindButton(panel, container, buttonTag, 0, channels, summary);

            Set<String> groupChannels = new LinkedHashSet<>();
            if (root != row) {
                collectChannels(root, groupChannels);
                if (groupChannels.equals(channels)) groupChannels.clear();
            }
            bindButton(panel, container, groupButtonTag, 1, groupChannels, true);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            logOnce(error);
        }
    }

    private void collectChannels(Object row, Set<String> channels) throws ReflectiveOperationException {
        if (getChildren.invoke(row) instanceof List<?> children && !children.isEmpty()) {
            for (Object child : children) collectChannels(child, channels);
            return;
        }
        Object adapter = rowAdapter.get(row);
        if (adapter != null && getRecord.invoke(adapter) instanceof StatusBarNotification notification) {
            channels.add(ChannelRules.key(notification));
        }
    }

    private void bindButton(LinearLayout panel, ViewGroup container, Object tag, int offset,
            Set<String> channels, boolean wholeGroup) {
        View previous = panel.findViewWithTag(tag);
        if (channels.isEmpty()) {
            if (previous != null) panel.removeView(previous);
            return;
        }
        Button button = previous instanceof Button existing ? existing : addButton(panel, tag, offset);
        boolean folded = channels.stream().allMatch(key -> rules.isFolded(panel.getContext(), key));
        Locale locale = panel.getResources().getConfiguration().getLocales().get(0);
        if ("zh".equals(locale.getLanguage())) {
            button.setText(wholeGroup ? (folded ? "整组移回主列表" : "收纳整组到状态通知")
                    : (folded ? "移回主列表" : "收纳到状态通知"));
        } else {
            button.setText(wholeGroup ? (folded ? "Move group to main list" : "Fold entire group")
                    : (folded ? "Move to main list" : "Fold this notification channel"));
        }
        button.setOnClickListener(clicked -> {
            rules.setFolded(panel.getContext(), channels, !folded);
            View root = panel.getRootView();
            try {
                closeControls.invoke(container, clicked, false);
            } catch (ReflectiveOperationException | RuntimeException error) {
                logOnce(error);
            }
            root.postDelayed(() -> refresh.accept(root), 280);
        });
    }

    private Button addButton(LinearLayout panel, Object tag, int offset) {
        Button button = new Button(panel.getContext(), null, android.R.attr.borderlessButtonStyle);
        button.setTag(tag);
        button.setAllCaps(false);
        int targetHeight = Math.round(48 * panel.getResources().getDisplayMetrics().density);
        button.setMinimumHeight(targetHeight);
        String pkg = panel.getContext().getPackageName();
        int primaryColor = panel.getResources().getIdentifier("materialColorPrimary", "color", pkg);
        if (primaryColor != 0) {
            button.setTextColor(panel.getContext().getColorStateList(primaryColor));
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.gravity = Gravity.START;
        int headerId = panel.getResources().getIdentifier("header", "id", pkg);
        int headerIndex = panel.indexOfChild(panel.findViewById(headerId));
        panel.addView(button, Math.min(headerIndex + 1 + offset, panel.getChildCount()), params);
        return button;
    }

    private void logOnce(Throwable error) {
        if (loggedFailure) return;
        loggedFailure = true;
        Log.w(TAG, "Unable to attach the notification channel action", error);
    }
}
