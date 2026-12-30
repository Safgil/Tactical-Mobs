package dev.tacticalmobs.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Разбор линии «моб - цель» (прямой или углом) по клеткам: есть ли на ней переправа через лаву или воду.
 * Не зависит от Minecraft: мир описывается через {@link Terrain}.
 */
public final class HazardLine {
    public enum Cell { SOLID, LAVA, WATER, GAP, WALL }

    public enum Type { LAVA, WATER }

    /** Что в столбце. floorY имеет смысл для SOLID; lavaAtFeet: лава на уровне ног (настил надо поднять на блок). */
    public record Probe(Cell cell, int floorY, boolean lavaAtFeet) {}

    public interface Terrain {
        Probe probe(int x, int z, int floorY);
    }

    public record Point(int x, int y, int z) {}

    /**
     * path: берег (на нём стоит пол под мобом), затем клетки настила, затем клетка на другом берегу.
     * width: сколько клеток настила (столько блоков нужно в худшем случае).
     */
    public record Crossing(Type type, List<Point> path, int width) {}

    private HazardLine() {}

    /** Клетки от старта до цели без диагональных шагов. */
    static List<int[]> line(int x0, int z0, int x1, int z1) {
        List<int[]> out = new ArrayList<>();
        int dx = Math.abs(x1 - x0), dz = Math.abs(z1 - z0);
        int sx = Integer.signum(x1 - x0), sz = Integer.signum(z1 - z0);
        int x = x0, z = z0, ix = 0, iz = 0;
        out.add(new int[]{x, z});
        while (ix < dx || iz < dz) {
            // шагаем по той оси, где отстаём от идеальной прямой
            if (iz >= dz || (ix < dx && (1L + 2 * ix) * dz <= (1L + 2 * iz) * dx)) {
                x += sx;
                ix++;
            } else {
                z += sz;
                iz++;
            }
            out.add(new int[]{x, z});
        }
        return out;
    }

    /** Первая переправа через жидкость на пути или null (нет жидкости, стена, нет другого берега, слишком широко). */
    public static Crossing find(Terrain terrain, int x0, int floorY, int z0, int x1, int z1, int maxWidth) {
        Crossing direct = along(terrain, line(x0, z0, x1, z1), floorY, maxWidth);
        if (direct != null || x0 == x1 || z0 == z1) return direct;
        // обход углом, только для лавы: воду в стороне от прямой мостить незачем
        Crossing best = null;
        for (List<int[]> route : List.of(corner(x0, z0, x1, z0, x1, z1), corner(x0, z0, x0, z1, x1, z1))) {
            Crossing c = along(terrain, route, floorY, maxWidth);
            if (c != null && c.type() == Type.LAVA && (best == null || c.width() < best.width())) best = c;
        }
        return best;
    }

    /** Два прямых отрезка через угловую клетку (cx, cz). */
    private static List<int[]> corner(int x0, int z0, int cx, int cz, int x1, int z1) {
        List<int[]> out = line(x0, z0, cx, cz);
        List<int[]> second = line(cx, cz, x1, z1);
        out.addAll(second.subList(1, second.size()));
        return out;
    }

    private static Crossing along(Terrain terrain, List<int[]> cells, int floorY, int maxWidth) {
        int y = floorY;
        int i = 1;
        while (i < cells.size()) {
            Probe p = terrain.probe(cells.get(i)[0], cells.get(i)[1], y);
            if (p.cell() == Cell.WALL) return null;
            if (p.cell() == Cell.SOLID) {
                y = p.floorY(); // берег может идти ступеньками
                i++;
                continue;
            }
            // начался разрыв: идём до твёрдой земли
            int start = i;
            boolean lava = false, water = false, raise = false;
            while (i < cells.size()) {
                p = terrain.probe(cells.get(i)[0], cells.get(i)[1], y);
                if (p.cell() == Cell.SOLID) break;
                if (p.cell() == Cell.WALL) return null;
                lava |= p.cell() == Cell.LAVA;
                water |= p.cell() == Cell.WATER;
                raise |= p.lavaAtFeet();
                i++;
            }
            if (i >= cells.size()) return null; // другого берега нет
            if (!lava && !water) { // сухая яма: ею занимается обычный мост
                y = p.floorY();
                continue;
            }
            int width = i - start;
            if (width > maxWidth) return null;

            int deck = raise ? y + 1 : y;
            List<Point> path = new ArrayList<>(width + 2);
            path.add(new Point(cells.get(start - 1)[0], y, cells.get(start - 1)[1]));
            for (int k = start; k < i; k++) path.add(new Point(cells.get(k)[0], deck, cells.get(k)[1]));
            path.add(new Point(cells.get(i)[0], p.floorY(), cells.get(i)[1]));
            return new Crossing(lava ? Type.LAVA : Type.WATER, List.copyOf(path), width);
        }
        return null;
    }
}
