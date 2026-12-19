package com.multiclone.space;

import android.content.Context;
import android.util.AtomicFile;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** 예외 메시지, 계정, 스택, URL을 저장하지 않는다. */
final class LaunchReport {
    enum Stage {
        VERIFY("원본·서명 확인"), RESOURCES("리소스 로딩"), CODE("클래스 로딩"),
        APPLICATION("앱 초기화"), ACTIVITY("화면 생성"), RUNNING("화면 실행");
        final String label;
        Stage(String text) { label = text; }
    }
    enum Failure {
        MISSING("원본 앱을 찾지 못했어요. 설치 및 사용 설정을 확인해 주세요."),
        PERMISSION("서명 또는 권한 확인에 실패했어요."),
        PROVIDER("원본 전용 데이터 제공자에 접근할 수 없어요."),
        NATIVE("네이티브 라이브러리를 불러올 수 없어요."),
        CLASS("필요한 클래스를 찾지 못했어요."),
        RESOURCE("화면 리소스를 읽지 못했어요."),
        EARLY("시작 화면이 곧바로 닫혔어요. 다른 앱으로 이동했을 수도 있어요."),
        OTHER("앱 실행 중 오류가 발생했어요.");
        final String label;
        Failure(String text) { label = text; }
    }

    private final AtomicFile file;
    volatile Stage stage = Stage.VERIFY;
    LaunchReport(Context context) {
        file = new AtomicFile(new File(context.getNoBackupFilesDir(), "space_last_failure"));
    }

    static Failure classify(Throwable cause) {
        for (int i = 0; cause != null && i < 16; i++, cause = cause.getCause()) {
            if (cause instanceof UnsatisfiedLinkError) return Failure.NATIVE;
            if (cause instanceof SecurityException) {
                String message = cause.getMessage();
                return message != null && message.contains("provider") ? Failure.PROVIDER : Failure.PERMISSION;
            }
            if (cause instanceof ClassNotFoundException || cause instanceof NoClassDefFoundError) return Failure.CLASS;
            if (cause instanceof android.content.res.Resources.NotFoundException) return Failure.RESOURCE;
            if (cause instanceof android.content.pm.PackageManager.NameNotFoundException) return Failure.MISSING;
        }
        return Failure.OTHER;
    }

    synchronized void record(Failure failure) {
        FileOutputStream stream = null;
        try {
            stream = file.startWrite();
            DataOutputStream out = new DataOutputStream(stream);
            out.writeLong(System.currentTimeMillis());
            out.writeUTF(stage.name());
            out.writeUTF(failure.name());
            file.finishWrite(stream);
        } catch (IOException | RuntimeException ignored) {
            if (stream != null) file.failWrite(stream);
        }
    }

    String read() {
        try (DataInputStream in = new DataInputStream(file.openRead())) {
            long time = in.readLong();
            Stage saved = Stage.valueOf(in.readUTF());
            Failure failure = Failure.valueOf(in.readUTF());
            return java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(time))
                    + "\n" + saved.label + " · " + failure.name() + "\n" + failure.label;
        } catch (IOException | IllegalArgumentException ignored) {
            return "기록된 실행 오류가 없어요.";
        }
    }
}
