package io.github.willywonka125.SignolegisRPG.givers;

import net.citizensnpcs.api.persistence.Persist;
import net.citizensnpcs.api.trait.Trait;

/**
 * Citizens trait marking an NPC that {@link AnchorGivers} spawned at a generated place: which place, which
 * spot, and which world (by UID, so NPCs of a reset world can be removed). Saved by Citizens with the NPC.
 */
public class AnchorNpc extends Trait {

	public static final String NAME = "SgAnchorNpc";

	/** Place key, see {@link AnchorGivers#placeKey}: "world/settlement:123". */
	@Persist("place")
	private String place = "";
	@Persist("world")
	private String world = "";
	@Persist("world_uid")
	private String worldUid = "";
	/** The job, from the spot's hint ("innkeeper"), or the fallback job. */
	@Persist("job")
	private String job = "";
	/** The spot it was spawned at: "x,y,z". */
	@Persist("spot")
	private String spot = "";
	/** True once the chests of its building were looked for (and linked, if it has any). */
	@Persist("chests")
	private boolean chestsLinked = false;

	public AnchorNpc() {
		super(NAME);
	}

	void set(String place, String world, String worldUid, String job, String spot) {
		this.place = place;
		this.world = world;
		this.worldUid = worldUid;
		this.job = job;
		this.spot = spot;
	}

	public String getPlace() {
		return place;
	}

	public String getWorld() {
		return world;
	}

	public String getWorldUid() {
		return worldUid;
	}

	public String getJob() {
		return job;
	}

	public String getSpot() {
		return spot;
	}

	public boolean isChestsLinked() {
		return chestsLinked;
	}

	void setChestsLinked(boolean chestsLinked) {
		this.chestsLinked = chestsLinked;
	}
}
