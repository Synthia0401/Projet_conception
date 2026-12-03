package fr.cytech.philosophes.common.clock;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("unit")
class LamportClockTest {

    @Test
    void startsAtZero() {
        assertEquals(0, new LamportClock().current());
    }

    @Test
    void tickIncrementsTheClock() {
        LamportClock clock = new LamportClock();
        assertEquals(1, clock.tick());
        assertEquals(2, clock.tick());
        assertEquals(2, clock.current());
    }

    @Test
    void receiveWithBiggerTimestamp() {
        LamportClock clock = new LamportClock();
        clock.tick();                          // H = 1
        assertEquals(11, clock.onReceive(10)); // max(1, 10) + 1
    }

    @Test
    void receiveWithSmallerTimestamp() {
        LamportClock clock = new LamportClock();
        for (int i = 0; i < 5; i++) clock.tick(); // H = 5
        assertEquals(6, clock.onReceive(2));      // max(5, 2) + 1
    }

    @Test
    void receiveIsAlwaysAfterSend() {
        LamportClock sender = new LamportClock();
        LamportClock receiver = new LamportClock();
        long sent = sender.tick();
        long received = receiver.onReceive(sent);
        assertTrue(received > sent);
    }

    @Test
    void concurrentTicksAreNotLost() throws InterruptedException {
        LamportClock clock = new LamportClock();
        int threads = 8, ticksPerThread = 10_000;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        for (int t = 0; t < threads; t++) {
            pool.submit(() -> {
                start.await();
                for (int i = 0; i < ticksPerThread; i++) clock.tick();
                return null;
            });
        }
        start.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        assertEquals((long) threads * ticksPerThread, clock.current());
    }
}
