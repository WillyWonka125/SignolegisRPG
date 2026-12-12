package io.github.willywonka125.SignolegisRPG.chests;

/**
 * In-memory representation of one registered chest and its settings, loaded from data.yml.
 * Every setting has a default that matches the original chest behaviour (shared contents,
 * restored on every open), so a chest with no attributes in data.yml behaves as before.
 * Setters are package-private: only classes in the chests package (e.g. the loader) can change settings.
 */
public class RegisteredChest {

	// Default enum values
	private AccessMode accessMode = AccessMode.ANYONE;
	private Contents contents = Contents.SHARED;
	private InteractionMode interactionMode = InteractionMode.TAKE_AND_PUT;
	private RefillMode refillMode = RefillMode.ON_OPEN;
	private TimerResetMode timerResetMode = TimerResetMode.ONCE;

	/** Fail-safe group when access mode is GROUP but none is set. Only safe while no real group is named "admin". */
	public static final String DEFAULT_GROUP = "admin";
	/** Fail-safe permission when access mode is PERMISSION but none is set. */
	public static final String DEFAULT_PERMISSION = "signolegis.admin";

	//Declarations
	private String name;
	private final String key;
	private boolean protection = true;
	/** null = not set in data.yml: the getter falls back to DEFAULT_GROUP. */
	private String groupAccessName;
	/** null = not set in data.yml: the getter falls back to DEFAULT_PERMISSION. */
	private String permissionAccessName;
	private int refillCount = -1;
	private int refillTimer = 3600;
	private String questId;
	private String giverKey;

	/**
	 * Creates a chest with default settings.
	 * @param chestKey The chest's key in data.yml (world,x,y,z). Cannot be changed later.
	 * @param chestName The chest's display name. Does not have to be unique.
	 */
	public RegisteredChest (String chestKey, String chestName) {
		this.key = chestKey;
		setName(chestName);
	}


	/**
	 * @return The chest's display name.
	 */
	public String getName() {
		return name;
	}


	/**
	 * @param name New display name for the chest.
	 */
	void setName(String name) {
		this.name = name;
	}


	/**
	 * @return The chest's key in data.yml (world,x,y,z).
	 */
	public String getKey() {
		return key;
	}


	/**
	 * @return true if the chest is protected from being destroyed while registered. Default true.
	 */
	public boolean isProtected() {
		return protection;
	}


	/**
	 * @param protection true to protect the chest from being destroyed while registered.
	 */
	void setProtection(boolean protection) {
		this.protection = protection;
	}


	/**
	 * @return Name of the group allowed to open the chest (used with access mode GROUP), or DEFAULT_GROUP if not set.
	 */
	public String getGroupAccessName() {
		return groupAccessName != null ? groupAccessName : DEFAULT_GROUP;
	}

	/** @return The group as set in data.yml, or null if not set (no fail-safe). */
	public String getGroupAccessSetting() {
		return groupAccessName;
	}


	/**
	 * @param groupAccessName Name of the group allowed to open the chest (used with access mode GROUP).
	 */
	void setGroupAccessName(String groupAccessName) {
		this.groupAccessName = groupAccessName;
	}


	/**
	 * @return Permission required to open the chest (used with access mode PERMISSION), or DEFAULT_PERMISSION if not set.
	 */
	public String getPermissionAccessName() {
		return permissionAccessName != null ? permissionAccessName : DEFAULT_PERMISSION;
	}

	/** @return The permission as set in data.yml, or null if not set (no fail-safe). */
	public String getPermissionAccessSetting() {
		return permissionAccessName;
	}


	/**
	 * @param permissionAccessName Permission required to open the chest (used with access mode PERMISSION).
	 */
	void setPermissionAccessName(String permissionAccessName) {
		this.permissionAccessName = permissionAccessName;
	}


	/**
	 * @return How many times the chest can be refilled; -1 means unlimited. Default -1.
	 */
	public int getRefillCount() {
		return refillCount;
	}


	/**
	 * @param refillCount How many times the chest can be refilled; -1 for unlimited.
	 */
	void setRefillCount(int refillCount) {
		this.refillCount = refillCount;
	}


	/**
	 * @return Refill interval in seconds. Only used when the refill trigger is TIMER. Default 3600.
	 */
	public int getRefillTimer() {
		return refillTimer;
	}


	/**
	 * @param refillTimer Refill interval in seconds (used with refill trigger TIMER).
	 */
	void setRefillTimer(int refillTimer) {
		this.refillTimer = refillTimer;
	}


	/**
	 * @return ID of the quest that refills the chest. Only used when the refill trigger is QUEST; null if not set.
	 */
	public String getQuestId() {
		return questId;
	}


	/**
	 * @param questId ID of the quest that refills the chest (used with refill trigger QUEST).
	 */
	void setQuestId(String questId) {
		this.questId = questId;
	}


	/**
	 * @return Who may open the chest. Default ANYONE.
	 */
	public AccessMode getAccessMode() {
		return accessMode;
	}


	/**
	 * @param accessMode Who may open the chest.
	 */
	void setAccessMode(AccessMode accessMode) {
		this.accessMode = accessMode;
	}


	/**
	 * @return Whether contents are shared or tracked per player / per group. Default SHARED.
	 */
	public Contents getContents() {
		return contents;
	}


	/**
	 * @param contents Whether contents are shared or tracked per player / per group.
	 */
	void setContents(Contents contents) {
		this.contents = contents;
	}


	/**
	 * @return What players may do with the items inside (take, put, both, or only look). Default TAKE_AND_PUT.
	 */
	public InteractionMode getInteractionMode() {
		return interactionMode;
	}


	/**
	 * @param interactionMode What players may do with the items inside.
	 */
	void setInteractionMode(InteractionMode interactionMode) {
		this.interactionMode = interactionMode;
	}


	/**
	 * @return What causes the chest to refill. Default ON_OPEN (original behaviour).
	 */
	public RefillMode getRefillMode() {
		return refillMode;
	}


	/**
	 * @param refillMode What causes the chest to refill.
	 */
	void setRefillMode(RefillMode refillMode) {
		this.refillMode = refillMode;
	}


	/**
	 * @return How the refill timer is reset. Only used when the refill trigger is TIMER. Default ONCE.
	 */
	public TimerResetMode getTimerResetMode() {
		return timerResetMode;
	}


	/**
	 * @param timerResetMode How the refill timer is reset (used with refill trigger TIMER).
	 */
	void setTimerResetMode(TimerResetMode timerResetMode) {
		this.timerResetMode = timerResetMode;
	}

	/** @return The quest giver this chest belongs to (GIVER access), e.g. "npc:12", or null. */
	public String getGiverKey() {
		return giverKey;
	}


	void setGiverKey(String giverKey) {
		this.giverKey = giverKey;
	}

}
