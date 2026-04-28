package com.jakobify.persistentmining.mining;

import net.minecraft.resources.ResourceLocation;

/**
 * Minimal tool identity for matching stored mining progress back to a tool.
 * Additional state can be added later if matching needs to become stricter.
 */
public record StoredToolIdentity(ResourceLocation itemId, String componentsSignature) {
    public static final String EMPTY_COMPONENTS_SIGNATURE = "";

    public StoredToolIdentity(ResourceLocation itemId) {
        this(itemId, EMPTY_COMPONENTS_SIGNATURE);
    }
}
