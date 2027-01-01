package com.mintmachine.grudge.nemesis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.mintmachine.grudge.Grudge;
import com.mintmachine.grudge.GrudgeConfig;
import com.mintmachine.grudge.invasion.InvasionPlace;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/** A nemesis that has come for its player: it stays on them and uses what it has learned. */
final class Hunt {
    /** Longest a visit lasts. */
    private static final int LONGEST = 6000;
    /** Ticks it goes on shooting without a hit. */
    private static final int MISSES = 600;
    private static final int LOST_SIGHT = 200;
    /** After this long without a way to its player it takes out a bow. */
    private static final int DRAWS_BOW = 60;
    /** It tries to climb sooner than that. */
    private static final int CLIMBS = 20;
    /** It stands there first, so that its player can get ready. */
    private static final int STANDS = 60;

    /** How long it taunts a player who isn't worth a fight. */
    private static final int TAUNTS_FOR = 600;

    final Nemesis nemesis;
    final Mob mob;
    private final ServerBossEvent bar;
    private int ticks;
    private int away;
    private int cannotReach;
    private int missing;
    private int leapIn;
    /** Ticks since it jumped; -1 on the ground. */
    private int inTheAir = -1;
    private int nextLeap = 60;
    private int shoveIn;
    private int nextShove = 40;
    private int nextRoar = 60;
    /** Melee hits taken lately; one is forgotten every second. */
    private int crowded;
    int hitsLanded;
    /** Damage taken this visit, by the scar it leaves. */
    private final double[] wounds = new double[Scar.values().length];
    /** Damage by a style it isn't ready for. */
    private double surprise;
    private boolean spokeOfStyle;
    private boolean spokeOfDeath;
    private int sinceBlow = 1000;
    /** Null for one that keeps to what it has. */
    private final Weapons weapons;
    private boolean spokeOfBow;
    private int nextDash;

    /** Their gear isn't up to it: it only talks, until they start the fight. */
    private boolean spares;
    /** Null below the top. */
    private final Moves moves;
    private boolean spokeOfMoves;
    /** Null for one that casts no spells. */
    private final Casting casting;
    /** Damage the spell it cast last may still do. */
    private double spellDamage;
    /** What its player has hit it with this time, and how often. */
    private final Map<String, Integer> seenSpells = new LinkedHashMap<>();
    private boolean spokeOfSpell;
    private boolean spokeOfTheft;
    private boolean spokeOfDodge;
    private boolean spokeOfMeal;
    private int nextPress = 40;
    private boolean sawMeal;

