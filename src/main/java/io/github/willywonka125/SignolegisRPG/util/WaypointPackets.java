package io.github.willywonka125.SignolegisRPG.util;

import java.util.Optional;
import java.util.UUID;

import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

import net.minecraft.core.Vec3i;
import net.minecraft.network.protocol.game.ClientboundTrackedWaypointPacket;
import net.minecraft.world.waypoints.Waypoint;

/**
 * A tiny "packet library" for the locator bar: shows one player a waypoint (a coloured dot) at a position,
 * moves it, or removes it. Nobody else sees it, and it isn't attached to any entity.
 * <p>
 * This is the only class that uses Minecraft's own server code (Spigot's API has no locator bar methods),
 * so a Minecraft update can only break this file. Callers must catch {@link LinkageError} (classes or
 * methods missing after an update) and RuntimeException, and stop using it: see QuestWaypoints.
 * Built against the Spigot 26.3 server (pom.xml), which uses Minecraft's readable names.
 */
public final class WaypointPackets {

	private WaypointPackets() { }

	/** Shows the player a new waypoint. Sending it again with the same id replaces it. */
	public static void add(Player player, UUID id, int x, int y, int z, int rgb) {
		send(player, ClientboundTrackedWaypointPacket.addWaypointPosition(id, icon(rgb), new Vec3i(x, y, z)));
	}

	/** Moves (or recolours) a waypoint the player already has. */
	public static void update(Player player, UUID id, int x, int y, int z, int rgb) {
		send(player, ClientboundTrackedWaypointPacket.updateWaypointPosition(id, icon(rgb), new Vec3i(x, y, z)));
	}

	/** Removes a waypoint from the player's locator bar. */
	public static void remove(Player player, UUID id) {
		send(player, ClientboundTrackedWaypointPacket.removeWaypoint(id));
	}

	private static Waypoint.Icon icon(int rgb) {
		Waypoint.Icon icon = new Waypoint.Icon(); // default dot style
		icon.color = Optional.of(rgb);
		return icon;
	}

	private static void send(Player player, ClientboundTrackedWaypointPacket packet) {
		((CraftPlayer) player).getHandle().connection.send(packet);
	}
}
