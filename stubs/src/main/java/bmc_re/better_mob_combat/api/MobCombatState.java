package bmc_re.better_mob_combat.api;

public interface MobCombatState {
    int bmc$getAttackCooldown();

    void bmc$setAttackCooldown(int ticks);

    int bmc$getIntendedTargetId();
}
