package dev.tacticalmobs.util;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;

/** Мини-планировщик отложенных задач (в тиках игрового времени мира). */
public final class Scheduler {
    private record Task(ServerLevel level, long dueTime, Runnable action, boolean onFlush) {}

    private static final List<Task> TASKS = new ArrayList<>();

    private Scheduler() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (TASKS.isEmpty()) return;
            List<Task> ready = new ArrayList<>();
            TASKS.removeIf(t -> {
                if (t.level().getGameTime() >= t.dueTime()) {
                    ready.add(t);
                    return true;
                }
                return false;
            });
            for (Task t : ready) t.action().run();
        });
    }

    public static void runLater(ServerLevel level, int delayTicks, Runnable action) {
        TASKS.add(new Task(level, level.getGameTime() + delayTicks, action, true));
    }

    /** Для задач, которые что-то ломают (взрыв, поджог): при остановке сервера они отменяются. */
    public static void runLaterDroppable(ServerLevel level, int delayTicks, Runnable action) {
        TASKS.add(new Task(level, level.getGameTime() + delayTicks, action, false));
    }

    /** Перед остановкой сервера выполняет уборочные задачи (чтобы паутина не осталась навсегда), остальные отбрасывает. */
    public static void flush() {
        List<Task> all = new ArrayList<>(TASKS);
        TASKS.clear();
        for (Task t : all) if (t.onFlush()) t.action().run();
    }

    public static void clear() {
        TASKS.clear();
    }
}
