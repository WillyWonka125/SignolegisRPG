package io.github.willywonka125.SignolegisRPG.worldgen.survey;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import org.bukkit.Material;
import org.bukkit.RegionAccessor;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;

/**
 * A view of a live world for deferred (main-thread) builds whose block writes skip physics and
 * neighbour updates, like world generation does. Much cheaper per block, and doors, lanterns,
 * ladders etc. can't pop off while the rest of the structure is still being placed.
 */
final class NoPhysicsRegion {
    private NoPhysicsRegion() {}

    static RegionAccessor wrap(World world) {
        return (RegionAccessor) Proxy.newProxyInstance(RegionAccessor.class.getClassLoader(),
                new Class<?>[]{RegionAccessor.class}, (proxy, method, args) -> {
                    String name = method.getName();
                    if (args != null && args.length == 4 && args[0] instanceof Integer x
                            && args[1] instanceof Integer y && args[2] instanceof Integer z) {
                        if (name.equals("setBlockData") && args[3] instanceof BlockData d) {
                            world.getBlockAt(x, y, z).setBlockData(d, false);
                            return null;
                        }
                        if (name.equals("setType") && args[3] instanceof Material m) {
                            world.getBlockAt(x, y, z).setType(m, false);
                            return null;
                        }
                    }
                    try {
                        return method.invoke(world, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }
}
