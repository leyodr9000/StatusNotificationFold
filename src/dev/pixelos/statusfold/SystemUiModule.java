package dev.pixelos.statusfold;

import android.os.Build;
import android.util.Log;
import io.github.libxposed.api.XposedInterface.HookHandle;
import io.github.libxposed.api.XposedModule;
import java.util.ArrayList;
import java.util.List;

public final class SystemUiModule extends XposedModule {
    private static final String TAG = "StatusNotificationFold";
    private boolean mainSystemUi;

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        mainSystemUi = "com.android.systemui".equals(param.getProcessName());
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        if (!mainSystemUi || !param.isFirstPackage() || !"com.android.systemui".equals(param.getPackageName())
                || Build.VERSION.SDK_INT != 37 || !"dada".equals(Build.DEVICE)) {
            return;
        }

        List<HookHandle> handles = new ArrayList<>();
        try {
            ChannelRules rules = new ChannelRules();
            ShadeFold fold = new ShadeFold(param.getClassLoader(), rules);
            NotificationActions actions = new NotificationActions(param.getClassLoader(), rules, fold::requestRender);
            handles.add(hook(fold.applyList).intercept(chain -> {
                fold.setListBuilder(chain.getThisObject());
                return chain.proceed();
            }));
            handles.add(hook(fold.setExpanded).intercept(chain -> {
                Object result = chain.proceed();
                if (Boolean.FALSE.equals(chain.getArg(0))) {
                    fold.onShadeClosed(chain.getThisObject());
                }
                return result;
            }));
            handles.add(hook(fold.setStatusBarState).intercept(chain -> {
                Object result = chain.proceed();
                fold.onStatusBarStateSet(chain.getThisObject(), (int) chain.getArg(0));
                return result;
            }));
            handles.add(hook(fold.buildSpec).intercept(chain -> {
                Object result = chain.proceed();
                fold.update(result, chain.getThisObject(), chain.getArg(0), chain.getArg(1));
                return result;
            }));
            for (var request : List.of(fold.requestTopRoundness, fold.requestBottomRoundness)) {
                handles.add(hook(request).intercept(chain -> {
                    if (fold.suppressLayoutRoundness(chain.getThisObject(), chain.getArg(1))) {
                        return chain.proceed(new Object[]{0f, chain.getArg(1), chain.getArg(2)});
                    }
                    return chain.proceed();
                }));
            }
            handles.add(hook(fold.getGapHeightForChild).intercept(chain -> {
                if (fold.withinStatusGroup(chain.getArg(2), chain.getArg(3))) return 0f;
                return chain.proceed();
            }));
            handles.add(hook(fold.footerControls.finishInflation).intercept(chain -> {
                Object result = chain.proceed();
                fold.footerControls.install(chain.getThisObject());
                return result;
            }));
            handles.add(hook(fold.footerControls.updateColors).intercept(chain -> {
                Object result = chain.proceed();
                fold.footerControls.refreshColors(chain.getThisObject());
                return result;
            }));
            handles.add(hook(actions.bindGuts).intercept(chain -> {
                Object result = chain.proceed();
                if (Boolean.TRUE.equals(result)) actions.update(chain.getArg(0));
                return result;
            }));
            log(Log.INFO, TAG, "Installed on dada Android 17");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            for (HookHandle handle : handles) {
                handle.unhook();
            }
            log(Log.WARN, TAG, "Unsupported SystemUI notification layout", error);
        }
    }
}
