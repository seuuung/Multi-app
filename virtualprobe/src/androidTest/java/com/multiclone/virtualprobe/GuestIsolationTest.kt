package com.multiclone.virtualprobe

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class GuestIsolationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val host = instrumentation.targetContext
    private val apk = File(instrumentation.context.applicationInfo.sourceDir)

    private class Connection : ServiceConnection {
        val ready = CompletableFuture<IGuest>()
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            ready.complete(IGuest.Stub.asInterface(binder))
        }
        override fun onServiceDisconnected(name: ComponentName) {
            ready.completeExceptionally(IllegalStateException("게스트 연결 종료"))
        }
    }

    private fun <T> withGuest(id: String, block: (IGuest) -> T): T {
        val connection = Connection()
        val intent = Intent(host, GuestService::class.java)
        check(host.bindIsolatedService(intent, Context.BIND_AUTO_CREATE, id, host.mainExecutor, connection))
        try {
            val guest = connection.ready.get(15, TimeUnit.SECONDS)
            val state = File(host.filesDir, id)
            ParcelFileDescriptor.open(apk, ParcelFileDescriptor.MODE_READ_ONLY).use {
                guest.start(it, if (state.exists()) state.readText() else "")
            }
            val result = block(guest)
            state.writeText(guest.exchange(""))
            return result
        } finally {
            host.unbindService(connection)
        }
    }

    @Test
    fun separateProcessesAndRestoreOnlyAssignedState() {
        val ids = List(3) { "guest" + UUID.randomUUID().toString().replace("-", "") }
        val marker = File.createTempFile("host", ".txt", host.filesDir)
        try {
            marker.writeText("private")
            assertTrue(probe.Session.canRead(marker.path))
            val stopped = CountDownLatch(ids.size)
            withGuest(ids[0]) { a ->
                withGuest(ids[1]) { b ->
                    withGuest(ids[2]) { c ->
                        val guests = listOf(a, b, c)
                        assertEquals(4, (guests.map { it.uid() } + Process.myUid()).distinct().size)
                        assertEquals(4, (guests.map { it.pid() } + Process.myPid()).distinct().size)
                        guests.forEachIndexed { index, guest ->
                            assertFalse(guest.canRead(marker.path))
                            assertEquals("", guest.exchange(ids[index]))
                        }
                        guests.forEachIndexed { index, guest ->
                            assertEquals(ids[index], guest.exchange(ids[index]))
                        }
                        guests.forEach { it.asBinder().linkToDeath({ stopped.countDown() }, 0) }
                    }
                }
            }
            // 동일 이름으로 다시 바인딩하기 전에 기존 서비스 프로세스의 종료를 확인한다.
            assertTrue("격리 서비스 종료 대기 시간 초과", stopped.await(15, TimeUnit.SECONDS))
            val removed = ids[1]
            assertTrue(File(host.filesDir, removed).delete())
            ids.reversed().forEach { id ->
                withGuest(id) { guest ->
                    ids.map { File(host.filesDir, it) }.filter { it.exists() }.forEach {
                        assertFalse(guest.canRead(it.path))
                    }
                    assertEquals(if (id == removed) "" else id, guest.exchange(id))
                }
            }
        } finally {
            marker.delete()
            ids.forEach { File(host.filesDir, it).delete() }
        }
    }
}
