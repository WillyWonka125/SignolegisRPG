package io.github.willywonka125.SignolegisRPG.util;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * A tiny "packet library" for the locator bar: shows one player a waypoint (a coloured dot) at a position,
 * moves it, or removes it. Nobody else sees it, and it isn't attached to any entity.
 * <p>
 * The Bukkit API has no locator bar methods, so this reaches Minecraft's own server code by reflection,
 * using Minecraft's readable names (Spigot and Paper 26.x both run with them). That way one jar works on
 * both servers and the build needs no server jar. A Minecraft update can only break this file: it then
 * throws IllegalStateException (or a LinkageError), which callers catch to stop using it (see QuestWaypoints).
 * <p>
 * What it calls, in plain Java:
 * <pre>((CraftPlayer) player).getHandle().connection.send(
 *     ClientboundTrackedWaypointPacket.addWaypointPosition(id, icon, new Vec3i(x, y, z)));</pre>
 */
public final class WaypointPackets {

	private WaypointPackets() { }

	/** The server classes and methods, looked up once. */
	private static final class Nms {
		static final Method ADD, UPDATE, REMOVE;
		static final Constructor<?> VEC3I, ICON;
		static final Field ICON_COLOR;

		static {
			try {
				ClassLoader cl = Bukkit.getServer().getClass().getClassLoader();
				Class<?> packet = Class.forName("net.minecraft.network.protocol.game.ClientboundTrackedWaypointPacket", true, cl);
				Class<?> vec3i = Class.forName("net.minecraft.core.Vec3i", true, cl);
				Class<?> icon = Class.forName("net.minecraft.world.waypoints.Waypoint$Icon", true, cl);
				ADD = packet.getMethod("addWaypointPosition", UUID.class, icon, vec3i);
				UPDATE = packet.getMethod("updateWaypointPosition", UUID.class, icon, vec3i);
				REMOVE = packet.getMethod("removeWaypoint", UUID.class);
				VEC3I = vec3i.getConstructor(int.class, int.class, int.class);
				ICON = icon.getConstructor();
				ICON_COLOR = icon.getField("color");
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException("Locator bar classes not found: " + e, e);
			}
		}
	}

	/** Shows the player a new waypoint. Sending it again with the same id replaces it. */
	public static void add(Player player, UUID id, int x, int y, int z, int rgb) {
		send(player, call(Nms.ADD, id, icon(rgb), vec(x, y, z)));
	}

	/** Moves (or recolours) a waypoint the player already has. */
	public static void update(Player player, UUID id, int x, int y, int z, int rgb) {
		send(player, call(Nms.UPDATE, id, icon(rgb), vec(x, y, z)));
	}

	/** Removes a waypoint from the player's locator bar. */
	public static void remove(Player player, UUID id) {
		send(player, call(Nms.REMOVE, id));
	}

	private static Object vec(int x, int y, int z) {
		try {
			return Nms.VEC3I.newInstance(x, y, z);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Object icon(int rgb) {
		try {
			Object icon = Nms.ICON.newInstance(); // default dot style
			Nms.ICON_COLOR.set(icon, Optional.of(rgb));
			return icon;
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Object call(Method staticMethod, Object... args) {
		try {
			return staticMethod.invoke(null, args);
		} catch (IllegalAccessException | InvocationTargetException e) {
			throw new IllegalStateException(e);
		}
	}

	/** getHandle, connection and send(Packet), found on the first player's classes and kept. */
	private static volatile Method getHandle;
	private static volatile Field connectionField;
	private static volatile Method sendMethod;

	/** player.getHandle().connection.send(packet). */
	private static void send(Player player, Object packet) {
		try {
			if (getHandle == null) {
				getHandle = player.getClass().getMethod("getHandle");
			}
			Object handle = getHandle.invoke(player);
			if (connectionField == null) {
				connectionField = handle.getClass().getField("connection");
			}
			Object connection = connectionField.get(handle);
			if (sendMethod == null) {
				for (Method m : connection.getClass().getMethods()) {
					if (m.getName().equals("send") && m.getParameterCount() == 1 && m.getParameterTypes()[0].isInstance(packet)) {
						sendMethod = m;
						break;
					}
				}
				if (sendMethod == null) {
					throw new IllegalStateException("No send(Packet) method on " + connection.getClass().getName());
				}
			}
			sendMethod.invoke(connection, packet);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}
}
