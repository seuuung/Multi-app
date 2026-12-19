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
    static String error;
    private int theme;
    private final ResourcesLoader resources = new ResourcesLoader();

    @Override public void onCreate() {
        super.onCreate();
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
            guestLoader = new PathClassLoader(String.join(File.pathSeparator, paths),
                    String.join(File.pathSeparator, nativePaths), SpaceFactory.class.getClassLoader());
            if (info.className != null && !Application.class.getName().equals(info.className)) {
                // 화면 생성 전에 원본 앱이 초기화하는 전역 상태를 이 공간의 Context에 연결한다.
                Application guest = Instrumentation.newApplication(
                        guestLoader.loadClass(info.className).asSubclass(Application.class), this);
                guest.onCreate();
            }
            entry = activity.targetActivity != null ? activity.targetActivity : activity.name;
        } catch (PackageManager.NameNotFoundException missing) {
            error = "원본 앱이 설치되어 있고 실행 가능한지 확인해 주세요.";
        } catch (SecurityException denied) {
            error = "원본 앱의 서명 또는 실행 권한을 확인할 수 없어요.";
        } catch (Exception | LinkageError failed) {
            android.util.Log.w("MultiCloneSpace", "원본 앱 초기화 실패", failed);
            error = "이 앱의 실행 파일을 열지 못했어요.";
        }
    }

    @Override public void onActivityPreCreated(Activity activity, Bundle state) {
        if (activity.getClass().getClassLoader() != guestLoader) return;
        if (activity.getResources() != getResources()) activity.getResources().addLoaders(resources);
        if (theme != 0) activity.setTheme(theme);
    }

    @Override public void onActivityCreated(Activity a, Bundle b) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityResumed(Activity a) {}
    @Override public void onActivityPaused(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    @Override public void onActivityDestroyed(Activity a) {}
}
