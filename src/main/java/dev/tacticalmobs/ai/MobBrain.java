package dev.tacticalmobs.ai;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/** Хранилище тактического состояния мобов (в памяти, не сохраняется в мир). */
public final class MobBrain {
    public static final class State {
        /** Куда копать, если игрока уже не видно: последняя клетка цели и до какого тика её помним. */
        public net.minecraft.core.BlockPos digGoal;
        public long digGoalUntil;
        /** Чей это digGoal, получен ли он «чутьём» кровавой ночи и какой шум уже учтён. */
        public java.util.UUID digPrey;
        public boolean digOmniscient;
        public boolean digByEar;
        /** Зафиксированная точка, которую моб узнал во время кровавой/кошмарной ночи. */
        public boolean digPinned;
        /** Цель, закреплённая именно на время кошмарного события. */
        public boolean digEventPinned;
        public long digNoiseStamp = -1;

        public boolean attached;
        // принудительное движение: приманка или паника
        public Vec3 forcedPos;
        public long forcedUntil;
        public boolean forcedAway;
        // уникальные мобы
        public boolean uniqueAnnounced;
        public long uniqueTimer;
        public long uniqueCooldown;
        // выносливость и спринт
        public float stamina;
        public boolean exhausted;
        public boolean sprinting;
        public long forceSprintUntil;
        // расследование шума / вызов подмоги
        public Vec3 investigatePos;
        public long investigateUntil;
        public long noiseIgnoreBefore = -1;
        public long lastHelpCall;
        // кулдауны
        public long nextWebTime;
        public long nextAimCoverTime;
        public long nextButtonTime;
        public long nextKiteTime;
        public long nextFlankTime;
        public long nextSwapTime;
        public long nextSummonTime;
        public long jumperCooldownUntil;
        // крипер: true, когда игрок на него не смотрит (тогда можно бежать)
        public boolean unwatched;
        // память о цели: где видели игрока в последний раз
        public boolean hadTarget;
        public Vec3 lastTargetPos;
        // агрессия: очки, текущий уровень и метка последнего удара по мобу
        public double aggression;
        public int aggroLevel;
        public int lastHurtStamp;
    }

    private static final Map<Mob, State> STATES = new WeakHashMap<>();

    private MobBrain() {}

    public static State of(Mob mob) {
        return STATES.computeIfAbsent(mob, m -> new State());
    }

    /** true при первом вызове для этого экземпляра моба. */
    public static boolean markAttached(Mob mob) {
        State s = of(mob);
        if (s.attached) return false;
        s.attached = true;
        return true;
    }

    public static void clear() {
        STATES.clear();
    }
}
