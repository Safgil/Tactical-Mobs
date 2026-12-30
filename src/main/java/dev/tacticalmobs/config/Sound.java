package dev.tacticalmobs.config;

import java.util.*;

public class Sound {
    public double blockBreakRadius = 16;
    public double blockPlaceRadius = 12;
    public double containerOpenRadius = 12;
    public double doorUseRadius = 10;
    public double sprintRadius = 14;
    public double walkRadius = 5;
    public double fallBaseRadius = 8;
    public double fallRadiusPerBlock = 2;
    public double shotRadius = 24;
    /** Множитель радиуса при приседании (Shift). */
    public double sneakMultiplier = 0.4;
    /** Общий множитель слуха мобов. */
    public double hearingMultiplier = 1.0;
    public int noiseLifetimeTicks = 60;
    public int investigateTimeoutTicks = 400;
    public int lookAroundTicks = 60;
}
