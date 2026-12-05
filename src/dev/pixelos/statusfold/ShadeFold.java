package dev.pixelos.statusfold;

import android.service.notification.StatusBarNotification;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

final class ShadeFold {
    private static final String TAG = "StatusNotificationFold";
    private static final String NOTIF = "com.android.systemui.statusbar.notification.";
    private static final String COLLECTION = NOTIF + "collection.";
    private static final String RENDER = COLLECTION + "render.";
    private static final String STACK = NOTIF + "stack.";

    final Method applyList;
    final Method buildSpec;
    final Method setExpanded;
    final Method setStatusBarState;
    final Method requestTopRoundness;
    final Method requestBottomRoundness;
    final Method getGapHeightForChild;
    final FooterControls footerControls;
    private final Method scheduleRebuild;
    private final Method resolveRow;
    private final Method resolveBundle;
    private final Method representative;
    private final Method groupChildren;
    private final Method sectionHeader;
    private final Method showHeader;
    private final Method controllerView;
    private final Method roundCard;
    private final Method resetCard;
    private final Field rootContainer;
    private final Field containerParent;
    private final Field stackView;
    private final Field footerView;
    private final Field shadeState;
    private final Field nodes;
    private final Field nodeController;
    private final Field viewBarn;
    private final Field bundleBarn;
    private final Field bundleChildren;
    private final Field sbn;
    private final Field attachState;
    private final Field attachedSection;
    private final Field sectioner;
    private final Class<?> rootType;
    private final Class<?> entryType;
    private final Class<?> groupType;
    private final Class<?> bundleType;
    private final Class<?> rowType;
    private final Class<?> nodeType;
    private final Class<?> headerType;
    private final Constructor<?> newNode;
    private final ChannelRules rules;
    private final Object cornerSource;
    private final Set<Object> layoutCornerSources = identitySet();
    private final Set<View> groupedRows = Collections.newSetFromMap(new WeakHashMap<>());

    private final Map<ViewGroup, GroupState> groups = new WeakHashMap<>();
    private WeakReference<Object> listBuilder = new WeakReference<>(null);
    private boolean loggedFailure;

