package com.multiclone.space;

import android.app.Activity;
import android.app.AppComponentFactory;
import android.content.Intent;
import android.content.pm.ApplicationInfo;

import java.net.URL;

public final class SpaceFactory extends AppComponentFactory {
    // 레이아웃 인플레이터와 상태 복원도 Activity와 동일한 원본 클래스를 조회해야 한다.
    @Override public ClassLoader instantiateClassLoader(ClassLoader cl, ApplicationInfo info) {
        return new ClassLoader(cl) {
            @Override protected Class<?> findClass(String name) throws ClassNotFoundException {
                ClassLoader guest = SpaceApplication.guestLoader;
                if (guest == null) throw new ClassNotFoundException(name);
                return guest.loadClass(name);
            }

            @Override protected URL findResource(String name) {
                ClassLoader guest = SpaceApplication.guestLoader;
                return guest == null ? null : guest.getResource(name);
            }
        };
    }

    @Override public Activity instantiateActivity(ClassLoader cl, String name, Intent intent)
            throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        if (GuestActivity.class.getName().equals(name) && SpaceApplication.entry != null) {
            try {
                return super.instantiateActivity(SpaceApplication.guestLoader, SpaceApplication.entry, intent);
            } catch (Exception | LinkageError failure) {
                LaunchReport.Failure type = LaunchReport.classify(failure);
                SpaceApplication.report.record(type);
            }
        }
        return super.instantiateActivity(cl, name, intent);
    }
}
