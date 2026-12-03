package dev.movingcastle.interstice.ports.concilium.client;

import dev.movingcastle.interstice.ports.concilium.ConciliumContent;
import net.minecraft.client.model.geom.ModelLayerLocation;

/** The fae group's model layers, moved from Thaumic Concilium's {@code TCModelLayers} (split, 2026-12-03). */
public final class CModelLayers {
    public static final ModelLayerLocation FAE = new ModelLayerLocation(ConciliumContent.id("fae"), "main");
    public static final ModelLayerLocation GIBBET_CART = new ModelLayerLocation(ConciliumContent.id("gibbet_cart"), "main");
    public static final ModelLayerLocation RAVAGER_GEAR = new ModelLayerLocation(ConciliumContent.id("ravager_gear"), "main");

    private CModelLayers() {
    }
}