    ShadeFold(ClassLoader loader, ChannelRules rules) throws ReflectiveOperationException {
        this.rules = rules;
        Class<?> specBuilder = Class.forName(RENDER + "NodeSpecBuilder", false, loader);
        Class<?> spec = Class.forName(RENDER + "NodeSpecImpl", false, loader);
        Class<?> builder = Class.forName(COLLECTION + "ShadeListBuilder", false, loader);
        Class<?> pipelineEntry = Class.forName(COLLECTION + "PipelineEntry", false, loader);
        Class<?> listEntry = Class.forName(COLLECTION + "ListEntry", false, loader);
        Class<?> listContainer = Class.forName(
                STACK + "NotificationStackScrollLayoutController$NotificationListContainerImpl", false, loader);
        Class<?> controller = Class.forName(STACK + "NotificationStackScrollLayoutController", false, loader);
        Class<?> stack = Class.forName(STACK + "NotificationStackScrollLayout", false, loader);
        Class<?> sections = Class.forName(STACK + "NotificationSectionsManager", false, loader);
        Class<?> algorithm = Class.forName(STACK + "StackScrollAlgorithm", false, loader);
        Class<?> expandable = Class.forName(NOTIF + "row.ExpandableView", false, loader);
        Class<?> barn = Class.forName(RENDER + "NotifViewBarn", false, loader);
        Class<?> bundles = Class.forName(RENDER + "BundleBarn", false, loader);
        Class<?> state = Class.forName(COLLECTION + "ListAttachState", false, loader);
        Class<?> section = Class.forName(COLLECTION + "listbuilder.NotifSection", false, loader);
        Class<?> sectionerType = Class.forName(COLLECTION + "listbuilder.pluggable.NotifSectioner", false, loader);
        rootType = Class.forName(RENDER + "RootNodeController", false, loader);
        nodeType = Class.forName(RENDER + "NodeController", false, loader);
        entryType = Class.forName(COLLECTION + "NotificationEntry", false, loader);
        groupType = Class.forName(COLLECTION + "GroupEntry", false, loader);
        bundleType = Class.forName(COLLECTION + "BundleEntry", false, loader);
        rowType = Class.forName(NOTIF + "row.ExpandableNotificationRow", false, loader);
        headerType = Class.forName(STACK + "SectionHeaderView", false, loader);
        Class<?> roundable = Class.forName(NOTIF + "Roundable", false, loader);
        Class<?> sourceType = Class.forName(NOTIF + "SourceType$Companion$from$1", false, loader);
        Class<?> decor = Class.forName(NOTIF + "row.StackScrollerDecorView", false, loader);

        applyList = method(builder, "applyNewNotifList");
        scheduleRebuild = method(builder, "scheduleRebuild", int.class, boolean.class);
        buildSpec = method(specBuilder, "buildNodeSpec", nodeType, List.class);
        setExpanded = method(stack, "setIsExpanded", boolean.class);
        setStatusBarState = method(stack, "setStatusBarState", int.class);
        resolveRow = method(barn, "requireNodeController", pipelineEntry);
        resolveBundle = method(bundles, "requireNodeController", bundleType);
        representative = method(listEntry, "getRepresentativeEntry");
        groupChildren = method(groupType, "getRawChildren");
        sectionHeader = method(sectionerType, "getHeaderNodeController");
        showHeader = method(decor, "setContentVisibleAnimated", boolean.class);
        controllerView = method(nodeType, "getView");
        roundCard = method(roundable, "requestRoundness", float.class, float.class, sourceType, boolean.class);
        resetCard = method(roundable, "requestRoundnessReset", sourceType);
        requestTopRoundness = method(roundable, "requestTopRoundness", float.class, sourceType, boolean.class);
        requestBottomRoundness = method(roundable, "requestBottomRoundness", float.class, sourceType, boolean.class);
        getGapHeightForChild = method(algorithm, "getGapHeightForChild",
                sections, int.class, expandable, expandable, float.class, boolean.class);
        cornerSource = method(sourceType, "from", String.class).invoke(null, TAG);
        for (String source : List.of("SECTION", "GROUPING_DISABLED_SECTION", "BUNDLE", "PREVIOUS", "FOLLOWING")) {
            layoutCornerSources.add(field(sections, source).get(null));
        }
        rootContainer = field(rootType, "listContainer");
        containerParent = field(listContainer, "this$0");
        stackView = field(controller, "mView");
        footerView = field(stack, "mFooterView");
        shadeState = field(stack, "mStatusBarState");
        nodes = field(spec, "children");
        nodeController = field(spec, "controller");
        viewBarn = field(specBuilder, "viewBarn");
        bundleBarn = field(specBuilder, "bundleBarn");
        bundleChildren = field(bundleType, "children");
        sbn = field(entryType, "mSbn");
        attachState = field(pipelineEntry, "attachState");
        attachedSection = field(state, "section");
        sectioner = field(section, "sectioner");
        newNode = spec.getDeclaredConstructor(spec, nodeType);
        newNode.setAccessible(true);
        footerControls = new FooterControls(loader, this::toggleFromFooter, this::onFooterAttached);
    }

    void setListBuilder(Object builder) {
        listBuilder = new WeakReference<>(builder);
    }

    boolean suppressLayoutRoundness(Object row, Object source) {
        return layoutCornerSources.contains(source) && groupedRows.contains(row);
    }

    boolean withinStatusGroup(Object row, Object previousRow) {
        return groupedRows.contains(row) && groupedRows.contains(previousRow);
    }

    void onShadeClosed(Object view) {
        if (view instanceof ViewGroup stack) {
            GroupState state = groups.get(stack);
            if (state != null && state.expanded) {
                state.expanded = false;
                state.updateRoundness(Collections.emptyMap());
                requestRender(stack);
            }
        }
    }

    void onStatusBarStateSet(Object view, int state) {
        if (view instanceof ViewGroup stack) {
            GroupState group = groups.get(stack);
            if (group != null && group.previousShadeState != state) {
                group.previousShadeState = state;
                group.expanded = false;
                group.updateRoundness(Collections.emptyMap());
                requestRender(stack);
            }
        }
    }

    void update(Object spec, Object specBuilder, Object rootController, Object input) {
        if (spec == null || listBuilder.get() == null || !rootType.isInstance(rootController)
                || !(input instanceof List<?> entries)) {
            return;
        }
        try {
            Object container = rootContainer.get(rootController);
            if (container == null || !containerParent.getDeclaringClass().isInstance(container)) return;
            ViewGroup stack = (ViewGroup) stackView.get(containerParent.get(container));
            if (stack == null || shadeState.getInt(stack) != 0) return;
            updateUnlocked(spec, specBuilder, entries, stack);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            logOnce("Native shade kept after layout check failed", error);
        }
    }

