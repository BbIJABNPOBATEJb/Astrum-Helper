package net.astrum.helper.compat;

import net.astrum.helper.mc.PackWatch;
import net.minecraft.client.Minecraft;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Не даёт игре навсегда застрять на логотипе Mojang. Последние шаги загрузки ресурсов ждут своей очереди в потоке игры, а при
 * отключении от сервера игра выбрасывает эту очередь целиком: если отключение пришлось на загрузку пака, она не кончится никогда.
 * Здесь такие шаги запоминаются, и потерянные выполняются.
 */
public final class ReloadTasks {

    private static final Queue<Step> WAITING = new ConcurrentLinkedQueue<>();
    private static Step first;
    private static int ticks;

    private ReloadTasks() {
    }

    private static final class Step implements Runnable {
        private final Runnable task;
        private final AtomicBoolean taken = new AtomicBoolean();

        Step(Runnable task) {
            this.task = task;
        }

        @Override
        public void run() {
            if (!taken.compareAndSet(false, true)) return;
            WAITING.remove(this);
            task.run();
        }
    }

    public static Executor guard(Executor game) {
        return r -> {
            Step s = new Step(r);
            WAITING.add(s);
            game.execute(s);
        };
    }

    /** Каждый тик. Очередь игры пуста, а шаг всё ещё не выполнен — значит, его выбросили. */
    public static void tick(Minecraft mc) {
        Step s = WAITING.peek();
        if (s == null || s != first || mc.getPendingTasksCount() > 0) {
            first = s;
            ticks = 0;
            return;
        }
        if (++ticks < 10) return;
        first = null;
        ticks = 0;
        PackWatch.state().note("загрузка продолжена после отключения");
        System.out.println("[AstrumHelper] отключение прервало загрузку ресурсов, продолжаем: " + WAITING.size());
        for (Step x; (x = WAITING.peek()) != null; ) x.run();
    }
}
