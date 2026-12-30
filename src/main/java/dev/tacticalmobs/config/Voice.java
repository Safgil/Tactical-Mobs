package dev.tacticalmobs.config;

import java.util.*;

public class Voice {
    /** Громкость (dBFS), ниже которой голос игнорируется. */
    public double thresholdDb = -42.0;
    /** Громкость (dBFS), при которой радиус максимальный. */
    public double maxDb = -12.0;
    public double minRadius = 6;
    public double maxRadius = 36;
    public double whisperMultiplier = 0.3;
    /** Как часто (в тиках) один игрок может создавать источник шума голосом. */
    public int emitIntervalTicks = 5;
}
