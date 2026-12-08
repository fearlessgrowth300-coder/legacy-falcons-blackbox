package top.niunaijun.blackbox.fake.service;

import android.os.IBinder;
import java.lang.reflect.Method;
import black.android.os.BRServiceManager;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.BActivityThread;
import top.niunaijun.blackbox.core.GmsCore;
import top.niunaijun.blackbox.fake.hook.BinderInvocationStub;
import top.niunaijun.blackbox.utils.Slog;

/**
 * Isolated profiles do not own the host's biometric enrollment or credential
 * vault, so by default we report unsupported authentication (never a forged
 * success).
 *
 * Google's add-account flow (GmsBiometricPrompt in PreAddAccountActivity) runs a
 * "confirm it's you" challenge unconditionally and treats "no hardware" as a
 * failed challenge, so a cloned Play Store/GMS sign-in can never complete while
 * we stub it. For Google apps only we therefore forward the call to the REAL auth
 * service as the host package: the phone's own fingerprint/PIN prompt appears and
 * the device owner authenticates for real. That is genuine verification, not a
 * fabricated onAuthenticationSucceeded. Every other clone keeps the "no hardware"
 * stub (which lets lockless-style flows skip their credential step).
 */
public final class IAuthServiceProxy extends BinderInvocationStub {
    private static final String SERVICE = "auth";
    // A clone owns no biometric hardware or lock-screen enrollment. Reporting
    // "no hardware" (a terminal state) instead of "unavailable" (treated as a
    // transient failure) lets a caller conclude there is nothing to confirm and
    // skip its device-credential step, the same as any other lockless device.
    private static final int NO_HARDWARE = 12;

    /** The real auth service, captured before this proxy replaces it, so Google apps can run a
     *  genuine owner-authentication prompt as the host package. */
    private static Object sRealService;

    public IAuthServiceProxy() {
        super(BRServiceManager.get().getService(SERVICE));
        sRealService = getWho();
    }

    @Override protected Object getWho() {
        IBinder binder = BRServiceManager.get().getService(SERVICE);
        if (binder == null) return null;
        try {
            return Class.forName("android.hardware.biometrics.IAuthService$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, binder);
        } catch (ReflectiveOperationException error) {
            Slog.w("IAuthServiceProxy", "Biometric adapter unavailable");
            return null;
        }
    }

    @Override protected void inject(Object base, Object proxy) { replaceSystemService(SERVICE); }
    @Override public boolean isBadEnv() { return false; }

    private static boolean isGoogleCaller() {
        return GmsCore.isGoogleAppOrService(BActivityThread.getAppPackageName());
    }

    /**
     * Run the call against the real auth service as the host package (the process uid owns it, so
     * the real service accepts it and shows the owner's genuine prompt). The guest receiver binder
     * is passed through unchanged, so a genuine result flows straight back to the caller.
     */
    private Object forwardToReal(Method method, Object[] args) throws Throwable {
        if (sRealService == null) throw new IllegalStateException("real auth service unavailable");
        String guestPkg = BActivityThread.getAppPackageName();
        Object[] real = args == null ? null : args.clone();
        if (real != null && guestPkg != null) {
            for (int i = 0; i < real.length; i++) {
                if (guestPkg.equals(real[i])) real[i] = BlackBoxCore.getHostPkg();
                else stripAdvancedPromptOptions(real[i]);
            }
        }
        return method.invoke(sRealService, real);
    }

    /**
     * GMS's prompt sets advanced dialog options (custom logo / content-view "more options" button)
     * that the real AuthService gates behind SET_BIOMETRIC_DIALOG_ADVANCED — a privileged permission
     * a clone's uid cannot hold, so the forwarded authenticate() is rejected. Clear those cosmetic
     * fields on the PromptInfo so the call only needs the ordinary biometric permission; the genuine
     * owner prompt still runs, just without GMS's custom logo.
     */
    private static void stripAdvancedPromptOptions(Object arg) {
        if (arg == null || !"android.hardware.biometrics.PromptInfo".equals(arg.getClass().getName())) {
            return;
        }
        setFieldQuietly(arg, "mLogoRes", 0);
        setFieldQuietly(arg, "mLogoBitmap", null);
        setFieldQuietly(arg, "mLogoDescription", null);
        setFieldQuietly(arg, "mContentView", null);
        setFieldQuietly(arg, "mIsContentViewMoreOptionsButtonUsed", false);
    }

    private static void setFieldQuietly(Object target, String field, Object value) {
        try {
            java.lang.reflect.Field f = target.getClass().getDeclaredField(field);
            f.setAccessible(true);
            f.set(target, value);
        } catch (Throwable ignored) {
            // field absent on this Android version — nothing to strip
        }
    }

    @Override public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if (BActivityThread.getAppConfig() == null) return super.invoke(proxy, method, args);
        String name = method.getName();
        // Google sign-in: let the genuine device prompt run so the owner really authenticates.
        if (isGoogleCaller()) {
            switch (name) {
                case "canAuthenticate":
                case "hasEnrolledBiometrics":
                case "authenticate":
                case "cancelAuthentication":
                    try {
                        return forwardToReal(method, args);
                    } catch (Throwable t) {
                        Throwable cause = (t instanceof java.lang.reflect.InvocationTargetException
                                && t.getCause() != null) ? t.getCause() : t;
                        Slog.w("IAuthServiceProxy", "real biometric forward failed on " + name + ": "
                                + cause.getClass().getName() + ": " + cause.getMessage(), cause);
                        // fall through to the stub below
                    }
                    break;
                default:
                    return super.invoke(proxy, method, args);
            }
        }
        switch (name) {
            case "canAuthenticate":
                return NO_HARDWARE;
            case "hasEnrolledBiometrics":
                return false;
            case "authenticate":
                if (args == null || args.length < 4 || args[3] == null) {
                    throw new IllegalStateException("Biometric error receiver is missing");
                }
                // Deliver the documented error callback so the guest can show an
                // error or choose its own fallback instead of waiting forever.
                Class.forName("android.hardware.biometrics.IBiometricServiceReceiver")
                        .getMethod("onError", int.class, int.class, int.class)
                        .invoke(args[3], 0, NO_HARDWARE, 0);
                Slog.i("IAuthServiceProxy", "Reported unavailable biometrics to isolated guest");
                return method.getReturnType() == long.class ? Long.valueOf(-1L) : null;
            case "cancelAuthentication":
                return null; // No host authentication session was started.
            default:
                return super.invoke(proxy, method, args);
        }
    }
}
