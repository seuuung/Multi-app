package com.multiclone.space;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.loader.ResourcesLoader;
import android.content.res.loader.ResourcesProvider;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import dalvik.system.PathClassLoader;

/** 이 코드는 공간별 독립 UID에서만 실행된다. 외부 인텐트에서 경로나 클래스명을 받지 않는다. */
public final class SpaceApplication extends Application implements Application.ActivityLifecycleCallbacks {
    static volatile ClassLoader guestLoader;
    static String entry;
    static LaunchReport report;
    private long firstScreenAt;
    private int theme;
    private final ResourcesLoader resources = new ResourcesLoader();

    private Application guest;

    // Android는 Application.onCreate보다 먼저 ContentProvider를 생성한다.
    @Override protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(base);
        if (getProcessName().endsWith(":diagnostics")) return;
        report = new LaunchReport(this);
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        if (previous != null) {
            Thread.setDefaultUncaughtExceptionHandler((thread, cause) -> {
                try {
                    report.record(LaunchReport.classify(cause));
                } finally {
                    previous.uncaughtException(thread, cause);
                }
            });
        }
        try {
            PackageManager pm = getPackageManager();
            Bundle config = pm.getApplicationInfo(getPackageName(), PackageManager.GET_META_DATA).metaData;
            String source = config.getString("source");
            String fingerprint = config.getString("certificate");
            if (fingerprint == null || !fingerprint.matches("sha256:[0-9a-f]{64}")) {
                throw new SecurityException();
            }
            byte[] digest = new byte[32];
            for (int i = 0; i < digest.length; i++) {
                digest[i] = (byte) Integer.parseInt(fingerprint.substring(7 + i * 2, 9 + i * 2), 16);
            }
            ApplicationInfo info = pm.getApplicationInfo(source, 0);
            if (!pm.hasSigningCertificate(source, digest, PackageManager.CERT_INPUT_SHA256)) {
                throw new SecurityException();
            }
            Intent launch = pm.getLaunchIntentForPackage(source);
            if (launch == null) throw new PackageManager.NameNotFoundException();
            ActivityInfo activity = pm.getActivityInfo(launch.getComponent(), 0);
            if (!activity.exported || !activity.enabled || !info.enabled ||
                    (activity.permission != null && checkSelfPermission(activity.permission) != PackageManager.PERMISSION_GRANTED)) {
                throw new SecurityException();
            }
            report.stage = LaunchReport.Stage.RESOURCES;
            List<String> paths = new ArrayList<>();
            paths.add(info.sourceDir);
            if (info.splitSourceDirs != null) Collections.addAll(paths, info.splitSourceDirs);
            List<String> nativePaths = new ArrayList<>();
            if (info.nativeLibraryDir != null) nativePaths.add(info.nativeLibraryDir);
            for (String path : paths) {
                try (ParcelFileDescriptor fd = ParcelFileDescriptor.open(new File(path), ParcelFileDescriptor.MODE_READ_ONLY)) {
                    resources.addProvider(ResourcesProvider.loadFromApk(fd));
                }
                for (String abi : android.os.Build.SUPPORTED_ABIS) nativePaths.add(path + "!/lib/" + abi);
            }
            getResources().addLoaders(resources);
            theme = activity.getThemeResource();
            registerActivityLifecycleCallbacks(this);
            report.stage = LaunchReport.Stage.CODE;
            guestLoader = new PathClassLoader(String.join(File.pathSeparator, paths),
                    String.join(File.pathSeparator, nativePaths), SpaceFactory.class.getClassLoader());
            report.stage = LaunchReport.Stage.APPLICATION;
            if (info.className != null && !Application.class.getName().equals(info.className)) {
                // 화면 생성 전에 원본 앱이 초기화하는 전역 상태를 이 공간의 Context에 연결한다.
                guest = Instrumentation.newApplication(
                        guestLoader.loadClass(info.className).asSubclass(Application.class), this);
            }
            entry = activity.targetActivity != null ? activity.targetActivity : activity.name;
        } catch (Exception | LinkageError failed) {
            recordFailure(failed);
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        if (report == null || entry == null) return;
        try {
            if (guest != null) guest.onCreate();
            report.stage = LaunchReport.Stage.ACTIVITY;
        } catch (Exception | LinkageError failed) {
            recordFailure(failed);
        }
    }

    private void recordFailure(Throwable cause) {
        entry = null;
        LaunchReport.Failure failure = LaunchReport.classify(cause);
        report.record(failure);
    }

    @Override public void onActivityPreCreated(Activity activity, Bundle state) {
        if (activity.getClass().getClassLoader() != guestLoader) return;
        if (activity.getClass().getName().equals(entry)) firstScreenAt = android.os.SystemClock.elapsedRealtime();
        if (activity.getResources() != getResources()) activity.getResources().addLoaders(resources);
        if (theme != 0) activity.setTheme(theme);
    }

    @Override public void onActivityCreated(Activity a, Bundle b) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityResumed(Activity a) {
        if (a.getClass().getClassLoader() == guestLoader) report.stage = LaunchReport.Stage.RUNNING;
    }
    @Override public void onActivityPaused(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    @Override public void onActivityDestroyed(Activity a) {
        if (a.isFinishing() && a.getClass().getName().equals(entry)
                && android.os.SystemClock.elapsedRealtime() - firstScreenAt < 1000) {
            report.record(LaunchReport.Failure.EARLY);
        }
    }
}
