package com.mcslop.tensuralotm.mixin.lotmmi;

import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** The LOTM Mystical Item mixins apply only when that mod is installed (it is optional). */
public class LotmmiMixinPlugin implements IMixinConfigPlugin {
    private boolean present;
    private boolean arrodes;

    @Override
    public void onLoad(String mixinPackage) {
        var file = LoadingModList.get() == null ? null : LoadingModList.get().getModFileById("lotmmi");
        present = file != null;
        // Released Mystical Item builds (3.5.0) do not have Arrodes yet; only newer builds ship her parser.
        try {
            arrodes = present && java.nio.file.Files.exists(file.getFile().findResource("com/Maul/lotmmi/arrodes/ArrodesParser.class"));
        } catch (Exception e) {
            arrodes = false;
        }
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith("ArrodesTensuraMixin")) return arrodes;
        return present;
    }

    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String t, ClassNode c, String m, IMixinInfo i) {}
    @Override public void postApply(String t, ClassNode c, String m, IMixinInfo i) {}
}
