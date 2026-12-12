package com.clientm.mixins;

import java.util.Map;
import java.util.concurrent.locks.ReadWriteLock;

import net.minecraft.crash.CrashReport;
import net.minecraft.entity.DataWatcher;
import net.minecraft.util.ReportedException;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Every read of an entity's synced values (burning, sneaking, invisible, health, ...) took a lock and looked the value
 * up in a HashMap with a boxed key. The entries a DataWatcher holds are only added (its two addObject methods) and then
 * changed in place, so they are also kept in an array of the 32 possible ids and read from there; an id not in the
 * array takes the old way. CLIENTM_DATAWATCHER_FAST=0 always takes the old way.
 */
@Mixin(DataWatcher.class)
public abstract class MixinDataWatcher_FastRead {

    @Unique
    private static final boolean clientm$OFF = "0".equals(System.getenv("CLIENTM_DATAWATCHER_FAST"));

    @Shadow
    @Final
    private Map watchedObjects;

    @Shadow
    private ReadWriteLock lock;

    @Unique
    private final DataWatcher.WatchableObject[] clientm$byId = new DataWatcher.WatchableObject[32];

    @Inject(method = "addObject", at = @At("TAIL"))
    private void clientm$remember(int id, Object value, CallbackInfo ci) {
        clientm$keep(id);
    }

    @Inject(method = "addObjectByDataType", at = @At("TAIL"))
    private void clientm$rememberTyped(int id, int type, CallbackInfo ci) {
        clientm$keep(id);
    }

    @Unique
    private void clientm$keep(int id) {
        if (id < 0 || id >= 32) return;
        lock.readLock()
            .lock();
        try {
            clientm$byId[id] = (DataWatcher.WatchableObject) watchedObjects.get(id);
        } finally {
            lock.readLock()
                .unlock();
        }
    }

    /**
     * @author ClientM
     * @reason Lock-free array read for the ids kept above (see the class comment).
     */
    @Overwrite
    private DataWatcher.WatchableObject getWatchedObject(int id) {
        if (id >= 0 && id < 32 && !clientm$OFF) {
            DataWatcher.WatchableObject o = clientm$byId[id];
            if (o != null) return o;
        }
        lock.readLock()
            .lock();
        try {
            return (DataWatcher.WatchableObject) watchedObjects.get(id);
        } catch (Throwable t) {
            CrashReport report = CrashReport.makeCrashReport(t, "Getting synched entity data");
            report.makeCategory("Synched entity data")
                .addCrashSection("Data ID", id);
            throw new ReportedException(report);
        } finally {
            lock.readLock()
                .unlock();
        }
    }
}
