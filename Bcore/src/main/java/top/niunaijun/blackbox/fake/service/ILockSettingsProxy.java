package top.niunaijun.blackbox.fake.service;

import java.lang.reflect.Method;

import black.android.os.BRServiceManager;
import top.niunaijun.blackbox.app.BActivityThread;
import top.niunaijun.blackbox.core.GmsCore;
import top.niunaijun.blackbox.fake.hook.BinderInvocationStub;

/**
 * GMS add-account decides a screen-lock confirmation is required by asking whether the
 * device has a secure lock. KeyguardManager/LockPatternUtils reads that through
 * ILockSettings ("lock_settings"), not through ITrustManager, so {@link ITrustManagerProxy}
 * alone never gets consulted. A clone has no lock credential of its own, so report it as
 * lockless here (Google apps only) and GMS skips the confirmation the way it does on any
 * real device without a screen lock. This reports the truth about the virtual device; it
 * does NOT forge a successful credential confirmation.
 */
public final class ILockSettingsProxy extends BinderInvocationStub {
    private static final String SERVICE = "lock_settings";
    // LockPatternUtils.CREDENTIAL_TYPE_NONE
    private static final int CREDENTIAL_TYPE_NONE = -1;

    public ILockSettingsProxy() { super(BRServiceManager.get().getService(SERVICE)); }

    @Override protected Object getWho() {
        return asInterface("com.android.internal.widget.ILockSettings",
                BRServiceManager.get().getService(SERVICE));
    }

    @Override protected void inject(Object base, Object proxy) { replaceSystemService(SERVICE); }
    @Override public boolean isBadEnv() { return false; }

    @Override public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if (BActivityThread.getAppConfig() != null
                && GmsCore.isGoogleAppOrService(BActivityThread.getAppPackageName())) {
            switch (method.getName()) {
                case "getCredentialType":
                    return CREDENTIAL_TYPE_NONE;
                case "havePassword":
                case "havePattern":
                case "haveStrongAuth":
                    return false;
            }
        }
        return super.invoke(proxy, method, args);
    }
}
