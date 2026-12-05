package dev.pixelos.statusfold;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Space;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.function.Consumer;

final class FooterControls {
    private static final String TAG = "StatusNotificationFold";
    private static final String MODULE = "dev.pixelos.statusfold";
    private static final int SEGMENT_SIZE_DP = 48;
    private static final int FOOTER_BACKGROUND_INSET_DP = 4;
    private static final int SEGMENT_GAP_DP = 4;

    final Method finishInflation;
    final Method updateColors;
    private final Field historyButton;
    private final Field clearButton;
    private final Field startToEnd;
    private final Consumer<View> onToggle;
    private final Consumer<View> onAttached;
    private boolean loggedFailure;

    FooterControls(ClassLoader loader, Consumer<View> onToggle, Consumer<View> onAttached)
            throws ReflectiveOperationException {
        this.onToggle = onToggle;
        this.onAttached = onAttached;
        Class<?> footer = Class.forName(
                "com.android.systemui.statusbar.notification.footer.ui.view.FooterView", false, loader);
        Class<?> params = Class.forName("androidx.constraintlayout.widget.ConstraintLayout$LayoutParams",
                false, loader);
        finishInflation = footer.getMethod("onFinishInflate");
        updateColors = footer.getMethod("updateColors$2");
        historyButton = footer.getField("mHistoryButton");
        clearButton = footer.getField("mClearAllButton");
        startToEnd = params.getField("startToEnd");
    }

