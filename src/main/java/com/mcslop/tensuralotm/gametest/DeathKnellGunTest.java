package com.mcslop.tensuralotm.gametest;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.artifact.DeathKnellItem;
import com.mcslop.tensuralotm.artifact.KnellMode;
import com.mcslop.tensuralotm.compat.irons.DeathKnellGun;
import de.jakob.lotm.util.BeyonderData;
import io.redspace.irons_artifice.entity.Bullet;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.GunplayManager;
import io.redspace.irons_artifice.registry.IronsArtificeItems;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Death Knell as one of Iron's Arms 'n Artifice's guns. Called by BridgeGameTests only when that mod is loaded. */
final class DeathKnellGunTest {
    private DeathKnellGunTest() {}

    private record Step(Runnable act, Runnable check) {}

    /** High above the other tests: a finished test sweeps away every mob near it. */
    private static final int UP = 42;

    private static void face(GameTestHelper h, ServerPlayer p, LivingEntity target) {
        Vec3 at = h.absoluteVec(new Vec3(2.5, UP, 1.5));
        p.teleportTo(h.getLevel(), at.x, at.y, at.z, java.util.Set.of(), 0, 0);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
    }

    private static void fire(GameTestHelper h, ServerPlayer p, Vec3 direction) {
        p.setOldPosAndRot();                          // standing still: Iron's widens the spread of a moving shooter, and we just teleported
        var outcome = GunplayManager.tryFire(p, direction);
        h.assertTrue(outcome.fired(), "The gun should fire: " + outcome);
    }

