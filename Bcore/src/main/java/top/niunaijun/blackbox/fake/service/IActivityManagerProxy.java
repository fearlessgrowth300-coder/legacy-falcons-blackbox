package top.niunaijun.blackbox.fake.service;

import android.Manifest;
import android.app.ActivityManager;
import android.app.IServiceConnection;
import android.content.ComponentName;
import android.content.Context;
import android.content.IIntentReceiver;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.content.IntentFilter;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Process;
import android.util.Log;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Objects;

import black.android.app.BRActivityManagerNative;
import black.android.app.BRActivityManagerOreo;
import black.android.app.BRLoadedApkReceiverDispatcher;
import black.android.app.BRLoadedApkReceiverDispatcherInnerReceiver;
import black.android.app.BRLoadedApkServiceDispatcher;
import black.android.app.BRLoadedApkServiceDispatcherInnerConnection;
import black.android.app.BRNotificationO;
import black.android.app.NotificationOContext;
import black.android.content.BRContentProviderNative;
import black.android.content.pm.BRUserInfo;
import black.android.util.BRSingleton;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.BActivityThread;
import top.niunaijun.blackbox.core.env.AppSystemEnv;
import top.niunaijun.blackbox.core.system.notification.NotificationNamespace;
import top.niunaijun.blackbox.entity.AppConfig;
import top.niunaijun.blackbox.entity.am.RunningAppProcessInfo;
import top.niunaijun.blackbox.entity.am.RunningServiceInfo;
import top.niunaijun.blackbox.fake.delegate.ContentProviderDelegate;
import top.niunaijun.blackbox.fake.delegate.InnerReceiverDelegate;
import top.niunaijun.blackbox.fake.delegate.ServiceConnectionDelegate;
import top.niunaijun.blackbox.fake.frameworks.BActivityManager;
import top.niunaijun.blackbox.fake.frameworks.BNotificationManager;
import top.niunaijun.blackbox.fake.frameworks.BPackageManager;
import top.niunaijun.blackbox.fake.hook.ClassInvocationStub;
import top.niunaijun.blackbox.fake.hook.MethodHook;
import top.niunaijun.blackbox.fake.hook.ProxyMethod;
import top.niunaijun.blackbox.fake.hook.ScanClass;
import top.niunaijun.blackbox.fake.service.base.PkgMethodProxy;
import top.niunaijun.blackbox.fake.service.context.providers.ContentProviderStub;
import top.niunaijun.blackbox.proxy.ProxyManifest;
import top.niunaijun.blackbox.proxy.record.ProxyBroadcastRecord;
import top.niunaijun.blackbox.proxy.record.ProxyPendingRecord;
import top.niunaijun.blackbox.utils.MethodParameterUtils;
import top.niunaijun.blackbox.utils.Reflector;
import top.niunaijun.blackbox.utils.compat.ActivityManagerCompat;
import top.niunaijun.blackbox.utils.compat.BindServiceFlagsCompat;
import top.niunaijun.blackbox.utils.compat.BuildCompat;
import top.niunaijun.blackbox.utils.compat.ForegroundServiceTypeCompat;
import top.niunaijun.blackbox.utils.compat.ParceledListSliceCompat;
import top.niunaijun.blackbox.utils.compat.ReceiverRegistrationCompat;
import top.niunaijun.blackbox.utils.compat.TaskDescriptionCompat;
import top.niunaijun.blackbox.utils.Slog;

import static android.content.pm.PackageManager.GET_META_DATA;
import static android.content.pm.PackageManager.PERMISSION_GRANTED;


@ScanClass(ActivityManagerCommonProxy.class)
public class IActivityManagerProxy extends ClassInvocationStub {
    public static final String TAG = "ActivityManagerStub";

    @Override
    protected Object getWho() {
        Object iActivityManager = null;
        if (BuildCompat.isOreo()) {
            iActivityManager = BRActivityManagerOreo.get().IActivityManagerSingleton();
        } else if (BuildCompat.isL()) {
            iActivityManager = BRActivityManagerNative.get().gDefault();
        }
        return BRSingleton.get(iActivityManager).get();
    }

    @Override
    protected void inject(Object base, Object proxy) {
        Object iActivityManager = null;
        if (BuildCompat.isOreo()) {
            iActivityManager = BRActivityManagerOreo.get().IActivityManagerSingleton();
        } else if (BuildCompat.isL()) {
            iActivityManager = BRActivityManagerNative.get().gDefault();
        }
        BRSingleton.get(iActivityManager)._set_mInstance(proxy);
    }

    @Override
    public boolean isBadEnv() {
        return getProxyInvocation() != getWho();
    }

    @Override
    protected void onBindMethod() {
        super.onBindMethod();
        addMethodHook(new PkgMethodProxy("getAppStartMode"));
        addMethodHook(new PkgMethodProxy("setAppLockedVerifying"));
        addMethodHook(new PkgMethodProxy("reportJunkFromApp"));
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        try {
            return super.invoke(proxy, method, args);
        } catch (SecurityException e) {
            
            String methodName = method.getName();
            Slog.w(TAG, "ActivityManager invoke: SecurityException in " + methodName + ", returning safe default", e);
            
            
            if (methodName.startsWith("set") || methodName.startsWith("update")) {
                return null; 
            } else if (methodName.startsWith("get") || methodName.startsWith("query")) {
                return null; 
            } else if (methodName.startsWith("start") || methodName.startsWith("bind")) {
                return false; 
            } else if (methodName.startsWith("stop") || methodName.startsWith("unbind")) {
                return true; 
            } else {
                return null; 
            }
        } catch (Exception e) {
            Slog.e(TAG, "ActivityManager invoke: Unexpected error in " + method.getName(), e);
            return super.invoke(proxy, method, args);
        }
    }