    @SuppressWarnings("unchecked")
    private void updateUnlocked(Object spec, Object specBuilder, List<?> entries, ViewGroup stack)
            throws ReflectiveOperationException {
        GroupState group = groups.get(stack);
        Map<Object, Integer> foldableRows = new IdentityHashMap<>();
        Set<Object> foldableSections = identitySet();
        Set<Object> visibleSections = identitySet();
        Object barn = viewBarn.get(specBuilder);
        Object bundles = bundleBarn.get(specBuilder);
        for (Object entry : entries) {
            Object sectionHeaderController = getSectionHeader(entry);
            int count = foldCount(entry, stack);
            if (count == 0) {
                if (sectionHeaderController != null) visibleSections.add(sectionHeaderController);
                continue;
            }
            Object row;
            if (bundleType.isInstance(entry)) {
                row = resolveBundle.invoke(bundles, entry);
            } else {
                Object notification = groupType.isInstance(entry) ? representative.invoke(entry) : entry;
                if (notification == null) return;
                row = resolveRow.invoke(barn, notification);
            }
            foldableRows.put(row, count);
            if (sectionHeaderController != null) foldableSections.add(sectionHeaderController);
        }
        if (foldableRows.isEmpty()) {
            if (group != null) {
                group.count = 0;
                group.expanded = false;
                group.updateRoundness(Collections.emptyMap());
            }
            footerControls.bindState(footerView.get(stack), 0, false);
            return;
        }
        foldableSections.removeAll(visibleSections);

        List<Object> children = (List<Object>) nodes.get(spec);
        List<Object> visible = new ArrayList<>(children.size() + 1);
        List<Object> folded = new ArrayList<>();
        int count = 0;
        for (Object child : children) {
            Object controller = nodeController.get(child);
            Integer rowCount = foldableRows.get(controller);
            if (rowCount != null) {
                folded.add(child);
                count += rowCount;
            } else if (!foldableSections.contains(controller)) {
                visible.add(child);
            }
        }
        if (count == 0 || folded.size() != foldableRows.size()) return;

        if (group == null) {
            group = new GroupState();
            groups.put(stack, group);
        }
        group.count = count;
        boolean footerAvailable = footerControls.bindState(footerView.get(stack), count, group.expanded);
        Map<View, Corners> corners = new IdentityHashMap<>();
        for (int i = visible.size() - 1; i >= 0; i--) {
            Object view = controllerView.invoke(nodeController.get(visible.get(i)));
            if (rowType.isInstance(view)) {
                corners.put((View) view, Corners.MAIN_END);
                break;
            }
        }
        if (group.expanded || !footerAvailable) {
            Header header = group.header.get();
            if (header == null) {
                header = createHeader(stack);
                group.header = new WeakReference<>(header);
            }
            header.bind(count, group.expanded, !footerAvailable);
            visible.add(newNode.newInstance(spec, header.controller));
        }
        if (group.expanded) {
            visible.addAll(folded);
            for (int i = 0; i < folded.size(); i++) {
                Object row = controllerView.invoke(nodeController.get(folded.get(i)));
                corners.put((View) row, Corners.inGroup(i == 0, i == folded.size() - 1));
            }
        }
        group.updateRoundness(corners);
        // Only the render tree changes. The original notification entries and their callbacks stay live.
        children.clear();
        children.addAll(visible);
    }

    private int foldCount(Object entry, View stack) throws ReflectiveOperationException {
        if (entryType.isInstance(entry)) {
            StatusBarNotification record = (StatusBarNotification) sbn.get(entry);
            return rules.matches(stack.getContext(), record) ? 1 : 0;
        }
        List<?> children;
        if (groupType.isInstance(entry)) {
            children = (List<?>) groupChildren.invoke(entry);
        } else if (bundleType.isInstance(entry)) {
            children = (List<?>) bundleChildren.get(entry);
        } else {
            return 0;
        }
        int total = 0;
        // Keep the native row and its children together.
        for (Object child : children) {
            int count = foldCount(child, stack);
            if (count == 0) return 0;
            total += count;
        }
        return total;
    }

    private Object getSectionHeader(Object entry) throws ReflectiveOperationException {
        Object state = attachState.get(entry);
        Object section = state == null ? null : attachedSection.get(state);
        return section == null ? null : sectionHeader.invoke(sectioner.get(section));
    }

    private void toggleFromFooter(View footer) {
        if (footer.getParent() instanceof ViewGroup stack) {
            toggleGroup(stack);
        }
    }

    private void onFooterAttached(View footer) {
        if (footer.getParent() instanceof ViewGroup stack) {
            GroupState group = groups.get(stack);
            if (group != null) {
                footerControls.bindState(footer, group.count, group.expanded);
                requestRender(stack);
            }
        }
    }

    private void toggleGroup(ViewGroup stack) {
        GroupState group = groups.get(stack);
        if (group == null || group.count == 0) return;
        group.expanded = !group.expanded;
        requestRender(stack);
    }

