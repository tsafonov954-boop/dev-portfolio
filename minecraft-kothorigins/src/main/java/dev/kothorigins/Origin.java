package dev.kothorigins;

import org.bukkit.Material;

import java.util.List;

record Origin(String id, String displayName, Material icon, List<String> description,
              List<EffectSpec> passives, Ability primary, Ability secondary) {

    Ability ability(int slot) {
        return slot == 2 ? secondary : primary;
    }
}