    /** @param strength of its player, for what it carries */
    Hunt(Nemesis nemesis, Mob mob, double strength, boolean spares) {
        this.nemesis = nemesis;
        this.mob = mob;
        this.spares = spares;
        weapons = Weapons.of(mob, nemesis, strength);
        moves = Moves.has(nemesis, mob) ? new Moves(mob) : null;
        casting = Casting.of(nemesis, mob);
        bar = new ServerBossEvent(nemesis.fullName(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
    }

    ServerLevel level() {
        return (ServerLevel) mob.level();
    }

    void hurt(DamageSource source, CombatStyle style, double amount, ServerPlayer player) {
        Scar scar = Scar.of(source, style);
        if (scar != null) {
            wounds[scar.ordinal()] += amount;
        }
        if (casting != null && style != null && style != CombatStyle.PETS) {
            casting.broken();
        }
        if (style == CombatStyle.MELEE) {
            crowded++;
            sinceBlow = 0;
        }
        if (style != null && nemesis.main != null && !nemesis.knows(style)) {
            surprise += amount;
            if (!spokeOfStyle && surprise > 0.25 * mob.getMaxHealth()) {
                spokeOfStyle = true;
                Talk.say(nemesis, player, Talk.newStyle(style));
                return;
            }
        }
        if (!spokeOfDeath && mob.isAlive() && mob.getHealth() < 0.3F * mob.getMaxHealth()) {
            spokeOfDeath = true;
            Talk.say(nemesis, player, Talk.NEARLY_DEAD);
        }
    }

    /** Gets out of the way of what's about to hit it. */
    boolean dodges(DamageSource source, ServerPlayer player) {
        if (moves == null || ticks <= STANDS || casting != null && casting.busy() || !moves.dodges(source)) {
            return false;
        }
        speakOfMoves(player);
        return true;
    }

    /** What gets through of a spell of its own: each may do as much as a good blow, however many hits it's made of. */
    double spellDamage(double amount) {
        double through = Math.min(amount, spellDamage);
        spellDamage -= through;
        return through;
    }

    void spellLanded(ServerPlayer player) {
        hitsLanded++;
        if (!spokeOfSpell && casting != null && casting.isStolen()) {
            spokeOfSpell = true;
            Talk.say(nemesis, player, Talk.SPELL);
        }
    }

    /** @param spell the part of it that a nemesis may use; empty for none */
    void hitBySpell(String spell, ServerPlayer player) {
        if (spell.isEmpty()) {
            return;
        }
        seenSpells.merge(spell, 1, Integer::sum);
        if (!spokeOfTheft
                && casting != null
                && nemesis.spells.stream()
                        .noneMatch(known -> SpellText.kind(known).equals(SpellText.kind(spell)))) {
            spokeOfTheft = true;
            Talk.say(nemesis, player, Talk.THEFT);
        }
    }

    /** The spells it was hit with, most often first. */
    List<String> seenSpells() {
        List<String> seen = new ArrayList<>(seenSpells.keySet());
        seen.sort(Comparator.comparing(seenSpells::get, Comparator.reverseOrder()));
        return seen;
    }

    /** Aims something it has just shot at where its player will be, or lets it stray: it then goes where they are. */
    void aim(Projectile shot, ServerPlayer player) {
        Vec3 flight = shot.getDeltaMovement();
        Vec3 walks = Tracks.velocity(player);
        double speed = flight.length();
        if (speed < 0.1 || walks == Vec3.ZERO || player.level() != mob.level()) {
            return;
        }
        if (mob.getRandom().nextDouble() < GrudgeConfig.NEMESIS_STRAY_SHOTS.get()) {
            return;
        }
        double ticks =
                Foresight.flight(player.getX() - shot.getX(), player.getZ() - shot.getZ(), walks.x, walks.z, speed);
        shot.setDeltaMovement(flight.add(walks.scale(
                nemesis.leads(ticks, Tracks.sinceTurn(player), mob.getRandom().nextDouble() * 2.0 - 1.0))));
    }

    private void speakOfMoves(ServerPlayer player) {
        if (!spokeOfMoves && player != null) {
            spokeOfMoves = true;
            Talk.say(nemesis, player, Talk.MOVES);
        }
    }

    boolean spares() {
        return spares;
    }

    /** Its player has hit it: now it fights. */
    void provoke(ServerPlayer player) {
        if (!spares) {
            return;
        }
        spares = false;
        ticks = STANDS;
        away = 0;
        cannotReach = 0;
        mob.setNoAi(false);
        steer(true);
        mob.setTarget(player);
        showBar();
        level().playSound(null, mob.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.0F, 0.9F);
        Talk.say(nemesis, player, Talk.PROVOKED);
    }

    /** Whether its own mind moves it. */
    private void steer(boolean itself) {
        for (Goal.Flag flag : Goal.Flag.values()) {
            mob.goalSelector.setControlFlag(flag, itself);
            mob.targetSelector.setControlFlag(flag, itself);
        }
    }

    /** Walks up to its player, looks them over, says what it thinks and goes. @return whether it leaves */
    private boolean taunt(ServerPlayer player) {
        boolean here = player.level() == mob.level() && player.distanceToSqr(mob) < 80.0 * 80.0;
        away = here ? 0 : away + 1;
        if (ticks >= TAUNTS_FOR || away > LOST_SIGHT) {
            return true;
        }
        // those with a brain instead of goals would do as they like
        boolean walks = !(mob instanceof AbstractPiglin);
        if (ticks == STANDS && walks) {
            mob.setNoAi(false);
            steer(false);
        }
        if (mob.getTarget() != null) {
            mob.setTarget(null);
        }
        if (!here) {
            return false;
        }
        if (ticks == STANDS / 2 || ticks == TAUNTS_FOR / 3 || ticks == TAUNTS_FOR * 2 / 3) {
            Talk.say(nemesis, player, Talk.TAUNT);
        }
        if (ticks > STANDS && walks) {
            double distance = mob.distanceTo(player);
            if (distance < 5.0) {
                mob.getNavigation().stop();
            } else if (distance > 7.0 && ticks % 10 == 0) {
                mob.getNavigation().moveTo(player, 1.0);
            }
            mob.getLookControl().setLookAt(player, 30.0F, 30.0F);
        } else {
            mob.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
            mob.setYBodyRot(mob.getYHeadRot());
        }
        return false;
    }

    /** The mark this visit leaves if it gets away: only when it was badly hurt. */
    Scar scar() {
        if (mob.getHealth() > 0.6F * mob.getMaxHealth()) {
            return null;
        }
        int worst = 0;
        for (int i = 1; i < wounds.length; i++) {
            if (wounds[i] > wounds[worst]) {
                worst = i;
            }
        }
        return wounds[worst] > 0.0 ? Scar.values()[worst] : null;
    }

    Nemesis.Ending ending() {
        return spares ? Nemesis.Ending.TAUNTED : away > LOST_SIGHT ? Nemesis.Ending.PLAYER_FLED
                : cannotReach >= givesUp() ? Nemesis.Ending.COULD_NOT_REACH : Nemesis.Ending.OTHER;
    }

    private void greet(ServerPlayer player) {
        if (nemesis.ending == Nemesis.Ending.TAUNTED) {
            Talk.say(nemesis, player, Talk.WORTHY);
        } else if (nemesis.freshScar != null) {
            Talk.say(nemesis, player, Talk.of(nemesis.freshScar));
            nemesis.freshScar = null;
        } else if (nemesis.ending == Nemesis.Ending.PLAYER_FLED) {
            Talk.say(nemesis, player, Talk.YOU_FLED);
        } else if (nemesis.kills == 1) {
            Talk.say(nemesis, player, Talk.AFTER_FIRST);
        } else {
            List<Talk> topics = new ArrayList<>(List.of(Talk.AFTER_MORE));
            if (nemesis.scars != 0) {
                topics.add(Talk.HURT_BEFORE);
            }
            if (nemesis.breaksShields()) {
                topics.add(Talk.SHIELD);
            }
            if (nemesis.bracesForJumps()) {
                topics.add(Talk.JUMPS);
            }
            if (nemesis.chasesRunners()) {
                topics.add(Talk.RUNS);
            }
            Talk.say(nemesis, player, topics.toArray(Talk[]::new));
        }
    }

    /** @return whether it leaves */
    boolean tick(ServerPlayer player) {
        ticks++;
        if (spares) {
            return taunt(player);
        }
        boolean here = player.level() == mob.level() && player.distanceToSqr(mob) < 80.0 * 80.0;
        away = here ? 0 : away + 1;
        if (ticks > LONGEST || away > LOST_SIGHT || cannotReach >= givesUp()) {
            return true;
        }
        bar.setProgress(Mth.clamp(mob.getHealth() / mob.getMaxHealth(), 0.0F, 1.0F));
        if (ticks == STANDS / 2 && here) {
            greet(player);
        }
        if (ticks % 20 == 0 && (nemesis.scars & Scar.BURNED.bit()) != 0) {
            level().sendParticles(ParticleTypes.SMOKE, mob.getX(), mob.getY(0.9), mob.getZ(), 3, 0.2, 0.2, 0.2, 0.01);
        }
        if (ticks == STANDS) {
            mob.setNoAi(false);
        }
        if (!here || ticks < STANDS) {
            if (ticks % 10 == 1) {
                showBar();
            }
            return false;
        }
        if (ticks % 20 == 0) {
            everySecond(player);
        }
        if (casting != null) {
            boolean free = (moves == null || !moves.busy())
                    && leapIn == 0
                    && shoveIn == 0
                    && inTheAir < 0
                    && mob.onGround()
                    && !Swings.isSwinging(mob);
            if (casting.tick(player, free)) {
                spellDamage = 5.0 + nemesis.level;
                if (casting.pretended() && !spokeOfDodge) {
                    spokeOfDodge = true;
                    Talk.say(nemesis, player, Talk.DODGE);
                }
            }
            if (casting.busy()) {
                return false;
            }
        }
        if (moves != null) {
            if (moves.tick(player, cannotReach >= CLIMBS && !InvasionPlace.claimed(player))) {
                speakOfMoves(player);
            }
            if (moves.busy()) {
                return false;
            }
        }
        if (weapons != null && weapons.tick(player, cannotReach >= DRAWS_BOW) && !spokeOfBow) {
            spokeOfBow = true;
            Talk.say(nemesis, player, Talk.BOW);
        }
        nextLeap--;
        nextShove--;
        nextRoar--;
        sinceBlow++;
        nextDash--;
        double distance = mob.distanceTo(player);
        if (nemesis.chasesRunners() && sinceBlow < 80 && distance > 4.5 && nextDash <= 0) {
            // they hit and ran: it's right behind them
            nextDash = 100;
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 50, 2, false, false));
            if (leapIn == 0 && mob.onGround() && distance < 16.0) {
                leapIn = 8;
                nextLeap = 80;
                warn(ParticleTypes.CRIT);
            }
        }
        if (nemesis.predicts() && nemesis.eatsAt > 0.0) {
            watchForMeals(player, distance);
        }
        if (inTheAir >= 0 && ++inTheAir > 3 && mob.onGround()) {
            // or it would walk back to where its old path went on
            inTheAir = -1;
            mob.getNavigation().stop();
            mob.getNavigation().moveTo(player, 1.0);
        }
        if (leapIn > 0 && --leapIn == 0) {
            leap(player);
        } else if (leapIn == 0 && nextLeap <= 0 && mob.onGround() && wantsToLeap(player, distance)) {
            leapIn = 12;
            nextLeap = 100;
            warn(ParticleTypes.CRIT);
        }
        if (shoveIn > 0 && --shoveIn == 0) {
            shove();
        } else if (shoveIn == 0
                && nextShove <= 0
                && crowded >= 3
                && distance < 4.0
                && nemesis.knows(CombatStyle.MELEE)) {
            shoveIn = 15;
            nextShove = 120;
            crowded = 0;
            warn(ParticleTypes.ANGRY_VILLAGER);
        }
        if (nextRoar <= 0 && nemesis.knows(CombatStyle.PETS) && scatterPets()) {
            nextRoar = 100;
        }
        return false;
    }