    private Header createHeader(ViewGroup stack) {
        String pkg = stack.getContext().getPackageName();
        int layout = stack.getResources().getIdentifier(
                "status_bar_notification_section_header", "layout", pkg);
        int labelId = stack.getResources().getIdentifier("header_label", "id", pkg);
        if (layout == 0 || labelId == 0) throw new IllegalStateException("Missing shade header layout");
        View view = LayoutInflater.from(stack.getContext()).inflate(layout, stack, false);
        if (!headerType.isInstance(view) || !(view.findViewById(labelId) instanceof TextView label)) {
            throw new IllegalStateException("Unexpected shade header layout");
        }
        return new Header(view, label, stack);
    }

    void requestRender(View view) {
        view.post(() -> {
            Object builder = listBuilder.get();
            if (builder == null) return;
            try {
                scheduleRebuild.invoke(builder, 0, false);
            } catch (ReflectiveOperationException | RuntimeException error) {
                logOnce("Unable to schedule a shade rebuild", error);
            }
        });
    }

    private void logOnce(String message, Throwable error) {
        if (loggedFailure) return;
        loggedFailure = true;
        Log.w(TAG, message, error);
    }

    private enum Corners {
        MAIN_END(false, true),
        FIRST(true, false),
        MIDDLE(false, false),
        LAST(false, true),
        ONLY(true, true);

        final boolean top;
        final boolean bottom;

        Corners(boolean top, boolean bottom) {
            this.top = top;
            this.bottom = bottom;
        }

        static Corners inGroup(boolean first, boolean last) {
            if (first) return last ? ONLY : FIRST;
            return last ? LAST : MIDDLE;
        }
    }

    private final class Header {
        final Object controller;
        final TextView label;
        final boolean chinese;

        Header(View view, TextView label, ViewGroup stack) {
            this.label = label;
            Locale locale = stack.getResources().getConfiguration().getLocales().get(0);
            chinese = "zh".equals(locale.getLanguage());
            controller = Proxy.newProxyInstance(nodeType.getClassLoader(), new Class<?>[]{nodeType},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "getView" -> view;
                        case "getNodeLabel", "toString" -> "StatusNotificationFold";
                        case "getChildCount" -> 0;
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        case "onViewAdded" -> {
                            try {
                                showHeader.invoke(view, true);
                            } catch (ReflectiveOperationException | RuntimeException error) {
                                logOnce("Unable to animate the shade header", error);
                            }
                            yield null;
                        }
                        default -> method.getReturnType() == boolean.class ? Boolean.FALSE : null;
                    });
            label.setOnClickListener(clicked -> {
                if (this.label.isClickable()) toggleGroup(stack);
            });
        }

        void bind(int count, boolean expanded, boolean interactive) {
            String name = chinese ? "状态通知" : "Status notifications";
            String arrow = interactive ? (expanded ? "  ▴" : "  ▾") : "";
            label.setText(name + " · " + count + arrow);
            label.setClickable(interactive);
            label.setAccessibilityHeading(!interactive);
            String state = chinese ? (expanded ? "已展开" : "已折叠") : (expanded ? "Expanded" : "Collapsed");
            label.setStateDescription(interactive ? state : null);
        }
    }

    private final class GroupState {
        boolean expanded;
        int previousShadeState;
        int count;
        WeakReference<Header> header = new WeakReference<>(null);
        final Map<View, Corners> roundedRows = new WeakHashMap<>();

        void updateRoundness(Map<View, Corners> rows) {
            try {
                for (View old : new ArrayList<>(roundedRows.keySet())) {
                    if (!rows.containsKey(old)) {
                        groupedRows.remove(old);
                        resetCard.invoke(old, cornerSource);
                        roundedRows.remove(old);
                    }
                }
                for (var item : rows.entrySet()) {
                    View row = item.getKey();
                    Corners corners = item.getValue();
                    if (corners == roundedRows.get(row)) continue;
                    if (corners == Corners.MAIN_END) {
                        groupedRows.remove(row);
                    } else if (groupedRows.add(row)) {
                        // Clear requests from the row's previous section before rendering it in the group.
                        for (Object source : layoutCornerSources) resetCard.invoke(row, source);
                    }
                    roundCard.invoke(row, corners.top ? 1f : 0f, corners.bottom ? 1f : 0f, cornerSource, false);
                    roundedRows.put(row, corners);
                }
            } catch (ReflectiveOperationException | RuntimeException error) {
                logOnce("Unable to update notification corners", error);
            }
        }
    }

    private static Field field(Class<?> type, String name) throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static Method method(Class<?> type, String name, Class<?>... parameters)
            throws ReflectiveOperationException {
        Method method = type.getDeclaredMethod(name, parameters);
        method.setAccessible(true);
        return method;
    }

    private static Set<Object> identitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }
}