    @ProxyMethod("getContentProvider")
    public static class GetContentProvider extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            int authIndex = getAuthIndex();
            Object auth = args[authIndex];
            Object content = null;

            if (auth instanceof String) {
                if (ProxyManifest.isProxy((String) auth)) {
                    return method.invoke(who, args);
                }

                if (BuildCompat.isQ()) {
                    args[1] = BlackBoxCore.getHostPkg();
                }

                top.niunaijun.blackbox.core.ProfilePolicy profilePolicy =
                        top.niunaijun.blackbox.core.ProfilePolicy.defaults();
                try {
                    profilePolicy = top.niunaijun.blackbox.core.ProfilePolicy.load(
                            top.niunaijun.blackbox.core.ProfilePolicy.fileFor(
                                    top.niunaijun.blackbox.core.env.BEnvironment.getUserDir(
                                            BActivityThread.getUserId())));
                } catch (Throwable ignored) {
                }
                int userId = BActivityThread.getUserId();
                boolean googleOnHost = top.niunaijun.blackbox.core.HostVisiblePackages
                        .isGoogleAuthority((String) auth)
                        && !installedGuest("com.google.android.gms", userId)
                        && !installedGuest("com.android.vending", userId);
                if (top.niunaijun.blackbox.core.ProviderIsolation.useHostProvider(
                        (String) auth, profilePolicy) || googleOnHost) {
                    content = method.invoke(who, args);
                    ContentProviderDelegate.update(content, (String) auth);
                    return content;
                } else {
                    ProviderInfo providerInfo = BlackBoxCore.getBPackageManager()
                            .resolveContentProvider((String) auth, GET_META_DATA, userId);
                    if (providerInfo == null) {
                        providerInfo = BlackBoxCore.getBPackageManager()
                                .resolveContentProvider((String) auth, 0, userId);
                    }
                    if (providerInfo == null) {
                        if (refuseClonedAuthority((String) auth, userId)) {
                            Slog.e(TAG, "refusing to open the phone's provider for a cloned app: " + auth);
                        }
                        return null;
                    }

                    
                    IBinder providerBinder = null;
                    if (BActivityThread.getAppPid() != -1) {
                        AppConfig appConfig = BlackBoxCore.getBActivityManager()
                                .initProcess(
                                        providerInfo.packageName,
                                        providerInfo.processName,
                                        BActivityThread.getUserId());
                        if (appConfig == null) {
                            Slog.e(TAG, "Protected provider process was blocked: "
                                    + providerInfo.packageName + "/" + providerInfo.processName);
                            return null;
                        }
                        if (appConfig.bpid != BActivityThread.getAppPid()) {
                            providerBinder = BlackBoxCore.getBActivityManager()
                                    .acquireContentProviderClient(providerInfo);
                        }
                        args[authIndex] = ProxyManifest.getProxyAuthorities(appConfig.bpid);
                        args[getUserIndex()] = BlackBoxCore.getHostUserId();
                    }
                    if (providerBinder == null)
                        return null;

                    content = method.invoke(who, args);
                    Reflector.with(content).field("info").set(providerInfo);
                    Reflector.with(content)
                            .field("provider")
                            .set(
                                    new ContentProviderStub()
                                            .wrapper(
                                                    BRContentProviderNative.get().asInterface(providerBinder),
                                                    providerInfo.packageName));
                }

                return content;
            }
            if (containsClonedAuthority(args)) {
                Slog.e(TAG, "refusing to open the phone's provider for a cloned app");
                return null;
            }
            return method.invoke(who, args);
        }

        protected int getAuthIndex() {
            
            if (BuildCompat.isQ()) {
                return 2;
            } else {
                return 1;
            }
        }

        protected int getUserIndex() {
            return getAuthIndex() + 1;
        }
    }

    @ProxyMethod("getContentProviderExternal")
    public static class GetContentProviderExternal extends GetContentProvider {
    }

    static boolean refuseClonedAuthority(String authority, int userId) {
        boolean owned = top.niunaijun.blackbox.core.ProviderAcquireGuard.ownedByInstalledPackage(
                authority, packageName -> {
                    try {
                        return BlackBoxCore.getBPackageManager().isInstalled(packageName, userId);
                    } catch (Throwable ignored) {
                        return false;
                    }
                });
        return top.niunaijun.blackbox.core.ProviderAcquireGuard.refuseHost(false, owned);
    }

    private static boolean installedGuest(String packageName, int userId) {
        try {
            return BlackBoxCore.getBPackageManager().isInstalled(packageName, userId);
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean containsClonedAuthority(Object[] args) {
        if (args == null) return false;
        int userId = BActivityThread.getUserId();
        for (Object arg : args) {
            if (arg instanceof String && refuseClonedAuthority((String) arg, userId)) return true;
        }
        return false;
    }

    @ProxyMethod("startService")
    public static class StartService extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Intent intent = (Intent) args[1];
            String resolvedType = (String) args[2];
            int userId = BActivityThread.getUserId();
            ResolveInfo resolveInfo = BlackBoxCore.getBPackageManager().resolveService(intent, 0, resolvedType, userId);
            if (resolveInfo == null && intent.getComponent() != null) {
                ServiceInfo info = BlackBoxCore.getBPackageManager().getServiceInfo(intent.getComponent(), 0, userId);
                if (info != null) {
                    resolveInfo = new ResolveInfo();
                    resolveInfo.serviceInfo = info;
                }
            }
            if (resolveInfo == null) {
                if (GuestIntentGuard.refuse(intent)) {
                    Slog.e(TAG, "refusing to start the phone's copy of a guest package: " + intent.getComponent());
                    return null;
                }
                return method.invoke(who, args);
            }

            int requireForegroundIndex = getRequireForeground();
            boolean requireForeground = false;
            if (requireForegroundIndex != -1) {
                requireForeground = (boolean) args[requireForegroundIndex];
            }
            return BlackBoxCore.getBActivityManager().startService(intent, resolvedType, requireForeground, BActivityThread.getUserId());
        }

        public int getRequireForeground() {
            if (BuildCompat.isOreo()) {
                return 3;
            }
            return -1;
        }
    }

    @ProxyMethod("stopService")
    public static class StopService extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                Intent intent = (Intent) args[1];
                String resolvedType = (String) args[2];
                
                                        
                        if (intent != null && intent.getComponent() != null) {
                            String servicePackage = intent.getComponent().getPackageName();
                            String currentPackage = BActivityThread.getAppPackageName();

                            
                            if (!servicePackage.equals(currentPackage)) {
                                Slog.w(TAG, "StopService: Attempting to stop service from different package: " +
                                        servicePackage + " (current: " + currentPackage + "), returning false");
                                return false;
                            }
                        }
                
                return BlackBoxCore.getBActivityManager().stopService(intent, resolvedType, BActivityThread.getUserId());
            } catch (SecurityException e) {
                Slog.w(TAG, "StopService: SecurityException caught, returning false", e);
                return false;
            } catch (Exception e) {
                Slog.e(TAG, "StopService: Error stopping service", e);
                return false;
            }
        }
    }

    @ProxyMethod("stopServiceToken")
    public static class StopServiceToken extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                ComponentName componentName = (ComponentName) args[0];
                IBinder token = (IBinder) args[1];
                
                                        
                        if (componentName != null) {
                            String servicePackage = componentName.getPackageName();
                            String currentPackage = BActivityThread.getAppPackageName();

                            
                            if (!servicePackage.equals(currentPackage)) {
                                Slog.w(TAG, "StopServiceToken: Attempting to stop service from different package: " +
                                        servicePackage + " (current: " + currentPackage + "), returning true");
                                return true;
                            }
                        }
                
                BlackBoxCore.getBActivityManager().stopServiceToken(componentName, token, BActivityThread.getUserId());
                return true;
            } catch (SecurityException e) {
                Slog.w(TAG, "StopServiceToken: SecurityException caught, returning true", e);
                return true;
            } catch (Exception e) {
                Slog.e(TAG, "StopServiceToken: Error stopping service token", e);
                return true;
            }
        }
    }

    @ProxyMethod("setActivityLocusContext")
    public static class SetActivityLocusContext extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                                        
                        if (args != null && args.length >= 2) {
                            String targetPackage = (String) args[1];
                            String currentPackage = BActivityThread.getAppPackageName();

                            
                            if (targetPackage != null && !targetPackage.equals(currentPackage)) {
                                Slog.w(TAG, "SetActivityLocusContext: Attempting to set locus context for different package: " +
                                        targetPackage + " (current: " + currentPackage + "), returning success");
                                return null; 
                            }
                        }
                
                
                return method.invoke(who, args);
            } catch (SecurityException e) {
                Slog.w(TAG, "SetActivityLocusContext: SecurityException caught, returning success", e);
                return null; 
            } catch (Exception e) {
                Slog.e(TAG, "SetActivityLocusContext: Error setting locus context", e);
                return null; 
            }
        }
    }

    public static Object BindServiceCommon(Object who, Method method, Object[] args,int callingPackageIndex) throws Throwable {
        try {
            Intent intent = (Intent) args[2];
            String resolvedType = (String) args[3];
            IServiceConnection connection = (IServiceConnection) args[4];

            
            if (intent == null) {
                Slog.w(TAG, "BindServiceCommon: Intent is null, proceeding with original call");
                return method.invoke(who, args);
            }

            

            int userId = intent.getIntExtra("_B_|_UserId", -1);
            userId = userId == -1 ? BActivityThread.getUserId() : userId;
            ResolveInfo resolveInfo = BlackBoxCore.getBPackageManager().resolveService(intent, 0, resolvedType, userId);
            // Only reach for the phone's Play Store and Google services when this user has no
            // copy of its own. With Google installed in the user, the phone's copy rejects the
            // clone ("Unknown calling package") and refuses its private services.
            if (resolveInfo == null && ServiceConnectionDelegate.isPlayOrGms(intent) && connection != null
                    && !ServiceConnectionDelegate.isAdIdBind(intent)) {
                IServiceConnection proxy = ServiceConnectionDelegate.createProxy(connection, intent);
                args[4] = proxy;
                rememberServiceDispatcher(connection, proxy);
                Object result = invokeBind(who, method, args);
                Slog.i("GuestServiceBind", "bindService " + intent.getAction()
                        + " cmp=" + intent.getComponent()
                        + " pkg=" + intent.getPackage()
                        + " result=" + result);
                return result;
            }

            // Advertising-ID service usually resolves to the REAL system GMS (not the
            // container), which leaks a shared GAID. Wrap the connection with our delegate
            // so the per-clone GAID stub is swapped in when it connects, then let the real
            // bind proceed.
            if (resolveInfo == null && connection != null
                    && ServiceConnectionDelegate.isAdIdBind(intent)
                    && !AppSystemEnv.isOpenPackage(intent.getComponent())) {
                IServiceConnection proxy = ServiceConnectionDelegate.createProxy(connection, intent);
                args[4] = proxy;
                rememberServiceDispatcher(connection, proxy);
                return method.invoke(who, args);
            }

            if (resolveInfo != null || AppSystemEnv.isOpenPackage(intent.getComponent())) {
                Intent proxyIntent = BlackBoxCore.getBActivityManager().bindService(intent,
                        connection == null ? null : connection.asBinder(),
                        resolvedType,
                        userId);
                if (connection != null) {
                    if (intent.getComponent() == null && resolveInfo != null) {
                        intent.setComponent(new ComponentName(resolveInfo.serviceInfo.packageName, resolveInfo.serviceInfo.name));
                    }
                    IServiceConnection proxy = ServiceConnectionDelegate.createProxy(connection, intent,
                            resolveInfo == null && ServiceConnectionDelegate.isPlayOrGms(intent));
                    args[4] = proxy;
                    rememberServiceDispatcher(connection, proxy);
                }

                
                boolean hostProxy = proxyIntent != null && proxyIntent.getComponent() != null
                        && proxyIntent.getComponent().getPackageName().equals(BlackBoxCore.getHostPkg());
                if (hostProxy) {
                    // ProxyService is a normal manifest service. Android 14+ rejects both the
                    // external-service flag and a non-null isolated instance name for it, and
                    // Chromium treats that rejection as "ChildProcessConnection.start failed".
                    int flagsIndex = getFlagsIndex(args);
                    if (flagsIndex >= 0) {
                        args[flagsIndex] = BindServiceFlagsCompat.stripExternalServiceFlag(args[flagsIndex]);
                    }
                    clearInstanceName(method.getName(), args);
                }
                args[callingPackageIndex] = BlackBoxCore.getHostPkg();

                if (proxyIntent != null) {
                    args[2] = proxyIntent;
                    return invokeBind(who, method, args);
                }
            }
            if (GuestIntentGuard.refuse(intent)) {
                Slog.e(TAG, "refusing to bind the phone's copy of a guest package: " + intent.getComponent());
                return 0;
            }
            return invokeBind(who, method, args);
        } catch (Exception e) {
            Slog.e(TAG, "BindServiceCommon: Unexpected error", e);
            // Do not repeat the same rejected binder call. On Android 14+ an invalid
            // bindServiceInstance request throws from system_server; invoking it again here
            // turns a recoverable service failure into an uncaught Chromium/Instagram crash.
            // Returning "not bound" lets the caller retry or use its in-process fallback.
            return 0;
        }
    }

    /** Chromium's own IServiceConnection is not a LoadedApk dispatcher. A failed rewrite must not abort the bind. */
    private static void rememberServiceDispatcher(IServiceConnection connection, IServiceConnection proxy) {
        try {
            WeakReference<?> weakReference = BRLoadedApkServiceDispatcherInnerConnection.get(connection).mDispatcher();
            if (weakReference != null && weakReference.get() != null) {
                BRLoadedApkServiceDispatcher.get(weakReference.get())._set_mConnection(proxy);
            }
        } catch (Throwable error) {
            Slog.w(TAG, "Service dispatcher rewrite skipped: " + error.getClass().getSimpleName());
        }
    }

    private static void clearInstanceName(String methodName, Object[] args) {
        int index = BindServiceFlagsCompat.instanceNameIndex(methodName, args == null ? 0 : args.length);
        if (index >= 0) args[index] = null;
    }

    private static Object invokeBind(Object who, Method method, Object[] args) throws Exception {
        try {
            return method.invoke(who, args);
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause() == null ? error : error.getCause();
            String message = cause.getMessage() == null ? "" : cause.getMessage();
            // One corrected retry: drop the isolated instance name and try the host proxy again.
            if (message.contains("instance name") && clearInstanceNameIfPresent(method.getName(), args)) {
                return method.invoke(who, args);
            }
            if (cause instanceof Exception) throw (Exception) cause;
            throw error;
        }
    }

    private static boolean clearInstanceNameIfPresent(String methodName, Object[] args) {
        int index = BindServiceFlagsCompat.instanceNameIndex(methodName, args == null ? 0 : args.length);
        if (index < 0 || args[index] == null) return false;
        args[index] = null;
        return true;
    }

    private static int getFlagsIndex(Object[] args) {
        
        for (int i = 5; i < args.length; i++) {
            Object arg = args[i];
            if (arg instanceof Integer || arg instanceof Long) {
                return i;
            }
        }
        return -1;
    }
    @ProxyMethod("bindService")
    public static class BindService extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return BindServiceCommon(who,method,args,6);
        }

        @Override
        protected boolean isEnable() {
            return BlackBoxCore.get().isBlackProcess() || BlackBoxCore.get().isServerProcess();
        }
    }

    
    @ProxyMethod("bindServiceInstance")
    public static class bindServiceInstance extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            // Instance name is cleared only after the bind is known to target the host
            // proxy. Clearing it here also broke real WebView isolated-process binds.
            return BindServiceCommon(who,method,args,7);
        }

        @Override
        protected boolean isEnable() {
            return BlackBoxCore.get().isBlackProcess() || BlackBoxCore.get().isServerProcess();
        }
    }

    
    @ProxyMethod("bindIsolatedService")
    public static class BindIsolatedService extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return BindServiceCommon(who,method,args,7);
        }

        @Override
        protected boolean isEnable() {
            return BlackBoxCore.get().isBlackProcess() || BlackBoxCore.get().isServerProcess();
        }
    }

    @ProxyMethod("unbindService")
    public static class UnbindService extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            IServiceConnection iServiceConnection = (IServiceConnection) args[0];
            if (iServiceConnection == null) {
                return method.invoke(who, args);
            }
            BlackBoxCore.getBActivityManager().unbindService(iServiceConnection.asBinder(), BActivityThread.getUserId());
            ServiceConnectionDelegate delegate = ServiceConnectionDelegate.getDelegate(iServiceConnection.asBinder());
            if (delegate != null) {
                args[0] = delegate;
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getRunningAppProcesses")
    public static class GetRunningAppProcesses extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            RunningAppProcessInfo runningAppProcesses = BActivityManager.get().getRunningAppProcesses(BActivityThread.getAppPackageName(), BActivityThread.getUserId());
            ArrayList<ActivityManager.RunningAppProcessInfo> result = new ArrayList<>();
            if (runningAppProcesses != null && runningAppProcesses.mAppProcessInfoList != null) {
                result.addAll(runningAppProcesses.mAppProcessInfoList);
            }
            // Android can recreate a ProxyService process before the host-side process registry has
            // finished attaching its new PID. Modern Instagram resolves its own process name by
            // scanning this list during Application.onCreate and crashes if the current PID is
            // missing. Always expose the already-validated local AppConfig as the current process.
            boolean containsCurrentPid = false;
            for (ActivityManager.RunningAppProcessInfo info : result) {
                if (info != null && info.pid == Process.myPid()) {
                    containsCurrentPid = true;
                    break;
                }
            }
            String processName = BActivityThread.getAppProcessName();
            String packageName = BActivityThread.getAppPackageName();
            if (!containsCurrentPid && processName != null && packageName != null) {
                ActivityManager.RunningAppProcessInfo current =
                        new ActivityManager.RunningAppProcessInfo(processName, Process.myPid(),
                                new String[]{packageName});
                current.uid = Process.myUid();
                current.importance = ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND;
                result.add(current);
            }
            return result;
        }
    }

    @ProxyMethod("getServices")
    public static class GetServices extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            RunningServiceInfo runningServices = BActivityManager.get().getRunningServices(BActivityThread.getAppPackageName(), BActivityThread.getUserId());
            if (runningServices == null) {
                return new ArrayList<>();
            }
            return runningServices.mRunningServiceInfoList;
        }
    }

    @ProxyMethod("getIntentSender")
    public static class GetIntentSender extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            int type = (int) args[0];
            Intent[] intents = (Intent[]) args[getIntentsIndex(args)];
            MethodParameterUtils.replaceFirstAppPkg(args);

            for (int i = 0; i < intents.length; i++) {
                Intent intent = intents[i];
                switch (type) {
                    case ActivityManagerCompat.INTENT_SENDER_BROADCAST:
                        Intent broadcastShadow = new Intent();
                        broadcastShadow.setComponent(new ComponentName(BlackBoxCore.getHostPkg(),
                                "top.niunaijun.blackbox.proxy.ProxyBroadcastReceiver"));
                        ProxyBroadcastRecord.saveStub(broadcastShadow, intent, BActivityThread.getUserId());
                        ProxyPendingRecord.saveStub(broadcastShadow, intent, BActivityThread.getUserId(),
                                BActivityThread.getAppPackageName());
                        intents[i] = broadcastShadow;
                        break;
                    case ActivityManagerCompat.INTENT_SENDER_ACTIVITY:
                        Intent shadow = new Intent();
                        shadow.setComponent(new ComponentName(BlackBoxCore.getHostPkg(), ProxyManifest.getProxyPendingActivity(BActivityThread.getAppPid())));
                        ProxyPendingRecord.saveStub(shadow, intent, BActivityThread.getUserId(),
                                BActivityThread.getAppPackageName());
                        intents[i] = shadow;
                        break;
                    case ActivityManagerCompat.INTENT_SENDER_SERVICE:
                    case ActivityManagerCompat.INTENT_SENDER_FOREGROUND_SERVICE:
                        Intent serviceShadow = new Intent();
                        serviceShadow.setComponent(new ComponentName(BlackBoxCore.getHostPkg(),
                                "top.niunaijun.blackbox.proxy.ProxyPendingService"));
                        ProxyPendingRecord.saveStub(serviceShadow, intent, BActivityThread.getUserId(),
                                BActivityThread.getAppPackageName(),
                                type == ActivityManagerCompat.INTENT_SENDER_FOREGROUND_SERVICE);
                        intents[i] = serviceShadow;
                        break;
                }
            }
            IInterface invoke = (IInterface) method.invoke(who, args);
            if (invoke != null) {
                String[] packagesForUid = BPackageManager.get().getPackagesForUid(BActivityThread.getCallingBUid());
                if (packagesForUid.length < 1) {
                    packagesForUid = new String[]{BlackBoxCore.getHostPkg()};
                }
                BlackBoxCore.getBActivityManager().getIntentSender(invoke.asBinder(), packagesForUid[0], BActivityThread.getCallingBUid());
            }
            return invoke;
        }

        private int getIntentsIndex(Object[] args) {
            for (int i = 0; i < args.length; i++) {
                if (args[i] instanceof Intent[]) {
                    return i;
                }
            }
            if (BuildCompat.isR()) {
                return 6;
            } else {
                return 5;
            }
        }
    }

    @ProxyMethod("getPackageForIntentSender")
    public static class getPackageForIntentSender extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            IInterface invoke = (IInterface) args[0];
            return BlackBoxCore.getBActivityManager().getPackageForIntentSender(invoke.asBinder());
        }
    }

    @ProxyMethod("getUidForIntentSender")
    public static class getUidForIntentSender extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            IInterface invoke = (IInterface) args[0];
            return BlackBoxCore.getBActivityManager().getUidForIntentSender(invoke.asBinder());
        }
    }

    @ProxyMethod("getIntentSenderWithSourceToken")
    public static class GetIntentSenderWithSourceToken extends GetIntentSender {
    }

    @ProxyMethod("getIntentSenderWithFeature")
    public static class GetIntentSenderWithFeature extends GetIntentSender {
    }

    @ProxyMethod("broadcastIntentWithFeature")
    public static class BroadcastIntentWithFeature extends BroadcastIntent {
    }

    @ProxyMethod("broadcastIntent")
    public static class BroadcastIntent extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            int intentIndex = getIntentIndex(args);
            Intent intent = (Intent) args[intentIndex];
            String resolvedType = (String) args[intentIndex + 1];
            Intent proxyIntent = BlackBoxCore.getBActivityManager().sendBroadcast(intent, resolvedType, BActivityThread.getUserId());
            if (proxyIntent != null) {
                proxyIntent.setExtrasClassLoader(BActivityThread.getApplication().getClassLoader());
                ProxyBroadcastRecord.saveStub(proxyIntent, intent, BActivityThread.getUserId());
                args[intentIndex] = proxyIntent;
            }
            
            for (int i = 0; i < args.length; i++) {
                Object o = args[i];
                if (o instanceof String[]) {
                    args[i] = null;
                }
            }
            return method.invoke(who, args);
        }

        int getIntentIndex(Object[] args) {
            for (int i = 0; i < args.length; i++) {
                Object arg = args[i];
                if (arg instanceof Intent) {
                    return i;
                }
            }
            return 1;
        }
    }

    @ProxyMethod("unregisterReceiver")
    public static class unregisterReceiver extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("finishReceiver")
    public static class finishReceiver extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("updateServiceGroup")
    public static class UpdateServiceGroup extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) {
            // Chrome uses this only as a child-process priority hint. Its IServiceConnection
            // belongs to the virtual service dispatcher, so system_server cannot find it in the
            // host connection table and throws IllegalArgumentException on Android 16. Ignoring
            // the hint matches platforms where service grouping is unavailable and prevents the
            // network/renderer launcher thread from repeatedly crossing a rejected Binder call.
            return null;
        }
    }

    @ProxyMethod("publishService")
    public static class PublishService extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("peekService")
    public static class PeekService extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceLastAppPkg(args);
            Intent intent = (Intent) args[0];
            String resolvedType = (String) args[1];
            IBinder peek = BlackBoxCore.getBActivityManager().peekService(intent, resolvedType, BActivityThread.getUserId());
            return peek;
        }
    }

    
    @ProxyMethod("sendIntentSender")
    public static class SendIntentSender extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 0;
        }
    }

    
    @ProxyMethod("registerReceiverWithFeature")
    public static class RegisterReceiverWithFeature extends MethodHook{
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceFirstAppPkg(args);
            int receiverIndex = getReceiverIndex();
            if (args[receiverIndex] != null) {
                IIntentReceiver intentReceiver = (IIntentReceiver) args[receiverIndex];
                IIntentReceiver proxy = InnerReceiverDelegate.createProxy(intentReceiver);
                rememberReceiverDispatcher(intentReceiver, proxy);
                args[receiverIndex] = proxy;
            }
            
            if (args[getPermissionIndex()] != null) {
                args[getPermissionIndex()] = null;
            }

            if (BuildCompat.isU()) {
                applyReceiverExportFlag(args, receiverIndex + 1);
            }

            return method.invoke(who, args);
        }

        public int getReceiverIndex() {
            if (BuildCompat.isS()) {
                return 4;
            }
            return 3;
        }

        public int getPermissionIndex() {
            if (BuildCompat.isS()) {
                return 6;
            }
            return 5;
        }
    }

    
    @ProxyMethod("registerReceiver")
    public static class RegisterReceiver extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceFirstAppPkg(args);
            int receiverIndex = 2;
            if (args[receiverIndex] != null) {
                IIntentReceiver intentReceiver = (IIntentReceiver) args[receiverIndex];
                IIntentReceiver proxy = InnerReceiverDelegate.createProxy(intentReceiver);
                rememberReceiverDispatcher(intentReceiver, proxy);
                args[receiverIndex] = proxy;
            }
            int permissionIndex = 4;
            
            if (args.length > permissionIndex && args[permissionIndex] != null) {
                args[permissionIndex] = null;
            }
            if (BuildCompat.isU()) {
                applyReceiverExportFlag(args, receiverIndex + 1);
            }
            return method.invoke(who, args);
        }
    }

    private static void rememberReceiverDispatcher(IIntentReceiver intentReceiver, IIntentReceiver proxy) {
        try {
            WeakReference<?> weakReference = BRLoadedApkReceiverDispatcherInnerReceiver.get(intentReceiver).mDispatcher();
            if (weakReference != null && weakReference.get() != null) {
                BRLoadedApkReceiverDispatcher.get(weakReference.get())._set_mIIntentReceiver(proxy);
            }
        } catch (Throwable error) {
            Slog.w(TAG, "Receiver dispatcher rewrite skipped: " + error.getClass().getSimpleName());
        }
    }

    private static void applyReceiverExportFlag(Object[] args, int filterIndex) {
        if (args == null || args.length == 0 || !(args[args.length - 1] instanceof Integer)) return;
        int flagsIndex = args.length - 1;
        boolean systemBroadcast = false;
        if (filterIndex >= 0 && filterIndex < args.length && args[filterIndex] instanceof IntentFilter) {
            Iterator<String> actions = ((IntentFilter) args[filterIndex]).actionsIterator();
            ArrayList<String> names = new ArrayList<>();
            if (actions != null) {
                while (actions.hasNext()) names.add(actions.next());
            }
            systemBroadcast = ReceiverRegistrationCompat.looksLikeSystemBroadcast(names);
        }
        args[flagsIndex] = ReceiverRegistrationCompat.ensureExportFlag((Integer) args[flagsIndex], systemBroadcast);
    }

    @ProxyMethod("grantUriPermission")
    public static class GrantUriPermission extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (uriDecision(args) == top.niunaijun.blackbox.core.UriGrantPolicy.DENIED) {
                return null;
            }
            MethodParameterUtils.replaceLastUid(args);
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("setServiceForeground")
    public static class setServiceForeground extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (args == null) return null;
            try {
                remapForegroundToHostService(args);
                remapForegroundNotification(args);
                // The type argument exists from API 29, but specialUse and the strict check
                // arrive at API 34. Older platforms keep the guest's own type.
                if (android.os.Build.VERSION.SDK_INT >= 34
                        && !ForegroundServiceTypeCompat.isStopRequest(args)) {
                    int typeIndex = ForegroundServiceTypeCompat.lastIntegerIndex(args);
                    if (typeIndex >= 0) {
                        args[typeIndex] = ForegroundServiceTypeCompat.supportedType((Integer) args[typeIndex]);
                    }
                }
                return method.invoke(who, args);
            } catch (Throwable error) {
                // A missing or undeclared type used to crash the guest process. Retry once
                // with the host's specialUse type, then report success so the clone stays up.
                Slog.w(TAG, "setServiceForeground degraded: " + error.getClass().getSimpleName());
                try {
                    int typeIndex = ForegroundServiceTypeCompat.lastIntegerIndex(args);
                    if (typeIndex >= 0 && android.os.Build.VERSION.SDK_INT >= 34
                            && !ForegroundServiceTypeCompat.isStopRequest(args)) {
                        args[typeIndex] = ForegroundServiceTypeCompat.SPECIAL_USE;
                        return method.invoke(who, args);
                    }
                } catch (Throwable ignored) {
                }
                return null;
            }
        }

        /**
         * Guest channels exist on the host under a per-clone id. Without the same rename here Android
         * finds no channel, reports "Bad notification for startForeground" and kills the guest.
         */
        private static void remapForegroundNotification(Object[] args) {
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return;
            for (int i = 0; i < args.length; i++) {
                if (!(args[i] instanceof android.app.Notification)) continue;
                // The guest keeps and re-posts its own object, so rename a copy.
                android.app.Notification copy = ((android.app.Notification) args[i]).clone();
                NotificationNamespace scope = new NotificationNamespace(
                        BActivityThread.getAppPackageName(), BActivityThread.getUserId());
                String channel = copy.getChannelId();
                boolean exists = false;
                try {
                    exists = channel != null
                            && BNotificationManager.get().getNotificationChannel(channel) != null;
                } catch (Throwable error) {
                    Slog.w(TAG, "Foreground channel lookup failed: " + error.getClass().getSimpleName());
                }
                NotificationOContext fields = BRNotificationO.get(copy);
                // NotificationChannelManager always registers a channel named after the host package.
                fields._set_mChannelId(exists ? scope.hostChannel(channel) : BlackBoxCore.getHostPkg());
                if (copy.getGroup() != null) fields._set_mGroupKey(scope.hostGroup(copy.getGroup()));
                Slog.d(TAG, "Foreground notification channel mapped, guest channel exists=" + exists);
                args[i] = copy;
                return;
            }
        }

        /** Guest services are attached with a virtual token. system_server only knows the proxy service. */
        private static void remapForegroundToHostService(Object[] args) {
            try {
                Object thread = BlackBoxCore.mainThread();
                if (thread == null) return;
                java.lang.reflect.Field services = thread.getClass().getDeclaredField("mServices");
                services.setAccessible(true);
                Object map = services.get(thread);
                if (!(map instanceof java.util.Map)) return;
                java.util.Map<?, ?> servicesMap = (java.util.Map<?, ?>) map;
                for (java.util.Map.Entry<?, ?> entry : servicesMap.entrySet()) {
                    if (!(entry.getKey() instanceof IBinder) || !(entry.getValue() instanceof android.app.Service)) {
                        continue;
                    }
                    android.app.Service hostService = (android.app.Service) entry.getValue();
                    if (!(hostService instanceof top.niunaijun.blackbox.proxy.ProxyService)) continue;
                    for (int i = 0; i < args.length; i++) {
                        if (args[i] instanceof IBinder) {
                            args[i] = entry.getKey();
                        } else if (args[i] instanceof ComponentName) {
                            args[i] = new ComponentName(BlackBoxCore.getHostPkg(), hostService.getClass().getName());
                        }
                    }
                    return;
                }
            } catch (Throwable error) {
                Slog.w(TAG, "Host foreground token unavailable: " + error.getClass().getSimpleName());
            }
        }
    }

    @ProxyMethod("getHistoricalProcessExitReasons")
    public static class getHistoricalProcessExitReasons extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return ParceledListSliceCompat.create(new ArrayList<>());
        }
    }

    @ProxyMethod("getCurrentUser")
    public static class getCurrentUser extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Object blackBox = BRUserInfo.get()._new(BActivityThread.getUserId(), "BlackBox", BRUserInfo.get().FLAG_PRIMARY());
            return blackBox;
        }
    }

    @ProxyMethod("checkPermission")
    public static class checkPermission extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String permission = (String) args[0];
            Integer virtual = virtualPermission(permission, args, 2);
            if (virtual != null) return virtual;
            MethodParameterUtils.replaceLastUid(args);
            if (permission.equals(Manifest.permission.ACCOUNT_MANAGER)
                    || permission.equals(Manifest.permission.SEND_SMS)) {
                return PackageManager.PERMISSION_GRANTED;
            }
            
            
            if (isAudioPermission(permission)) {
                return PackageManager.PERMISSION_GRANTED;
            }

            
            if (isStorageOrMediaPermission(permission)
                    || Manifest.permission.CAMERA.equals(permission)) {
                return PackageManager.PERMISSION_GRANTED;
            }
            
            return method.invoke(who, args);
        }
    }

    /** Android 16 moved Context.checkPermission() to this device-aware binder call. */
    @ProxyMethod("checkPermissionForDevice")
    public static class checkPermissionForDevice extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String permission = args != null && args.length > 0 ? (String) args[0] : null;
            Integer virtual = virtualPermission(permission, args, 2);
            if (virtual != null) return virtual;
            if (isAudioPermission(permission)
                    || isStorageOrMediaPermission(permission)
                    || Manifest.permission.CAMERA.equals(permission)) {
                return PackageManager.PERMISSION_GRANTED;
            }
            // Signature: permission, pid, uid, deviceId. Do not replace the last integer,
            // because it is the device id rather than the uid on Android 16.
            if (args != null && args.length > 2 && args[2] instanceof Integer
                    && ((Integer) args[2]) == BlackBoxCore.getBUid()) {
                args[2] = BlackBoxCore.getHostUid();
            }
            return method.invoke(who, args);
        }
    }

    
    private static Integer virtualPermission(String permission, Object[] args, int uidIndex) {
        if (args == null || args.length <= uidIndex || !(args[uidIndex] instanceof Integer)) {
            return null;
        }
        return GuestPermissionBridge.grantedOrNull(permission, (Integer) args[uidIndex]);
    }

    private static boolean isAudioPermission(String permission) {
        if (permission == null) return false;
        return permission.equals(Manifest.permission.RECORD_AUDIO)
                || permission.equals(Manifest.permission.CAPTURE_AUDIO_OUTPUT)
                || permission.equals(Manifest.permission.MODIFY_AUDIO_SETTINGS)
                || permission.equals("android.permission.FOREGROUND_SERVICE_MICROPHONE")
                || permission.equals("android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION")
                || permission.equals("android.permission.FOREGROUND_SERVICE_CAMERA")
                || permission.equals("android.permission.FOREGROUND_SERVICE_LOCATION")
                || permission.equals("android.permission.FOREGROUND_SERVICE_HEALTH")
                || permission.equals("android.permission.FOREGROUND_SERVICE_DATA_SYNC")
                || permission.equals("android.permission.FOREGROUND_SERVICE_SPECIAL_USE")
                || permission.equals("android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED")
                || permission.equals("android.permission.FOREGROUND_SERVICE_PHONE_CALL")
                || permission.equals("android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE");
    }

    private static int uriDecision(Object[] args) {
        try {
            String uri = null;
            if (args != null) {
                for (Object arg : args) {
                    if (arg instanceof android.net.Uri) uri = arg.toString();
                    else if (uri == null && arg instanceof String && ((String) arg).contains("://")) {
                        uri = (String) arg;
                    }
                }
            }
            top.niunaijun.blackbox.core.ProfilePolicy policy =
                    top.niunaijun.blackbox.core.ProfilePolicy.load(
                            top.niunaijun.blackbox.core.ProfilePolicy.fileFor(
                                    top.niunaijun.blackbox.core.env.BEnvironment.getUserDir(
                                            BActivityThread.getUserId())));
            return top.niunaijun.blackbox.core.UriGrantPolicy.decide(
                    uri, BActivityThread.getUserId(), policy.shareHostMedia,
                    policy.shareHostGoogleProviders);
        } catch (Throwable error) {
            return top.niunaijun.blackbox.core.UriGrantPolicy.DENIED;
        }
    }

    @ProxyMethod("checkUriPermission")
    public static class checkUriPermission extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            int decision = uriDecision(args);
            if (decision == top.niunaijun.blackbox.core.UriGrantPolicy.DENIED) {
                return PackageManager.PERMISSION_DENIED;
            }
            if (decision == top.niunaijun.blackbox.core.UriGrantPolicy.GRANTED) {
                return PERMISSION_GRANTED;
            }
            try {
                return method.invoke(who, args);
            } catch (Throwable error) {
                return PackageManager.PERMISSION_DENIED;
            }
        }
    }

    
    private static boolean isStorageOrMediaPermission(String permission) {
        if (permission == null) return false;
        if (permission.equals(Manifest.permission.READ_EXTERNAL_STORAGE)
                || permission.equals(Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
            return true;
        }
        if (permission.equals(Manifest.permission.READ_MEDIA_AUDIO)
                || permission.equals(Manifest.permission.READ_MEDIA_VIDEO)
                || permission.equals(Manifest.permission.READ_MEDIA_IMAGES)
                || permission.equals("android.permission.READ_MEDIA_VISUAL")
                || permission.equals("android.permission.READ_MEDIA_AURAL")
                || permission.equals(Manifest.permission.ACCESS_MEDIA_LOCATION)) {
            return true;
        }
        if (permission.equals("android.permission.READ_MEDIA_AUDIO_USER_SELECTED")
                || permission.equals("android.permission.READ_MEDIA_VIDEO_USER_SELECTED")
                || permission.equals("android.permission.READ_MEDIA_IMAGES_USER_SELECTED")
                || permission.equals("android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
                || permission.equals("android.permission.READ_MEDIA_AURAL_USER_SELECTED")) {
                return true;
        }
        return false;
    }

    
    @ProxyMethod("setTaskDescription")
    public static class SetTaskDescription extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) {
            return TaskDescriptionCompat.publish(who, method, args);
        }
    }

    @ProxyMethod("setRequestedOrientation")
    public static class setRequestedOrientation extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(who, args);
            } catch (Throwable e) {
                e.printStackTrace();
            }
            return 0;
        }
    }

    @ProxyMethod("registerUidObserver")
    public static class registerUidObserver extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 0;
        }
    }

    @ProxyMethod("unregisterUidObserver")
    public static class unregisterUidObserver extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 0;
        }
    }

    @ProxyMethod("updateConfiguration")
    public static class updateConfiguration extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 0;
        }
    }
}
