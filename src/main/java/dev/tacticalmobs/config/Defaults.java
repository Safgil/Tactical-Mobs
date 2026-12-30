package dev.tacticalmobs.config;

import java.util.ArrayList;
import java.util.List;

/** Помощники для значений по умолчанию. */
final class Defaults {
    private Defaults() {}

    static List<Double> dlist(double... values) {
        List<Double> l = new ArrayList<>();
        for (double v : values) l.add(v);
        return l;
    }

    static List<String> list(String... values) {
        List<String> l = new ArrayList<>();
        for (String v : values) l.add(v);
        return l;
    }
}
