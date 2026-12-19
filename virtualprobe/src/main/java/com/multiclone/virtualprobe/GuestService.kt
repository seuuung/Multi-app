package com.multiclone.virtualprobe

import android.app.Service
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.os.Process
import dalvik.system.InMemoryDexClassLoader
import java.nio.ByteBuffer
import java.util.zip.ZipInputStream

/** 외부에 노출하지 않는 검증 전용 서비스. 테스트 APK 안의 지정된 클래스만 실행한다. */
class GuestService : Service() {
    private val guest = object : IGuest.Stub() {
        private lateinit var entry: Class<*>

        override fun uid() = Process.myUid()
        override fun pid() = Process.myPid()

        @Synchronized
        override fun start(testApk: ParcelFileDescriptor, savedState: String) {
            val dex = ZipInputStream(ParcelFileDescriptor.AutoCloseInputStream(testApk)).use { zip ->
                check(!::entry.isInitialized)
                val buffers = mutableListOf<ByteBuffer>()
                while (true) {
                    val item = zip.nextEntry ?: break
                    if (item.name.matches(Regex("classes[0-9]*[.]dex"))) {
                        buffers.add(ByteBuffer.wrap(zip.readBytes()))
                    }
                }
                buffers.toTypedArray()
            }
            val loader = InMemoryDexClassLoader(dex, ClassLoader.getSystemClassLoader().parent)
            entry = loader.loadClass("probe.Session")
            check(entry.classLoader === loader)
            exchange(savedState)
        }

        @Synchronized
        override fun exchange(nextState: String): String =
            entry.getMethod("exchange", String::class.java).invoke(null, nextState) as String

        override fun canRead(path: String): Boolean =
            entry.getMethod("canRead", String::class.java).invoke(null, path) as Boolean
    }

    override fun onBind(intent: Intent) = guest
}