    static void run(GameTestHelper h, ServerPlayer p, ServerPlayer plain) {
        ItemStack gun = new ItemStack(com.mcslop.tensuralotm.artifact.ArtifactItems.DEATH_KNELL.get());
        h.assertTrue(gun.getItem() instanceof DeathKnellGun, "With Iron's Arms, Death Knell should be one of its guns");
        p.setItemInHand(InteractionHand.MAIN_HAND, gun);
        ItemStack held = p.getMainHandItem();

        // Reloads with Iron's bullets
        GunItem.setMagazine(held, GunItem.getMagazine(held).with(0));
        h.assertTrue(!GunplayManager.tryFire(p, p.getLookAngle()).fired(), "An empty gun should not fire");
        p.getInventory().add(new ItemStack(IronsArtificeItems.BULLET.get(), 10));
        var reload = GunplayManager.attemptFinishReload(p, held, 0);
        h.assertTrue(GunItem.getMagazine(held).count() == 6 && p.getInventory().countItem(IronsArtificeItems.BULLET.get()) == 4,
                "Reload " + reload + ": " + GunItem.getMagazine(held).count() + " loaded, " + p.getInventory().countItem(IronsArtificeItems.BULLET.get()) + " left");

        Mob golem = h.spawn(EntityType.IRON_GOLEM, 2, UP, 5);
        golem.setNoAi(true);
        float full = golem.getMaxHealth();
        Mob[] cow = new Mob[1];
        float[] dealt = new float[KnellMode.values().length];
        float[] lethal = new float[3];
        float[] spirit = new float[1];
        List<Step> steps = new ArrayList<>();
        List<String> heard = new ArrayList<>();                                           // each mode has its own shot, and leaves the others' alone
        java.util.function.Consumer<io.redspace.irons_artifice.api.GunShootEvent.Post> ear = e -> {
            if (e.getEntity() == p || e.getEntity() == plain) heard.add(e.getShotProfile().peek(io.redspace.irons_artifice.data.ShotComponents.GUNSHOT_SOUND)
                    .getBaseSound().soundEvent().getRegisteredName().replace("tensuralotm:death_knell.shot.", ""));
        };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(io.redspace.irons_artifice.api.GunShootEvent.Post.class, ear);

        for (KnellMode mode : new KnellMode[]{KnellMode.NORMAL, KnellMode.WEAKNESS, KnellMode.SLAUGHTER}) {
            steps.add(new Step(() -> {
                golem.setHealth(full);
                face(h, p, golem);
                DeathKnellItem.setMode(held, mode);
                BeyonderData.setSpirituality(p, BeyonderData.getMaxSpirituality(p));
                spirit[0] = BeyonderData.getSpirituality(p);
                if (mode == KnellMode.NORMAL) h.assertTrue(DeathKnellItem.phobia(p) == null, "No price before its power is used");
                // The weakness shot finds its mark even when the barrel is a little off
                fire(h, p, mode == KnellMode.WEAKNESS ? p.getLookAngle().yRot(0.06f) : p.getLookAngle());
            }, () -> {
                dealt[mode.ordinal()] = full - golem.getHealth();
                float spent = spirit[0] - BeyonderData.getSpirituality(p);
                TensuraLotm.LOGGER.info("[test] Death Knell {}: {} damage, {} spirituality, phobia {}", mode, dealt[mode.ordinal()], spent, DeathKnellItem.phobia(p));
                h.assertTrue(dealt[mode.ordinal()] > 0, mode + " should hurt the golem");
                h.assertTrue((DeathKnellItem.phobia(p) != null) == (mode != KnellMode.NORMAL), mode + " and its price: " + DeathKnellItem.phobia(p));
                h.assertTrue(mode == KnellMode.NORMAL ? spent <= 0 : spent > 0, mode + " spent " + spent);
            }));
        }
        for (int i = 0; i < 3; i++) {
            int shot = i;
            steps.add(new Step(() -> {
                if (shot == 0) golem.setHealth(full);
                face(h, p, golem);
                DeathKnellItem.setMode(held, KnellMode.LETHAL);
                BeyonderData.setSpirituality(p, BeyonderData.getMaxSpirituality(p));
                lethal[shot] = golem.getHealth();
                // It hits the weakness wherever you shoot
                fire(h, p, p.getLookAngle().yRot(0.5f));
            }, () -> {
                lethal[shot] -= golem.getHealth();
                h.assertTrue(lethal[shot] > 0, "Lethal shot " + (shot + 1) + " missed");
                if (shot < 2) return;
                h.assertTrue(lethal[0] > dealt[KnellMode.WEAKNESS.ordinal()] && lethal[2] > lethal[0] * 1.3f,
                        "The third lethal shot should toll: " + lethal[0] + ", " + lethal[1] + ", " + lethal[2]);
                h.assertTrue(GunItem.getMagazine(held).count() == 0, "Six shots, six rounds: " + GunItem.getMagazine(held).count());
                golem.discard();
            }));
        }
        steps.add(new Step(() -> {                                                        // a weak creature dies outright, even to pellets
            cow[0] = h.spawn(EntityType.COW, 2, UP, 5);
            cow[0].setNoAi(true);
            GunItem.setMagazine(held, GunItem.getMagazine(held).with(6));
            face(h, p, cow[0]);
            DeathKnellItem.setMode(held, KnellMode.LETHAL_SLAUGHTER);
            BeyonderData.setSpirituality(p, BeyonderData.getMaxSpirituality(p));
            fire(h, p, p.getLookAngle());
        }, () -> h.assertTrue(cow[0].isDeadOrDying(), "A lethal slaughter should kill a cow, has " + cow[0].getHealth())));
        LivingEntity[] second = new LivingEntity[1];
        steps.add(new Step(() -> {                                                        // without spirituality it is only a revolver
            Mob g = h.spawn(EntityType.IRON_GOLEM, 2, UP, 5);
            g.setNoAi(true);
            second[0] = g;
            ItemStack other = new ItemStack(gun.getItem());
            DeathKnellItem.setMode(other, KnellMode.LETHAL);
            plain.setItemInHand(InteractionHand.MAIN_HAND, other);
            GunItem.setMagazine(plain.getMainHandItem(), GunItem.getMagazine(other).with(6));
            face(h, plain, g);
            fire(h, plain, plain.getLookAngle());
        }, () -> {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(ear);
            List<String> want = List.of("normal", "weakness", "slaughter", "lethal", "lethal", "lethal", "lethal_slaughter", "normal");
            h.assertTrue(heard.equals(want), "The shots should sound like their modes, heard " + heard);
            float shot = full - second[0].getHealth();
            h.assertTrue(shot > 0 && shot < dealt[KnellMode.WEAKNESS.ordinal()] && DeathKnellItem.phobia(plain) == null,
                    "A plain player's shot: " + shot + ", phobia " + DeathKnellItem.phobia(plain));
            h.assertTrue(dealt[KnellMode.SLAUGHTER.ordinal()] > dealt[KnellMode.WEAKNESS.ordinal()]
                    && dealt[KnellMode.WEAKNESS.ordinal()] > dealt[KnellMode.NORMAL.ordinal()], "Each mode should outdo the last");
            TensuraLotm.LOGGER.info("[test] Death Knell lethal {}/{}/{}, plain player {}", lethal[0], lethal[1], lethal[2], shot);
        }));

        next(h, steps, 0);
    }

    private static void next(GameTestHelper h, List<Step> steps, int i) {
        if (i >= steps.size()) {
            h.succeed();
            return;
        }
        steps.get(i).act().run();
        land(h, steps, i);
    }

    /** Waits out the fire delay, then flies the bullets home (the test chunk may not have started ticking its entities yet). */
    private static void land(GameTestHelper h, List<Step> steps, int i) {
        h.runAfterDelay(30, () -> {
            var here = new net.minecraft.world.phys.AABB(h.absolutePos(net.minecraft.core.BlockPos.ZERO)).inflate(60);
            for (Bullet bullet : h.getLevel().getEntitiesOfClass(Bullet.class, here)) {
                for (int t = 0; t < 5 && !bullet.isRemoved(); t++) bullet.tick();
                bullet.discard();
            }
            for (Mob mob : h.getLevel().getEntitiesOfClass(Mob.class, here)) mob.invulnerableTime = 0;
            steps.get(i).check().run();
            next(h, steps, i + 1);
        });
    }
}