    /** It knows how badly hurt they are when they stop to eat: it's on them just before, and jumps in when they do. */
    private void watchForMeals(ServerPlayer player, double distance) {
        nextPress--;
        boolean eats = player.isUsingItem() && Tracks.isMeal(player.getUseItem().getUseAnimation());
        // nobody sees it at once
        boolean caught = eats && !sawMeal && player.getTicksUsingItem() >= 8;
        sawMeal = eats && (sawMeal || caught);
        if (!caught && (nextPress > 0 || player.getHealth() > player.getMaxHealth() * (nemesis.eatsAt + 0.05))) {
            return;
        }
        nextPress = 300;
        mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 1, false, false));
        if (caught && leapIn == 0 && mob.onGround() && distance > 4.5 && distance < 16.0) {
            leapIn = 8;
            nextLeap = 80;
            warn(ParticleTypes.CRIT);
        }
        if (caught && !spokeOfMeal) {
            spokeOfMeal = true;
            Talk.say(nemesis, player, Talk.MEAL);
        }
    }

    private void everySecond(ServerPlayer player) {
        showBar();
        crowded = Math.max(0, crowded - 1);
        // it came for one player only
        if (mob.getTarget() != player && mob.canAttack(player)) {
            mob.setTarget(player);
        }
        if (hitsLanded > 0) {
            missing = 0;
        }
        if (mob.distanceTo(player) < 3.5 && mob.hasLineOfSight(player)) {
            cannotReach = 0;
        } else if (mob.onGround() && reaches(mob.getNavigation().createPath(player, 1), player)) {
            cannotReach = 0;
        } else if (shoots(player)) {
            // no reason to give up while it can shoot, unless nothing it shoots gets through
            missing += 20;
            cannotReach = missing > MISSES ? cannotReach + 20 : Math.min(cannotReach + 20, 200);
        } else if (mob.onGround()) {
            // a leap alone doesn't count: someone on a pillar could shoot at it for as long as they like
            cannotReach = hitsLanded > 0 ? 0 : cannotReach + 20;
        }
        hitsLanded = 0;
    }

    void beaten() {
        if (weapons != null) {
            weapons.putAway();
        }
    }

    private static int givesUp() {
        return GrudgeConfig.NEMESIS_GIVES_UP.get() * 20;
    }

    private boolean shoots(ServerPlayer player) {
        return weapons != null && weapons.shoots(player);
    }

    private void showBar() {
        for (ServerPlayer near : level().players()) {
            if (near.distanceToSqr(mob) < 48.0 * 48.0) {
                bar.addPlayer(near);
            } else {
                bar.removePlayer(near);
            }
        }
    }

    /**
     * Whether a path ends at the player. What the path says about itself isn't enough: it can be about where the
     * monster was strolling to, or about the ground far below someone in the air.
     */
    static boolean reaches(Path path, ServerPlayer player) {
        if (path == null || path.getEndNode() == null) {
            return false;
        }
        BlockPos end = path.getEndNode().asBlockPos();
        BlockPos there = player.blockPosition();
        return Math.abs(end.getX() - there.getX()) + Math.abs(end.getZ() - there.getZ()) <= 1
                && Math.abs(end.getY() - there.getY()) <= 2;
    }

    /** Closes in on those who fight from afar, and jumps at anyone it can't walk to. */
    private boolean wantsToLeap(ServerPlayer player, double distance) {
        boolean farFighter = nemesis.knows(CombatStyle.RANGED) || nemesis.knows(CombatStyle.MAGIC)
                || nemesis.knows(CombatStyle.EXPLOSIVES);
        return farFighter && distance > 7.0 && distance < 24.0 || cannotReach >= 100 && distance < 24.0
                // with a bow in hand it stays where it can see, unless it can jump up to them
                && (weapons == null || player.getY() - mob.getY() < 6.0);
    }

    private void leap(ServerPlayer player) {
        Vec3 way = player.position().subtract(mob.position());
        double flat = Math.max(0.1, way.horizontalDistance());
        double speed = Math.min(1.7, 0.35 + flat * 0.095);
        double up = Mth.clamp(0.42 + way.y * 0.08, 0.42, 1.1);
        mob.setDeltaMovement(way.x / flat * speed, up, way.z / flat * speed);
        mob.hasImpulse = true;
        mob.getNavigation().stop();
        inTheAir = 0;
        mob.hurtMarked = true;
        level().playSound(null, mob.blockPosition(), SoundEvents.RAVAGER_ATTACK, SoundSource.HOSTILE, 1.0F, 0.8F);
    }

    /** Pushes everyone in front of it away. */
    private void shove() {
        level().sendParticles(ParticleTypes.SWEEP_ATTACK, mob.getX(), mob.getY(0.5), mob.getZ(), 8, 1.5, 0.3, 1.5, 0.0);
        level().playSound(null, mob.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.0F, 1.2F);
        for (ServerPlayer near : level().players()) {
            if (near.distanceToSqr(mob) < 4.5 * 4.5 && !near.isCreative() && !near.isSpectator()) {
                near.hurt(mob.damageSources().mobAttack(mob), 2.0F + nemesis.level);
                near.knockback(1.1, mob.getX() - near.getX(), mob.getZ() - near.getZ());
                near.hurtMarked = true;
            }
        }
    }

    /** Sends pets and summons near it reeling. It doesn't hurt them. */
    private boolean scatterPets() {
        List<LivingEntity> pets = level().getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(5.0),
                near -> near != mob && near instanceof OwnableEntity pet && pet.getOwnerUUID() != null);
        for (LivingEntity pet : pets) {
            pet.knockback(1.5, mob.getX() - pet.getX(), mob.getZ() - pet.getZ());
            pet.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
            pet.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1));
        }
        if (!pets.isEmpty()) {
            level().playSound(null, mob.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.0F, 1.0F);
        }
        return !pets.isEmpty();
    }

    private void warn(ParticleOptions particles) {
        level().sendParticles(particles, mob.getX(), mob.getY(1.0), mob.getZ(), 12, 0.4, 0.3, 0.4, 0.1);
        level().playSound(null, mob.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.HOSTILE, 0.6F, 1.8F);
    }

    void end(boolean vanish) {
        bar.removeAllPlayers();
        if (vanish && !mob.isRemoved()) {
            vanish(mob);
        }
    }

    static void vanish(Mob mob) {
        if (mob.level() instanceof ServerLevel level) {
            level.sendParticles(
                    ParticleTypes.LARGE_SMOKE, mob.getX(), mob.getY(0.5), mob.getZ(), 30, 0.4, 0.8, 0.4, 0.02);
            level.playSound(
                    null, mob.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 1.0F, 0.7F);
        }
        mob.discard();
        Grudge.LOG.debug("nemesis {} left", mob.getUUID());
    }
}
