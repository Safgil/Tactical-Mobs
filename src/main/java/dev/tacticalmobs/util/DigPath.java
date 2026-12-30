package dev.tacticalmobs.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Поиск самого быстрого прохода к цели с учётом времени на ломание блоков (A*).
 * Стоимость шага в тиках задаёт вызывающий, поэтому класс не зависит от Minecraft и проверяется отдельно.
 * Шаги: на соседнюю клетку по горизонтали (ровно, ступенькой вверх или вниз), а прямо вниз только над целью.
 */
public final class DigPath {
    private DigPath() {}

    public record Cell(int x, int y, int z) {}

    public interface Cost {
        /** Время шага в тиках (не меньше MIN_STEP) или отрицательное число, если шаг невозможен. */
        double of(Cell from, Cell to);
    }

    /** Стоимость шага по пустому месту. */
    public static final double MIN_STEP = 4.0;
    /** Перевес оценки расстояния: поиск быстрее ценой не всегда идеального пути. */
    private static final double WEIGHT = 1.5;
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private record Open(Cell cell, double g, double f, int order) implements Comparable<Open> {
        @Override
        public int compareTo(Open o) {
            int c = Double.compare(f, o.f);
            return c != 0 ? c : Integer.compare(order, o.order); // порядок делает поиск повторяемым
        }
    }

    /**
     * Путь от start (включительно). Если до goal за maxNodes клеток не добраться, ведёт в клетку, самую близкую
     * к цели. Пустой список: приблизиться не получается.
     */
    public static List<Cell> find(Cell start, Cell goal, Cost cost, int maxNodes) {
        PriorityQueue<Open> open = new PriorityQueue<>();
        Map<Cell, Double> best = new HashMap<>();
        Map<Cell, Cell> parent = new HashMap<>();
        Set<Cell> closed = new HashSet<>();
        int order = 0;
        open.add(new Open(start, 0, estimate(start, goal), order++));
        best.put(start, 0.0);
        Cell nearest = start;
        double nearestH = estimate(start, goal);

        while (!open.isEmpty() && closed.size() < maxNodes) {
            Open cur = open.poll();
            Cell c = cur.cell();
            if (!closed.add(c)) continue;
            double h = estimate(c, goal);
            if (h < nearestH) {
                nearest = c;
                nearestH = h;
            }
            if (c.equals(goal)) break;

            for (int[] side : SIDES) {
                for (int dy = -1; dy <= 1; dy++) {
                    Cell n = new Cell(c.x() + side[0], c.y() + dy, c.z() + side[1]);
                    order = relax(cur, n, goal, cost, open, best, parent, closed, order);
                }
            }
            if (c.x() == goal.x() && c.z() == goal.z() && c.y() > goal.y()) {
                order = relax(cur, new Cell(c.x(), c.y() - 1, c.z()), goal, cost, open, best, parent, closed, order);
            }
        }

        if (nearest.equals(start)) return List.of();
        List<Cell> path = new ArrayList<>();
        for (Cell c = nearest; c != null; c = parent.get(c)) path.add(c);
        Collections.reverse(path);
        return path;
    }

    private static int relax(Open cur, Cell n, Cell goal, Cost cost, PriorityQueue<Open> open,
                             Map<Cell, Double> best, Map<Cell, Cell> parent, Set<Cell> closed, int order) {
        if (closed.contains(n)) return order;
        double step = cost.of(cur.cell(), n);
        if (step < 0) return order;
        double g = cur.g() + step;
        Double old = best.get(n);
        if (old != null && old <= g) return order;
        best.put(n, g);
        parent.put(n, cur.cell());
        open.add(new Open(n, g, g + estimate(n, goal) * WEIGHT, order));
        return order + 1;
    }

    private static double estimate(Cell a, Cell b) {
        int flat = Math.abs(a.x() - b.x()) + Math.abs(a.z() - b.z());
        return MIN_STEP * Math.max(flat, Math.abs(a.y() - b.y()));
    }
}