    void install(Object footer) {
        if (!(footer instanceof View footerView)) return;
        try {
            Button history = (Button) historyButton.get(footer);
            View clear = (View) clearButton.get(footer);
            if (!(history.getParent() instanceof ViewGroup parent) || parent instanceof Pill
                    || clear.getParent() != parent) return;
            ViewGroup.LayoutParams clearParams = clear.getLayoutParams();
            if (startToEnd.getInt(clearParams) != history.getId()) return;

            Context module = footerView.getContext().createPackageContext(MODULE, 0);
            int iconId = module.getResources().getIdentifier("status_notifications", "drawable", MODULE);
            if (iconId == 0) throw new IllegalStateException("Missing status notifications icon");
            Pill pill = new Pill(history, module.getDrawable(iconId));
            pill.status.setOnClickListener(view -> onToggle.accept(footerView));
            pill.setId(View.generateViewId());
            ViewGroup.LayoutParams params = history.getLayoutParams();
            int index = parent.indexOfChild(history);
            parent.removeViewAt(index);
            pill.addHistoryButton();
            parent.addView(pill, index, params);
            startToEnd.setInt(clearParams, pill.getId());
            clear.setLayoutParams(clearParams);
            pill.applyColors();
            pill.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View view) {
                    footerView.post(() -> onAttached.accept(footerView));
                }

                @Override
                public void onViewDetachedFromWindow(View view) {}
            });
            if (pill.isAttachedToWindow()) footerView.post(() -> onAttached.accept(footerView));
        } catch (ReflectiveOperationException | android.content.pm.PackageManager.NameNotFoundException
                | RuntimeException error) {
            logOnce(error);
        }
    }

    void refreshColors(Object footer) {
        Pill pill = findPill(footer);
        if (pill != null) pill.applyColors();
    }

    boolean bindState(Object footer, int count, boolean expanded) {
        Pill pill = findPill(footer);
        if (pill == null) return false;
        pill.bindState(count, expanded);
        return true;
    }

    private Pill findPill(Object footer) {
        if (footer == null) return null;
        try {
            View history = (View) historyButton.get(footer);
            return history != null && history.getParent() instanceof Pill pill ? pill : null;
        } catch (IllegalAccessException | RuntimeException error) {
            logOnce(error);
            return null;
        }
    }

    private void logOnce(Throwable error) {
        if (loggedFailure) return;
        loggedFailure = true;
        Log.w(TAG, "Unable to add the notification footer action", error);
    }

    private static final class Pill extends LinearLayout {
        final Button history;
        final ImageButton status;
        final Space gap;
        final int segmentSize;
        final int gapWidth;

        Pill(Button history, Drawable icon) {
            super(history.getContext());
            this.history = history;
            float density = getResources().getDisplayMetrics().density;
            segmentSize = Math.round(SEGMENT_SIZE_DP * density);
            gapWidth = Math.round(SEGMENT_GAP_DP * density);
            int backgroundInset = Math.round(FOOTER_BACKGROUND_INSET_DP * density);
            setOrientation(HORIZONTAL);
            setWillNotDraw(false);
            setClipToOutline(true);
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    Drawable background = view.getBackground();
                    if (background != null) background.getOutline(outline);
                    if (outline.canClip() && outline.getRadius() > 0f) return;
                    int height = view.getHeight();
                    if (height > 2 * backgroundInset) {
                        outline.setRoundRect(0, backgroundInset, view.getWidth(), height - backgroundInset,
                                height / 2f - backgroundInset);
                    }
                }
            });

            gap = new Space(getContext());
            status = new ImageButton(getContext());
            status.setScaleType(ImageView.ScaleType.CENTER);
            status.setPadding(0, 0, 0, 0);
            status.setMinimumWidth(0);
            status.setMinimumHeight(0);
            status.setImageDrawable(icon);
            status.setFocusable(true);
            bindState(0, false);
        }

        void addHistoryButton() {
            Drawable icon = history.getCompoundDrawablesRelative()[0];
            int horizontalPadding = icon == null ? 0 : Math.max(0, (segmentSize - icon.getIntrinsicWidth()) / 2);
            history.setMinWidth(0);
            history.setMinimumWidth(0);
            history.setPaddingRelative(horizontalPadding, 0, horizontalPadding, 0);
            history.setGravity(Gravity.CENTER);
            addView(history, new LayoutParams(segmentSize, LayoutParams.MATCH_PARENT));
            addView(gap, new LayoutParams(gapWidth, LayoutParams.MATCH_PARENT));
            addView(status, new LayoutParams(segmentSize, LayoutParams.MATCH_PARENT));
        }

        void applyColors() {
            Drawable nativeBackground = history.getBackground();
            if (nativeBackground != null && !(nativeBackground instanceof SegmentRipple)) {
                history.setBackground(null);
                setBackground(nativeBackground);
                setPadding(0, 0, 0, 0);
                invalidateOutline();
            }
            ColorStateList historyTint = history.getCompoundDrawableTintList();
            int ink = historyTint == null ? history.getCurrentTextColor() : historyTint.getDefaultColor();
            status.setImageTintList(ColorStateList.valueOf(ink));
            history.setBackground(new SegmentRipple(ink));
            status.setBackground(new SegmentRipple(ink));
            invalidate();
        }

        void bindState(int count, boolean expanded) {
            Locale locale = getResources().getConfiguration().getLocales().get(0);
            boolean chinese = "zh".equals(locale.getLanguage());
            String label = chinese ? (expanded ? "收起状态通知" : "展开状态通知")
                    : (expanded ? "Collapse status notifications" : "Expand status notifications");
            status.setContentDescription(label);
            status.setStateDescription(chinese ? count + " 条状态通知" : count + " status notifications");
            status.setEnabled(count > 0);
            status.setAlpha(count > 0 ? 1f : 0.4f);
            status.setSelected(expanded);
            status.setTooltipText(chinese ? "状态通知" : "Status notifications");
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            gap.setVisibility(history.getVisibility() == GONE ? GONE : INVISIBLE);
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }

        @Override
        public void draw(Canvas canvas) {
            int saved = canvas.save();
            if (gap.getVisibility() != GONE) {
                canvas.clipOutRect(gap.getLeft(), 0, gap.getRight(), getHeight());
            }
            super.draw(canvas);
            canvas.restoreToCount(saved);
        }
    }

    private static final class SegmentRipple extends RippleDrawable {
        SegmentRipple(int ink) {
            super(ColorStateList.valueOf(Color.argb(38, Color.red(ink), Color.green(ink), Color.blue(ink))), null,
                    new ColorDrawable(Color.WHITE));
        }
    }
}
