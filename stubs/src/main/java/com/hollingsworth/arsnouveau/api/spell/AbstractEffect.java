package com.hollingsworth.arsnouveau.api.spell;

import net.neoforged.neoforge.common.ModConfigSpec;

public abstract class AbstractEffect extends AbstractSpellPart {
    public ModConfigSpec.DoubleValue DAMAGE;
    public ModConfigSpec.DoubleValue AMP_VALUE;
}
