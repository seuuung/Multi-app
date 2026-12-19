package probe;

import java.io.FileInputStream;
import java.io.IOException;

// 호스트 APK에 포함되지 않는 테스트 게스트. 정적 상태가 프로세스 간 섞이는지 확인한다.
public final class Session {
    private static String state = "";

    public static String exchange(String next) {
        String previous = state;
        state = next;
        return previous;
    }

    public static boolean canRead(String path) {
        try (FileInputStream stream = new FileInputStream(path)) {
            return stream.read() >= 0;
        } catch (IOException denied) {
            return false;
        }
    }
}
